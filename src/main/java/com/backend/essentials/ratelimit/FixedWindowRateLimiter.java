package com.backend.essentials.ratelimit;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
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

    /**
     * 窗口状态快照，不可变对象（final 字段）
     * 设计成不可变：CAS 模式下非常友好，状态变更直接新建对象，不存在并发修改内部字段的问题
     */
    private static final class WindowState {
        // 窗口索引：windowIndex = Math.floorDiv(nowMillis, windowMillis)
        final long windowIndex;
        // 这个窗口已经消耗掉的许可数量
        final long used;

        WindowState(long windowIndex, long used) {
            this.windowIndex = windowIndex;
            this.used = used;
        }
    }


    // 单个窗口最多允许通过的许可数量（限流上限，入参校验保证 >=1）
    private final int limit;

    // 窗口时长，单位毫秒。比如 1000 代表 1 秒一个窗口
    private final long windowMillis;

    /**
     * 时间源，函数式接口 LongSupplier，调用 getAsLong() 拿到当前时间戳
     * 不直接用 System.currentTimeMillis() 的目的：
     * 1. 单元测试可以注入固定时间，写出确定性测试用例；
     * 2. 解耦时间获取逻辑，方便 mock。
     */
    private final LongSupplier clockMillis;

    /**
     * 原子引用，包装窗口状态 WindowState（窗口编号 + 当前窗口已使用许可数）
     * 使用 AtomicReference 是为了 CAS 无锁线程安全：
     * - 多线程并发 tryAcquire 时，不靠 synchronized 互斥；
     * - compareAndSet 保证：只有“当前读到的 state 没有被别人修改过”，才更新为新状态；
     * - CAS 失败就自旋重试，适合高竞争不算极端激烈的场景。
     */
    private final AtomicReference<WindowState> state;


    public FixedWindowRateLimiter(int limit, long windowMillis, LongSupplier clockMillis) {
        // 契约校验
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be >= 1");
        }
        if (windowMillis < 1) {
            throw new IllegalArgumentException("windowMillis must be >= 1");
        }

        this.clockMillis = Objects.requireNonNull(clockMillis);
        this.limit = limit;
        this.windowMillis = windowMillis;

        // 初始状态：随便一个窗口，used = 0, CAS会自动修正
        this.state = new AtomicReference<>(new WindowState(-1, 0));

    }

    @Override
    public boolean tryAcquire(int permits) {
        // 申请许可必须 > 0
        if (permits <= 0) {
            throw new IllegalArgumentException("permits must be > 0");
        }

        long now = clockMillis.getAsLong();
        long targetWindow = Math.floorDiv(now, windowMillis);

        while (true) {
            WindowState current = state.get();
            WindowState next;

            // 进入新窗口，重置计数
            if (current.windowIndex != targetWindow) {
                // 进入新窗口，重置计数
                next = new WindowState(targetWindow, permits);

                // 新窗口直接判断：申请量是否超过上限
                if (permits > limit) {
                    return false;
                }
            } else {
                // 同一个窗口
                long newUsed = current.used + permits;
                if (newUsed > limit) {
                    return false;
                }
                next = new WindowState(current.windowIndex, newUsed);
            }

            // CAS成功：抢到了额度，返回true；失败则自旋重试
            if (state.compareAndSet(current, next)) {
                return true;
            }
        }
    }
}
