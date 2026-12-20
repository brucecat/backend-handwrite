package com.backend.essentials.ratelimit;

import java.util.function.LongSupplier;

/**
 * 手撕题 02-A：固定窗口限流器。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code limit >= 1}、{@code windowMillis >= 1}，否则构造抛
 *       {@link IllegalArgumentException}；{@code clockMillis != null}，否则抛 NPE。</li>
 *   <li>窗口按时间轴整除划分：{@code windowIndex = Math.floorDiv(nowMillis, windowMillis)}；
 *       每个窗口最多成功发放 {@code limit} 个许可。</li>
 *   <li>一次申请多个许可要么全部成功并扣减，要么失败且不扣减；已用额度不会因失败回退。</li>
 *   <li>线程安全；支持注入 {@link LongSupplier} 时钟用于确定性测试。</li>
 * </ul>
 */
public final class FixedWindowRateLimiter implements RateLimiter {

    public FixedWindowRateLimiter(int limit, long windowMillis, LongSupplier clockMillis) {
        throw new UnsupportedOperationException("TODO: 手撕实现 FixedWindowRateLimiter 构造");
    }

    @Override
    public boolean tryAcquire(int permits) {
        throw new UnsupportedOperationException("TODO: 手撕实现 FixedWindowRateLimiter.tryAcquire");
    }
}
