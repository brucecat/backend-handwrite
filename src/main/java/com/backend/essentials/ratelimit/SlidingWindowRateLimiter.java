package com.backend.essentials.ratelimit;

import java.util.function.LongSupplier;

/**
 * 手撕题 02-B：滑动窗口日志限流器。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code limit >= 1}、{@code windowMillis >= 1}，否则构造抛
 *       {@link IllegalArgumentException}；{@code clockMillis != null}，否则抛 NPE。</li>
 *   <li>任意连续 {@code windowMillis} 毫秒内成功发放的许可总数不超过 {@code limit}；
 *       时间窗口为左开右闭 {@code (now - windowMillis, now]}。</li>
 *   <li>一次申请多个许可要么全部记入窗口要么失败且不记录；线程安全。</li>
 *   <li>注入时钟必须非递减；检测到时钟回拨抛 {@link IllegalStateException}。</li>
 *   <li>实现代价建议 O(limit) 空间，每次判定均摊 O(1)（过期许可需要被淘汰）。</li>
 * </ul>
 */
public final class SlidingWindowRateLimiter implements RateLimiter {

    public SlidingWindowRateLimiter(int limit, long windowMillis, LongSupplier clockMillis) {
        throw new UnsupportedOperationException("TODO: 手撕实现 SlidingWindowRateLimiter 构造");
    }

    @Override
    public boolean tryAcquire(int permits) {
        throw new UnsupportedOperationException("TODO: 手撕实现 SlidingWindowRateLimiter.tryAcquire");
    }
}
