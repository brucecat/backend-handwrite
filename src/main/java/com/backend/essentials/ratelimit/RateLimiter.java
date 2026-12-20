package com.backend.essentials.ratelimit;

/**
 * 限流器统一契约。所有实现必须线程安全，{@code permits <= 0} 抛
 * {@link IllegalArgumentException}。
 */
public interface RateLimiter {

    /**
     * 尝试在当前时刻申请指定数量的许可。
     *
     * @return 申请成功返回 true 并消耗许可；额度不足返回 false，且不得部分消耗
     */
    boolean tryAcquire(int permits);

    /** 申请 1 个许可的快捷方法。 */
    default boolean tryAcquire() {
        return tryAcquire(1);
    }
}
