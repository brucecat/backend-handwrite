package com.backend.essentials.id;

import java.util.function.LongSupplier;

/**
 * 手撕题 07：Snowflake 64 位分布式 ID。
 *
 * <h2>位布局（从高位到低位）</h2>
 * <pre>
 * 1 bit 符号位(恒 0) | 41 bit 相对 epoch 的毫秒时间戳 | 5 bit datacenterId | 5 bit workerId | 12 bit sequence
 * </pre>
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code datacenterId}、{@code workerId} 范围必须为 0..31，{@code epochMillis >= 0}，
 *       clock 非 null，否则隐含的构造参数校验失败：范围抛 {@link IllegalArgumentException}，
 *       clock 为 null 抛 NPE。</li>
 *   <li>同一毫秒内 sequence 从 0 递增到 4095；用尽后必须等待下一毫秒而不是覆盖/重复。</li>
 *   <li>时钟回拨（本次 now 小于上次生成使用的毫秒）必须抛 {@link IllegalStateException}，
 *       不允许生成重复或倒退 ID。</li>
 *   <li>now 小于 epoch 时抛 {@link IllegalStateException}。</li>
 *   <li>线程安全、单调递增（同一毫秒内按 sequence 递增）。</li>
 * </ul>
 */
public final class SnowflakeIdGenerator {

    public static final long MAX_WORKER_ID = 31L;
    public static final long MAX_DATACENTER_ID = 31L;
    public static final int SEQUENCE_BITS = 12;

    public SnowflakeIdGenerator(long datacenterId, long workerId, long epochMillis, LongSupplier clockMillis) {
        throw new UnsupportedOperationException("TODO: 手撕实现 SnowflakeIdGenerator 构造");
    }

    public long nextId() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SnowflakeIdGenerator.nextId");
    }
}
