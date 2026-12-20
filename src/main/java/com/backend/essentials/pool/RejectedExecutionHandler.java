package com.backend.essentials.pool;

/**
 * 自定义线程池的拒绝策略。
 */
@FunctionalInterface
public interface RejectedExecutionHandler {
    /**
     * 当队列已满且线程数达到 maxPoolSize，或线程池已经关闭时回调。
     */
    void rejectedExecution(Runnable task, SimpleThreadPool executor);
}
