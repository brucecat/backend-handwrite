package com.backend.essentials.ratelimit.distributed;

import com.backend.essentials.ratelimit.RateLimiter;
import com.backend.essentials.redis.RedisSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分布式令牌桶验收测试：连接 RedisSupport 配置的 Redis（默认 111.228.10.93:6379/15）。
 * 每个测试使用唯一 key，结束后删除。
 */
class RedisTokenBucketRateLimiterTest {

    private String key;

    @BeforeEach
    void prepare() {
        Assumptions.assumeTrue(RedisSupport.ping(), "Redis 不可达，跳过分布式限流测试");
        key = "tb-test-" + UUID.randomUUID();
    }

    @AfterEach
    void cleanup() {
        if (key != null) {
            String redisKey = RedisSupport.key("token-bucket", key);
            RedisSupport.executeVoid(client -> client.getKeys().delete(redisKey));
        }
    }

    @AfterAll
    static void closeClient() {
        RedisSupport.shutdown();
    }

    @Test
    void rejectsInvalidConstructorArguments() {
        assertThrows(NullPointerException.class, () -> new RedisTokenBucketRateLimiter(null, 10, 1_000));
        assertThrows(IllegalArgumentException.class, () -> new RedisTokenBucketRateLimiter("  ", 10, 1_000));
        assertThrows(IllegalArgumentException.class, () -> new RedisTokenBucketRateLimiter(key, 0, 1_000));
        assertThrows(IllegalArgumentException.class, () -> new RedisTokenBucketRateLimiter(key, -1, 1_000));
        assertThrows(IllegalArgumentException.class, () -> new RedisTokenBucketRateLimiter(key, 10, 0));
        assertThrows(IllegalArgumentException.class, () -> new RedisTokenBucketRateLimiter(key, 10, -1));
    }

    @Test
    void rejectsNonPositivePermits() {
        RedisTokenBucketRateLimiter limiter = new RedisTokenBucketRateLimiter(key, 5, 1_000);
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(-1));
    }

    @Test
    void startsFullAndMultiPermitIsAllOrNothing() {
        RedisTokenBucketRateLimiter limiter = new RedisTokenBucketRateLimiter(key, 5, 60_000);

        assertTrue(limiter.tryAcquire(3));
        assertFalse(limiter.tryAcquire(3), "只剩 2 个令牌，申请 3 个失败且不能部分扣减");
        assertFalse(limiter.tryAcquire(6), "单次申请超过容量永远无法满足");
        assertTrue(limiter.tryAcquire(2), "失败的那次申请不应扣掉剩余 2 个令牌");
        assertFalse(limiter.tryAcquire(1));
    }

    @Test
    void refillsGraduallyAndKeepsRemainderTime() throws Exception {
        // 每 500ms 补 1 个；容量 2
        RedisTokenBucketRateLimiter limiter = new RedisTokenBucketRateLimiter(key, 2, 500);

        assertTrue(limiter.tryAcquire(2));
        assertFalse(limiter.tryAcquire(1));

        Thread.sleep(700); // 补 1 个，且这次调用应留下约 200ms 余数
        assertTrue(limiter.tryAcquire(1));
        assertFalse(limiter.tryAcquire(1));

        Thread.sleep(430); // 与上次余数合并应已满一个 500ms 间隔
        assertTrue(limiter.tryAcquire(1), "不足一个间隔的剩余时间必须保留到下一次补充");
        assertFalse(limiter.tryAcquire(1));
    }

    @Test
    void sharedAcrossInstancesAndConcurrentAcquireNeverExceedsCapacity() throws Exception {
        int capacity = 100;
        RateLimiter a = new RedisTokenBucketRateLimiter(key, capacity, 60_000);
        RateLimiter b = new RedisTokenBucketRateLimiter(key, capacity, 60_000);

        int threads = 20;
        int attempts = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                RateLimiter limiter = (t % 2 == 0) ? a : b;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    int success = 0;
                    for (int i = 0; i < attempts; i++) {
                        if (limiter.tryAcquire()) {
                            success++;
                        }
                    }
                    return success;
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            int total = 0;
            for (Future<Integer> future : futures) {
                total += future.get(20, TimeUnit.SECONDS);
            }
            assertEquals(capacity, total, "多实例共享同一 Redis key，总放行数应恰好等于容量");
        } finally {
            pool.shutdownNow();
        }
    }
}
