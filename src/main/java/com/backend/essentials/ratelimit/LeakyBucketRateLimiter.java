package com.backend.essentials.ratelimit;

import java.util.function.LongSupplier;

/**
 * 手撕题 02-D：漏桶限流器（水位 / 计量版）。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code capacity >= 1}、{@code leakIntervalMillis >= 1}，否则构造抛
 *       {@link IllegalArgumentException}；{@code clockMillis != null}，否则抛 NPE。</li>
 *   <li>桶初始为空（水位为 0）：启动后最多可一次性接住 {@code capacity} 个许可。</li>
 *   <li>每经过一个完整的 {@code leakIntervalMillis}，从水位中漏出 1 个许可（水位最低为 0）；
 *       不足一个间隔的剩余时间必须保留到下一次漏出，不能直接丢弃。</li>
 *   <li>{@link #tryAcquire(int)}：先按经过时间漏水，再判断
 *       {@code level + permits <= capacity}；成功则 {@code level += permits} 并返回 true，
 *       失败时水位不变，不得部分加水。这里的“成功”表示许可被桶接住（可以继续处理/转发），
 *       不代表它已经处理完成。</li>
 *   <li>{@code permits <= 0} 抛 {@link IllegalArgumentException}；一次申请多个许可要么全部成功、
 *       要么全部失败，不允许部分接收。</li>
 *   <li>线程安全；注入时钟必须非递减，检测到回拨抛 {@link IllegalStateException}。</li>
 * </ul>
 *
 * <p>这是漏桶的水位/计量版：到达时先漏水，再看还能不能再加水；队列版的 FIFO 排队属于
 * 流量整形，会增加等待延迟，不在本题契约内。水位版与令牌桶互为对偶：令牌桶记录
 * “还剩多少可用额度”，漏桶记录“已经欠了多少水”，两者状态与单次申请时间都是 O(1)。</p>
 */
public final class LeakyBucketRateLimiter implements RateLimiter {

    public LeakyBucketRateLimiter(int capacity, long leakIntervalMillis, LongSupplier clockMillis) {
        throw new UnsupportedOperationException("TODO: 手撕实现 LeakyBucketRateLimiter 构造");
    }

    @Override
    public boolean tryAcquire(int permits) {
        throw new UnsupportedOperationException("TODO: 手撕实现 LeakyBucketRateLimiter.tryAcquire");
    }
}
