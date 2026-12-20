package com.backend.essentials.pool;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * 手撕题 03：自研有界线程池（禁止直接委托给 ThreadPoolExecutor / ForkJoinPool / Executors）。
 *
 * <h2>构造契约</h2>
 * <ul>
 *   <li>{@code corePoolSize >= 1}、{@code maxPoolSize >= corePoolSize}、
 *       {@code queueCapacity >= 1}、{@code keepAliveMillis >= 0}，非法参数抛
 *       {@link IllegalArgumentException}；handler 为 null 抛 NPE。</li>
 *   <li>四参数构造使用默认拒绝策略：抛 {@link RejectedExecutionException}。</li>
 * </ul>
 *
 * <h2>任务调度契约</h2>
 * <ul>
 *   <li>提交顺序：运行中工作线程数少于 corePoolSize 时创建核心线程直接执行该任务；
 *       否则尝试入有界队列；入队失败且工作线程数小于 maxPoolSize 时创建非核心线程执行；
 *       仍无法处理（或池已关闭）时调用 {@link RejectedExecutionHandler}。null 任务抛 NPE。</li>
 *   <li>核心线程持续等待任务直到关闭；非核心线程空闲超过 keepAliveMillis 且当前线程数
 *       大于 corePoolSize 时可退出，线程数最终回落到 corePoolSize。</li>
 *   <li>任务抛出的 RuntimeException/Error 不得杀死工作线程；线程应继续处理后续任务。
 *       被拒绝的任务不计入 task/completed 统计，已接受任务失败仍计一次完成。</li>
 *   <li>{@link #shutdown()} 不再接受新任务，但必须先执行完队列中已接受的任务再终止；
 *       关闭后 execute 必须交给拒绝策略。</li>
 *   <li>{@link #shutdownNow()} 不再接受新任务，中断工作线程，并返回尚未开始执行的排队任务；
 *       正在运行的任务是否响应中断由任务自身决定，线程最终退出后 isTerminated 为 true。</li>
 *   <li>{@link #shutdown()} 与 {@link #shutdownNow()} 可重复调用且幂等；关闭后再次调用不得抛异常。</li>
 *   <li>{@link #awaitTermination} 在超时或线程被中断期间遵循标准约定；所有方法线程安全。</li>
 * </ul>
 *
 * <h2>可观测契约</h2>
 * <ul>
 *   <li>{@link #getPoolSize()} 当前存活工作线程数；{@link #getActiveCount()} 当前正在执行
 *       任务的线程数；{@link #getQueueSize()} 当前排队任务数。</li>
 *   <li>{@link #getTaskCount()} 累计已接受任务数；{@link #getCompletedTaskCount()} 累计
 *       已结束（无论正常或抛异常）的任务数。</li>
 * </ul>
 */
public final class SimpleThreadPool implements Executor {

    public SimpleThreadPool(
            int corePoolSize,
            int maxPoolSize,
            int queueCapacity,
            long keepAliveMillis,
            RejectedExecutionHandler rejectedHandler) {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool 构造");
    }

    public SimpleThreadPool(int corePoolSize, int maxPoolSize, int queueCapacity, long keepAliveMillis) {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool 默认拒绝策略构造");
    }

    @Override
    public void execute(Runnable task) {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.execute");
    }

    public void shutdown() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.shutdown");
    }

    public List<Runnable> shutdownNow() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.shutdownNow");
    }

    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.awaitTermination");
    }

    public boolean isShutdown() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.isShutdown");
    }

    public boolean isTerminated() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.isTerminated");
    }

    public int getPoolSize() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.getPoolSize");
    }

    public int getActiveCount() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.getActiveCount");
    }

    public int getQueueSize() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.getQueueSize");
    }

    public long getTaskCount() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.getTaskCount");
    }

    public long getCompletedTaskCount() {
        throw new UnsupportedOperationException("TODO: 手撕实现 SimpleThreadPool.getCompletedTaskCount");
    }
}
