package com.backend.essentials.ratelimit;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * 手撕题 02-E：滑动窗口计数限流器（两格计数器近似版）。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code limit >= 1}、{@code windowMillis >= 1}，否则构造抛
 *       {@link IllegalArgumentException}；{@code clockMillis != null}，否则抛 NPE。</li>
 *   <li>窗口按时间轴整除划分：{@code windowIndex = Math.floorDiv(nowMillis, windowMillis)}；
 *       首次调用时记录当前窗口，此前没有计数。</li>
 *   <li>维护当前窗口计数 {@code currentCount} 与上一窗口计数 {@code previousCount}。窗口换到
 *       下一窗时：{@code previousCount = 旧 currentCount}，{@code currentCount = 0}；若一次跨过
 *       多个窗口，中间窗口没有计数，{@code previousCount} 也必须清 0。</li>
 *   <li>当前窗口已过时间比例
 *       {@code elapsedFraction = Math.floorMod(nowMillis, windowMillis) / (double) windowMillis}；
 *       估算窗口用量：{@code estimated = currentCount + previousCount × (1 − elapsedFraction)}。</li>
 *   <li>{@link #tryAcquire(int)} 当且仅当 {@code estimated + permits <= limit} 时成功：
 *       {@code currentCount += permits} 并返回 true；否则返回 false 且不改变任何计数。</li>
 *   <li>一次申请多个许可要么全部成功、要么失败且不产生部分计数；{@code permits <= 0} 抛
 *       {@link IllegalArgumentException}。</li>
 *   <li>线程安全；注入时钟必须非递减，检测到回拨抛 {@link IllegalStateException}。</li>
 * </ul>
 *
 * <p>这是近似算法：假设上一窗口的请求在窗口内均匀分布，空间 O(1)。若要求任意连续窗口严格精确，
 * 应使用滑动窗口日志实现。</p>
 */
public final class SlidingWindowCounterRateLimiter implements RateLimiter {

    // 限流上限：一个完整窗口最多允许的请求量
    private final int limit;

    // 窗口时长，单位ms
    private final long windowMillis;

    // 时间 支持注入
    private final LongSupplier clockMillis;

    // 记录上一次拿到的时间戳，检测时钟回拨
    private final AtomicLong lastTime = new AtomicLong(Long.MIN_VALUE);

    // 当前窗口的 index：windowIndex = floorDiv(now, windowMillis)
    private final AtomicLong currentWindowIndex = new AtomicLong(-1);

    // 上一个窗口请求计数
    private final AtomicLong previousCount = new AtomicLong(0);

    // 当前窗口请求计数
    private final AtomicLong currentCount = new AtomicLong(0);


    /**
     * 构造器，参数校验按契约执行
     *
     * @param limit        最大允许量，>=1
     * @param windowMillis 窗口毫秒，>=1
     * @param clockMillis  时间获取函数，不能为 null
     */
    public SlidingWindowCounterRateLimiter(int limit, long windowMillis, LongSupplier clockMillis) {
        // 校验时间源非空
        this.clockMillis = Objects.requireNonNull(clockMillis, "clockMillis must not be null");
        // 校验限流阈值和窗口时长合法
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
        // 申请许可数合法性校验
        if (permits <= 0) {
            throw new IllegalArgumentException("permits must be > 0");
        }

        // 1. 获取当前时间，并且校验时钟不能回拨
        long now = clockMillis.getAsLong();
        long prevTime = lastTime.getAndUpdate(old -> Math.max(old, now));
        if (now < prevTime) {
            throw new IllegalStateException("clock moved backwards, now=" + now + ", last=" + prevTime);
        }

        // 2. 计算当前时间所属窗口下标
        long windowIndex = Math.floorDiv(now, windowMillis);

        // 当前时间在窗口内的偏移量
        long offsetInWindow = Math.floorMod(now, windowMillis);

        // 已经流逝的比例 [0,1)
        double elapsedFraction = offsetInWindow / (double) windowMillis;

        // 3. 窗口迁移逻辑（CAS 保证线程安全）
        // 循环 CAS，直到窗口状态更新完成或者发现别的线程已经更新完毕
        while (true) {
            long currWinIdx = currentWindowIndex.get();
            if (windowIndex == currWinIdx) {
                // 窗口没有切换，不需要重置 previous / current
                break;
            }

            if (windowIndex == currWinIdx + 1) {
                // 刚好滑动到下一个相邻窗口：旧 current 变成 previous，current 清零
                if (currentWindowIndex.compareAndSet(currWinIdx, windowIndex)) {
                    long oldCurr = currentCount.getAndSet(0);
                    previousCount.set(oldCurr);
                    break;
                }
                // CAS 失败，说明其他线程抢先更新了窗口，回到循环头部重试
            } else if (windowIndex > currWinIdx + 1) {
                // 跨了多个窗口：中间窗口无数据，previous、current 全部清零
                if (currentWindowIndex.compareAndSet(currWinIdx, windowIndex)) {
                    previousCount.set(0);
                    currentCount.set(0);
                    break;
                }
            } else {
                // windowIndex < currWinIdx：理论上前面时钟防回拨已经挡住，防御性兜底
                throw new IllegalStateException("window index regression");
            }
        }

        // 4. 估算滑动窗口内近似总量
        // estimated = 当前窗口全部请求 + 上一窗口按剩余比例折算的请求
        long prevCnt = previousCount.get();
        long currCnt = currentCount.get();
        double estimated = currCnt + prevCnt * (1.0 - elapsedFraction);

        // 5. 判断是否足够分配：估算值 + 本次申请量 <= limit 才放行
        if (estimated + permits > limit) {
            // 配额不够，直接返回 false，不修改计数
            return false;
        }

        // 6. 配额充足，增加当前窗口计数，全部许可一次性发放
        currentCount.addAndGet(permits);
        return true;
    }
}
