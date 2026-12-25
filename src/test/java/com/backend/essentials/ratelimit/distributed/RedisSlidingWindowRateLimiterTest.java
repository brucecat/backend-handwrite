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
 * 分布式滑动窗口（日志精确版）验收测试：连接 RedisSupport 配置的 Redis。
 * 每个测试使用唯一 key，结束后删除。
 */
class RedisSlidingWindowRateLimiterTest {

    private String key;

    @BeforeEach
    void prepare() {
        Assumptions.assumeTrue(RedisSupport.ping(), "Redis 不可达，跳过分布式限流测试");
        key = "sw-test-" + UUID.randomUUID();
    }

    @AfterEach
    void cleanup() {
        if (key != null) {
            String redisKey = RedisSupport.key("sliding-window", key);
            RedisSupport.executeVoid(client -> client.getKeys().delete(redisKey));
        }
    }

    @AfterAll
    static void closeClient() {
        RedisSupport.shutdown();
    }

    @Test
    void rejectsInvalidConstructorArguments() {
        assertThrows(NullPointerException.class, () -> new RedisSlidingWindowRateLimiter(null, 10, 1_000));
        assertThrows(IllegalArgumentException.class, () -> new RedisSlidingWindowRateLimiter("  ", 10, 1_000));
        assertThrows(IllegalArgumentException.class, () -> new RedisSlidingWindowRateLimiter(key, 0, 1_000));
        assertThrows(IllegalArgumentException.class, () -> new RedisSlidingWindowRateLimiter(key, -1, 1_000));
        assertThrows(IllegalArgumentException.class, () -> new RedisSlidingWindowRateLimiter(key, 10, 0));
        assertThrows(IllegalArgumentException.class, () -> new RedisSlidingWindowRateLimiter(key, 10, -1));
    }

    @Test
    void rejectsNonPositivePermits() {
        RedisSlidingWindowRateLimiter limiter = new RedisSlidingWindowRateLimiter(key, 5, 1_000);
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(-1));
    }

    @Test
    void enforcesLimitAndMultiPermitIsAllOrNothing() {
        RedisSlidingWindowRateLimiter limiter = new RedisSlidingWindowRateLimiter(key, 3, 60_000);

        assertTrue(limiter.tryAcquire(2));
        assertFalse(limiter.tryAcquire(2), "只剩 1 个额度，申请 2 个失败且不能部分记录");
        assertFalse(limiter.tryAcquire(4), "单次申请超过 limit 永远无法满足");
        assertTrue(limiter.tryAcquire(1), "失败的那次申请不应消耗剩余 1 个额度");
        assertFalse(limiter.tryAcquire(1));
    }

    @Test
    void expiresOldPermitsAfterWindow() throws Exception {
        RedisSlidingWindowRateLimiter limiter = new RedisSlidingWindowRateLimiter(key, 2, 300);

        assertTrue(limiter.tryAcquire(2));
        assertFalse(limiter.tryAcquire(1));
        Thread.sleep(400); // 超过 300ms 窗口，旧记录过期
        assertTrue(limiter.tryAcquire(2));
        assertFalse(limiter.tryAcquire(1));
    }

    @Test
    void sharesStateAcrossInstancesWithSameKey() {
        RateLimiter a = new RedisSlidingWindowRateLimiter(key, 2, 60_000);
        RateLimiter b = new RedisSlidingWindowRateLimiter(key, 2, 60_000);

        assertTrue(a.tryAcquire(1));
        assertTrue(b.tryAcquire(1), "另一个实例应看到同一份窗口计数");
        assertFalse(a.tryAcquire(1));
        assertFalse(b.tryAcquire(1));
    }

    @Test
    void concurrentAcrossInstancesNeverExceedsLimit() throws Exception {
        int limit = 50;
        RateLimiter a = new RedisSlidingWindowRateLimiter(key, limit, 60_000);
        RateLimiter b = new RedisSlidingWindowRateLimiter(key, limit, 60_000);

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
            assertEquals(limit, total, "多实例并发下总放行数应恰好等于 limit");
        } finally {
            pool.shutdownNow();
        }
    }
}
