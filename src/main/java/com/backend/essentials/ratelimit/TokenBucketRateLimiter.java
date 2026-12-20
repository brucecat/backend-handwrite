package com.backend.essentials.ratelimit;

import java.util.function.LongSupplier;

/**
 * 手撕题 02-C：令牌桶限流器。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code capacity >= 1}、{@code refillIntervalMillis >= 1}，否则抛
 *       {@link IllegalArgumentException}；{@code clockMillis != null}，否则抛 NPE。</li>
 *   <li>桶初始为满：{@code capacity} 个令牌；每经过一个完整的
 *       {@code refillIntervalMillis} 补充 1 个令牌，但不超过容量。</li>
 *   <li>不足一个间隔的剩余时间必须保留到下一次补充，不能直接丢弃。</li>
 *   <li>一次申请多个令牌须一次满足，成功才原子扣减；失败不扣减。</li>
 *   <li>线程安全；注入时钟必须非递减，回拨抛 {@link IllegalStateException}。</li>
 * </ul>
 */
public final class TokenBucketRateLimiter implements RateLimiter {

    public TokenBucketRateLimiter(int capacity, long refillIntervalMillis, LongSupplier clockMillis) {
        throw new UnsupportedOperationException("TODO: 手撕实现 TokenBucketRateLimiter 构造");
    }

    @Override
    public boolean tryAcquire(int permits) {
        throw new UnsupportedOperationException("TODO: 手撕实现 TokenBucketRateLimiter.tryAcquire");
    }
}
