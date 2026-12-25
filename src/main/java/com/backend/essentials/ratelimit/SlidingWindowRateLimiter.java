package com.backend.essentials.ratelimit;

import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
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
    // 窗口内最大许可数量
    private final int limit;
    // 窗口时长 ms
    private final long windowMillis;
    // 可注入时间源，方便单测 mock
    private final LongSupplier clockMillis;

    // 记录见过的最大时间戳，用来检测时钟回拨
    private final AtomicLong lastSeenTime = new AtomicLong(Long.MIN_VALUE);

    // 保存每一次放行请求的时间戳（滑动窗口日志）
    // ConcurrentLinkedQueue：无锁并发队列，适合高并发
    private final ConcurrentLinkedQueue<Long> timestampsQueue = new ConcurrentLinkedQueue<>();

    public SlidingWindowRateLimiter(int limit, long windowMillis, LongSupplier clockMillis) {
        this.clockMillis = Objects.requireNonNull(clockMillis, "clockMillis must not be null");
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be >= 1");
        }
        if (windowMillis < 1) {
            throw new IllegalArgumentException("windowMillis must be >= 1");
        }
        this.limit = limit;
        this.windowMillis = windowMillis;
    }




    @Override
    public synchronized boolean tryAcquire(int permits) {
        if (permits <= 0) {
            throw new IllegalArgumentException("permits must be > 0");
        }
        // 单次申请数量不能超过上限，直接拒绝
        if (permits > limit) {
            return false;
        }

        // 1. 获取当前时间 + 时钟回拨校验
        long now = clockMillis.getAsLong();
        long prevMax = lastSeenTime.getAndUpdate(old -> Math.max(old, now));
        if (now < prevMax) {
            throw new IllegalStateException("clock moved backwards, now=" + now + ", lastMax=" + prevMax);
        }

        // 窗口左边界（boundary, now）
        long boundary = now - windowMillis;

        // 清理所有 <= boundary的过期时间戳
        while(!timestampsQueue.isEmpty() && timestampsQueue.peek() <= boundary) {
            timestampsQueue.poll();
        }

        // 当前窗口内已放行的数量
        int currentCount = timestampsQueue.size();
        if(currentCount + permits > limit) {
            // 放不下这一批许可，全部失败，不修改队列
            return false;
        }

        // 全部徐可通过，依次写入时间戳
        for (int i = 0; i < permits; i++) {
            timestampsQueue.add(now);
        }
        return true;
    }
}
