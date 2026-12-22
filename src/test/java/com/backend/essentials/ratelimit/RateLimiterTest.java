package com.backend.essentials.ratelimit;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimiterTest {

    @Test
    void fixedWindowResetsOnEpochBoundariesAndDoesNotPartiallyConsume() {
        AtomicLong now = new AtomicLong(1_000L);
        RateLimiter limiter = new FixedWindowRateLimiter(2, 1_000, now::get);

        assertTrue(limiter.tryAcquire());
        assertTrue(limiter.tryAcquire(1));
        assertFalse(limiter.tryAcquire());
        now.set(1_999L);
        assertFalse(limiter.tryAcquire());
        now.set(2_000L);
        assertTrue(limiter.tryAcquire(2));
        assertFalse(limiter.tryAcquire(1));

        RateLimiter multi = new FixedWindowRateLimiter(5, 1_000, () -> 0L);
        assertTrue(multi.tryAcquire(3));
        assertFalse(multi.tryAcquire(3), "申请 3 个失败时不能扣走剩余 2 个");
        assertTrue(multi.tryAcquire(2));
        assertFalse(multi.tryAcquire(1));
    }

    @Test
    void fixedWindowIsThreadSafeAndLimitsExactly() throws Exception {
        RateLimiter limiter = new FixedWindowRateLimiter(100, 1_000, () -> 100L);
        assertEquals(100, concurrentSuccesses(limiter, 20, 20));
    }

    @Test
    void slidingWindowForgetsOnlyExpiredPermits() {
        AtomicLong now = new AtomicLong(10_000L);
        RateLimiter limiter = new SlidingWindowRateLimiter(2, 1_000, now::get);

        assertTrue(limiter.tryAcquire());
        now.set(10_001L);
        assertTrue(limiter.tryAcquire());
        now.set(10_500L);
        assertFalse(limiter.tryAcquire());
        now.set(10_999L);
        assertFalse(limiter.tryAcquire());
        now.set(11_000L);
        assertTrue(limiter.tryAcquire(), "时间戳等于 now-window 的许可应被淘汰");
        assertFalse(limiter.tryAcquire());
        now.set(11_001L);
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire());

        AtomicLong multiNow = new AtomicLong(0L);
        RateLimiter multi = new SlidingWindowRateLimiter(3, 1_000, multiNow::get);
        assertTrue(multi.tryAcquire(2));
        assertFalse(multi.tryAcquire(2));
        assertTrue(multi.tryAcquire(1));
        assertFalse(multi.tryAcquire(1));
        multiNow.set(1_000L);
        assertTrue(multi.tryAcquire(2));
    }

    @Test
    void slidingWindowRejectsClockRollbackAndIsThreadSafe() throws Exception {
        AtomicLong now = new AtomicLong(5_000L);
        RateLimiter limiter = new SlidingWindowRateLimiter(10, 1_000, now::get);
        assertTrue(limiter.tryAcquire());
        now.set(4_999L);
        assertThrows(IllegalStateException.class, () -> limiter.tryAcquire());

        RateLimiter concurrent = new SlidingWindowRateLimiter(100, 1_000, () -> 100L);
        assertEquals(100, concurrentSuccesses(concurrent, 20, 20));
    }

    @Test
    void slidingCounterBlendsPreviousWindowAndHandlesWindowJumps() {
        AtomicLong now = new AtomicLong(0L);
        RateLimiter limiter = new SlidingWindowCounterRateLimiter(4, 1_000, now::get);

        assertTrue(limiter.tryAcquire(2));
        assertTrue(limiter.tryAcquire(2));
        assertFalse(limiter.tryAcquire(1), "当前窗口已经用满 4 个");

        now.set(1_000L);
        assertFalse(limiter.tryAcquire(1), "新窗口开始时上一窗的 4 个仍全部重叠：4 + 1 > 4");

        now.set(1_500L);
        assertTrue(limiter.tryAcquire(2), "走过 50%：上一窗只剩 4 × 0.5 = 2 的权重，0 + 2 + 2 = 4");
        assertFalse(limiter.tryAcquire(1), "当前窗 2 + 上一窗权重 2 + 1 > 4");

        now.set(2_000L);
        assertTrue(limiter.tryAcquire(2), "换到窗口 2：上一窗计数为 2，重叠 100% 时 2 + 2 = 4");

        now.set(5_000L);
        assertTrue(limiter.tryAcquire(4), "跨过多个空窗口后上一窗计数必须清零，新窗口可重新用满 4 个");
        assertFalse(limiter.tryAcquire(1));
    }

    @Test
    void slidingCounterRejectsClockRollbackAndIsThreadSafe() throws Exception {
        AtomicLong now = new AtomicLong(5_000L);
        RateLimiter limiter = new SlidingWindowCounterRateLimiter(10, 1_000, now::get);
        assertTrue(limiter.tryAcquire());
        now.set(4_999L);
        assertThrows(IllegalStateException.class, () -> limiter.tryAcquire());

        RateLimiter concurrent = new SlidingWindowCounterRateLimiter(100, 1_000, () -> 100L);
        assertEquals(100, concurrentSuccesses(concurrent, 20, 20));
    }

    @Test
    void tokenBucketStartsFullRefillsGraduallyAndKeepsRemainderTime() {
        AtomicLong now = new AtomicLong(0L);
        RateLimiter bucket = new TokenBucketRateLimiter(3, 100, now::get);

        assertTrue(bucket.tryAcquire(3), "初始桶按契约应为满");
        assertFalse(bucket.tryAcquire(1));
        now.set(99L);
        assertFalse(bucket.tryAcquire(1));
        now.set(250L);
        assertTrue(bucket.tryAcquire(2), "经过两个间隔补 2 个令牌");
        assertFalse(bucket.tryAcquire(1));
        now.set(300L);
        assertTrue(bucket.tryAcquire(1), "250ms 时剩余的半个间隔必须保留到 300ms");
        assertFalse(bucket.tryAcquire(1));
        now.set(10_000L);
        assertTrue(bucket.tryAcquire(3), "长期空闲后令牌数封顶于 capacity");
        assertFalse(bucket.tryAcquire(1));
        now.set(10_099L);
        assertFalse(bucket.tryAcquire(1));
        now.set(10_100L);
        assertTrue(bucket.tryAcquire(1));
    }

    @Test
    void tokenBucketRejectsClockRollbackAndIsThreadSafe() throws Exception {
        AtomicLong now = new AtomicLong(5_000L);
        RateLimiter bucket = new TokenBucketRateLimiter(10, 100, now::get);
        assertTrue(bucket.tryAcquire());
        now.set(4_999L);
        assertThrows(IllegalStateException.class, () -> bucket.tryAcquire());

        RateLimiter concurrent = new TokenBucketRateLimiter(100, 1_000, () -> 100L);
        assertEquals(100, concurrentSuccesses(concurrent, 20, 20));
    }

    @Test
    void leakyBucketStartsEmptyLeaksGraduallyAndKeepsRemainderTime() {
        AtomicLong now = new AtomicLong(0L);
        RateLimiter bucket = new LeakyBucketRateLimiter(3, 100, now::get);

        assertTrue(bucket.tryAcquire(3), "初始水位为 0，可一次接住 capacity 个许可");
        assertFalse(bucket.tryAcquire(1));
        now.set(99L);
        assertFalse(bucket.tryAcquire(1), "不足一个漏出间隔");
        now.set(250L);
        assertTrue(bucket.tryAcquire(2), "经过两个间隔漏掉 2 个：水位 1 → 再接 2 个");
        assertFalse(bucket.tryAcquire(1));
        now.set(300L);
        assertTrue(bucket.tryAcquire(1), "250ms 时剩余的半个间隔必须保留到 300ms");
        assertFalse(bucket.tryAcquire(1));
        now.set(10_000L);
        assertTrue(bucket.tryAcquire(3), "长期空闲后水位漏空，可再次接住 capacity 个");
        assertFalse(bucket.tryAcquire(1));
        now.set(10_099L);
        assertFalse(bucket.tryAcquire(1));
        now.set(10_100L);
        assertTrue(bucket.tryAcquire(1));
    }

    @Test
    void leakyBucketRejectsClockRollbackAndIsThreadSafe() throws Exception {
        AtomicLong now = new AtomicLong(5_000L);
        RateLimiter bucket = new LeakyBucketRateLimiter(10, 100, now::get);
        assertTrue(bucket.tryAcquire());
        now.set(4_999L);
        assertThrows(IllegalStateException.class, () -> bucket.tryAcquire());

        RateLimiter concurrent = new LeakyBucketRateLimiter(100, 1_000, () -> 100L);
        assertEquals(100, concurrentSuccesses(concurrent, 20, 20));
    }

    @Test
    void allLimitersValidateArguments() {
        AtomicLong now = new AtomicLong(0L);
        assertThrows(IllegalArgumentException.class, () -> new FixedWindowRateLimiter(0, 1_000, now::get));
        assertThrows(IllegalArgumentException.class, () -> new FixedWindowRateLimiter(1, 0, now::get));
        assertThrows(NullPointerException.class, () -> new FixedWindowRateLimiter(1, 1_000, null));
        assertThrows(IllegalArgumentException.class, () -> new SlidingWindowRateLimiter(0, 1_000, now::get));
        assertThrows(IllegalArgumentException.class, () -> new SlidingWindowRateLimiter(1, -1, now::get));
        assertThrows(NullPointerException.class, () -> new SlidingWindowRateLimiter(1, 1_000, null));
        assertThrows(IllegalArgumentException.class, () -> new TokenBucketRateLimiter(0, 100, now::get));
        assertThrows(IllegalArgumentException.class, () -> new TokenBucketRateLimiter(1, 0, now::get));
        assertThrows(NullPointerException.class, () -> new TokenBucketRateLimiter(1, 100, null));
        assertThrows(IllegalArgumentException.class, () -> new LeakyBucketRateLimiter(0, 100, now::get));
        assertThrows(IllegalArgumentException.class, () -> new LeakyBucketRateLimiter(1, 0, now::get));
        assertThrows(NullPointerException.class, () -> new LeakyBucketRateLimiter(1, 100, null));
        assertThrows(IllegalArgumentException.class, () -> new SlidingWindowCounterRateLimiter(0, 1_000, now::get));
        assertThrows(IllegalArgumentException.class, () -> new SlidingWindowCounterRateLimiter(1, 0, now::get));
        assertThrows(NullPointerException.class, () -> new SlidingWindowCounterRateLimiter(1, 1_000, null));

        RateLimiter fixed = new FixedWindowRateLimiter(10, 1_000, now::get);
        assertThrows(IllegalArgumentException.class, () -> fixed.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> fixed.tryAcquire(-1));
        RateLimiter leaky = new LeakyBucketRateLimiter(10, 100, now::get);
        assertThrows(IllegalArgumentException.class, () -> leaky.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> leaky.tryAcquire(-1));
        RateLimiter counter = new SlidingWindowCounterRateLimiter(10, 1_000, now::get);
        assertThrows(IllegalArgumentException.class, () -> counter.tryAcquire(0));
        assertThrows(IllegalArgumentException.class, () -> counter.tryAcquire(-1));
    }

    private static int concurrentSuccesses(RateLimiter limiter, int threads, int attemptsPerThread) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    int success = 0;
                    for (int i = 0; i < attemptsPerThread; i++) {
                        if (limiter.tryAcquire()) {
                            success++;
                        }
                    }
                    return success;
                }));
            }
            assertTrue(ready.await(2, TimeUnit.SECONDS));
            start.countDown();
            int sum = 0;
            for (Future<Integer> future : futures) {
                sum += future.get(5, TimeUnit.SECONDS);
            }
            return sum;
        } finally {
            pool.shutdownNow();
        }
    }
}
