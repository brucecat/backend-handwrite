package com.backend.essentials.ratelimit;

import java.util.concurrent.atomic.AtomicLong;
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
    /**
     * 令牌桶最大容量：桶里最多能存放多少令牌
     * 令牌放满之后，再多出来的时间也不会继续生成令牌
     */
    private final int capacity;

    /**
     * 生成 1 个令牌所需要的时间（毫秒）
     * 例如 refillIntervalMillis = 1000：每 1 秒产生 1 个令牌
     */
    private final long refillIntervalMillis;

    /**
     * 时间源，支持外部注入
     * 好处：单元测试可以自己控制时间，不用依赖系统真实时钟
     */
    private final LongSupplier clockMillis;

    /**
     * lastRefillTime：上一次我们计算、更新令牌的时间点
     * 不是“上一次补令牌的时刻”，而是上一次 tryAcquire 进来做计算的时间
     */
    private final AtomicLong lastRefillTime;

    /**
     * leftoverTime：残余时间
     * 两次请求之间的时间差，除了凑出整数个令牌之外，剩下不够生成一个令牌的时间
     * 契约强制要求：不能丢掉，下次请求进来继续累加
     */
    private final AtomicLong leftoverTime;


    /**
     * 令牌桶里当前的令牌数量
     */
    private final AtomicLong tokenCount;


    /**
     * lastClockTime：上一次读取到的时钟值
     * 用来检测时钟回拨（机器时间被调小），一旦发现时间倒流抛异常
     */
    private final AtomicLong lastClockTime;

    /**
     * 构造方法，完成参数校验 + 初始化状态
     *
     * @param capacity             桶最大令牌数量
     * @param refillIntervalMillis 生成单个令牌需要的毫秒数
     * @param clockMillis          时间获取函数
     */
    public TokenBucketRateLimiter(int capacity, long refillIntervalMillis, LongSupplier clockMillis) {
        // 契约校验：容量必须 ≥ 1
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity >= 1 required");
        }
        // 契约校验：生成一个令牌的间隔 ≥ 1ms
        if (refillIntervalMillis < 1) {
            throw new IllegalArgumentException("refillIntervalMillis >= 1 required");
        }
        // 契约校验：时间源不能为 null
        if (clockMillis == null) {
            throw new NullPointerException("clockMillis must not be null");
        }

        this.capacity = capacity;
        this.refillIntervalMillis = refillIntervalMillis;
        this.clockMillis = clockMillis;

        // 拿到初始时间
        long now = clockMillis.getAsLong();

        // 契约：桶初始为满的
        this.tokenCount = new AtomicLong(capacity);
        this.lastRefillTime = new AtomicLong(now);
        this.leftoverTime = new AtomicLong(0);
        this.lastClockTime = new AtomicLong(now);
    }

    @Override
    public boolean tryAcquire(int permits) {
        // 契约：permits <= 0 抛 IllegalArgumentException，不能静默返回 false
        if (permits <= 0) {
            throw new IllegalArgumentException("permits must be > 0");
        }
        // 一次申请比桶总容量还大的数量永远无法满足，按额度不足返回 false
        if (permits > capacity) {
            return false;
        }

        // 自旋 CAS 循环：无锁并发安全方案
        // 多个线程竞争时，如果 CAS 失败，重新读取状态、重新计算
        while (true) {
            // 读取当前时间
            long now = clockMillis.getAsLong();
            long prevClock = lastClockTime.get();

            // 检测时钟回拨
            if (now < prevClock) {
                throw new IllegalStateException("clock moved backwards, now=" + now + ", prevClock=" + prevClock);
            }

            // 读取新旧快照：所有状态先读出来
            long prevRefill = lastRefillTime.get();
            long prevLeftover = leftoverTime.get();
            long prevTokens = tokenCount.get();

            // 距离上一次计算过了多久
            long deltaMs = now - prevRefill;

            // 总可用来生成令牌的时间 = 新增时间差 + 上次遗留下来的残余时间
            long totalAcc = deltaMs + prevLeftover;

            // 可以新增多少个完整令牌
            long addTokens = totalAcc / refillIntervalMillis;

            // 新的残余时间：除法取模，不够再生成一个令牌，保留下来
            long newLeftover = totalAcc % refillIntervalMillis;

            // 新令牌数量：原有 + 新增，但是不能超过桶上限 capacity
            long newTokenVal = Math.min(capacity, prevTokens + addTokens);

            // 【契约重点】一次申请必须一次性满足
            // 令牌不够：更新时间和残余时间状态，但是不扣令牌，返回 false
            if (newTokenVal < permits) {
                boolean f1 = lastRefillTime.compareAndSet(prevRefill, now);
                boolean f2 = leftoverTime.compareAndSet(prevLeftover, newLeftover);
                boolean f3 = lastClockTime.compareAndSet(prevClock, now);

                if (f1 && f2 && f3) {
                    return false;
                }

                // CAS 失败，别的线程抢先修改了状态，循环重试
                continue;
            }

            // 令牌充足：扣除本次申请的令牌数量
            long afterConsume = newTokenVal - permits;

            // 一次性 CAS 更新全部状态：时间点、残余时间、令牌数量、时钟记录
            boolean success = lastRefillTime.compareAndSet(prevRefill, now)
                    && leftoverTime.compareAndSet(prevLeftover, newLeftover)
                    && tokenCount.compareAndSet(prevTokens, afterConsume)
                    && lastClockTime.compareAndSet(prevClock, now);

            if (success) {
                return true;
            }
            // CAS 竞争失败，重新进入循环
        }
    }
}
