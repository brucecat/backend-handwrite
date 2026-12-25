package com.backend.essentials.ratelimit;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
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

    /**
     * 内部不可变状态快照。
     * 全部字段 final，保证 CAS 操作时状态是原子一致的，避免并发下出现部分更新。
     */
    private static final class State {
        /**
         * 当前水位：代表桶里现有水量（已经占用的许可数量）
         */
        final long level;
        /**
         * 本次状态快照对应的时间点，单位 ms，来自外部时钟
         */
        final long lastTimeMs;

        /**
         * 漏水余数，单位 ns。
         * 两次请求之间不够完整一个漏水间隔的时间，保存下来，下次请求继续参与计算。
         * 用来满足契约：不足一个间隔的剩余时间不能丢弃。
         */
        final long remainderNs;

        State(long level, long lastTimeMs, long remainderNs) {
            this.level = level;
            this.lastTimeMs = lastTimeMs;
            this.remainderNs = remainderNs;
        }
    }

    /**
     * 桶最大容量，最多容纳多少许可
     */
    private final int capacity;

    /**
     * 每漏出 1 个许可需要的时间，单位 ms
     */
    private final long leakIntervalMillis;

    /**
     * 转换为纳秒，做余数计算，规避浮点数精度丢失
     */
    private final long leakIntervalNs;

    /**
     * 外部注入时钟源，支持单元测试固定时间，不能回拨
     */
    private final LongSupplier clockMillis;

    // 状态原子引用 使用无锁 CAS 自旋保证线程安全，高并发下避免锁竞争。
    private final AtomicReference<State> stateRef;

    /**
     * 构造漏桶限流器
     *
     * @param capacity           桶容量，必须 >= 1
     * @param leakIntervalMillis 漏一个许可的时间间隔，必须 >= 1 ms
     * @param clockMillis        时钟提供者，不能为 null，时间必须非递减
     */
    public LeakyBucketRateLimiter(int capacity, long leakIntervalMillis, LongSupplier clockMillis) {
        // 校验容量契约
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity >= 1 required");
        }
        // 校验漏水间隔契约
        if (leakIntervalMillis < 1) {
            throw new IllegalArgumentException("leakIntervalMillis >= 1 required");
        }
        // 时钟非空校验，触发 NPE 符合契约
        this.clockMillis = Objects.requireNonNull(clockMillis, "clockMillis must not be null");

        this.capacity = capacity;
        this.leakIntervalMillis = leakIntervalMillis;
        // 转纳秒，后续统一纳秒做时间运算
        this.leakIntervalNs = leakIntervalMillis * 1_000_000L;

        // 获取初始时刻，桶初始水位 0，余数 0（桶是空的）
        long now = clockMillis.getAsLong();
        this.stateRef = new AtomicReference<>(new State(0, now, 0));
    }


    /**
     * 尝试申请 permits 个许可
     * 流程固定：
     * 1. 参数校验
     * 2. 读取旧状态 + 当前时间，校验时钟回拨
     * 3. 计算时间差，加上上次遗留余数，算出可以漏多少许可、新余数
     * 4. 水位减去漏出数量，最低钳位到 0（桶不能是负水位）
     * 5. 判断：加水之后水位是否不超过容量
     * 6. 满足条件：生成新状态，CAS 更新；成功返回 true
     * 7. 不满足：直接返回 false，水位不变
     * 8. CAS 失败：其他线程抢先更新，自旋重试
     *
     * @param permits 要申请的许可数量，必须 > 0
     * @return true 全部许可拿到；false 拿不到，一个都不接收
     */
    @Override
    public boolean tryAcquire(int permits) {
        // 契约：permits <= 0 抛出异常
        if (permits <= 0) {
            throw new IllegalArgumentException("permits > 0 required");
        }

        // CAS 自旋循环
        while (true) {
            // 读取一份当前状态快照
            State old = stateRef.get();
            long nowMs = clockMillis.getAsLong();

            // 契约：时钟回拨检测，时间不能倒退
            if (nowMs < old.lastTimeMs) {
                throw new IllegalStateException("clock moved backwards");
            }

            // 距离上一次状态更新过去了多少毫秒
            long deltaMs = nowMs - old.lastTimeMs;
            // 换算成纳秒，和上次遗留余数相加
            long deltaNs = deltaMs * 1_000_000L;
            long totalNs = deltaNs + old.remainderNs;

            // 一共可以漏出去多少个许可：完整间隔的数量
            long leakCount = totalNs / leakIntervalNs;
            // 剩下不足一个间隔的时间，保存为新余数，留给下一次调用
            long newRemainderNs = totalNs % leakIntervalNs;

            // 漏水之后的水位，不能小于 0
            long newLevel = Math.max(0, old.level - leakCount);

            // 判断是否装得下本次申请的许可：全部成功 / 全部失败，不部分接收
            boolean canAccept = newLevel + permits <= capacity;
            if (!canAccept) {
                // 装不下，状态不变，直接返回 false
                return false;
            }

            // 可以接收：水位加上本次申请量，生成新状态快照
            State nextState = new State(newLevel + permits, nowMs, newRemainderNs);

            // CAS：只有当前还是 old 状态的时候，才更新为 nextState
            if (stateRef.compareAndSet(old, nextState)) {
                // 更新成功，许可获取成功
                return true;
            }
            // CAS 失败：说明别的线程已经修改了状态，回到循环头部重试
        }
    }
}
