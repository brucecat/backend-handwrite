package com.backend.essentials.queue;

import java.util.concurrent.TimeUnit;

/**
 * 手撕题 08：自研有界阻塞队列（生产者-消费者）。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code capacity >= 1}，否则构造抛 {@link IllegalArgumentException}；元素不能为 null。</li>
 *   <li>FIFO；{@link #put} 在队满时阻塞，{@link #take} 在队空时阻塞。</li>
 *   <li>{@link #offer(Object, long, TimeUnit)} / {@link #poll(long, TimeUnit)}：
 *       超时返回 false / null；被中断抛 {@link InterruptedException}（与 JDK 阻塞方法一致，
 *       等待抛出时中断标记被清除，由调用方决定是否恢复）。</li>
 *   <li>{@link #shutdown()} 幂等；调用后不再接受新 offer/put（offer 返回 false，put 抛
 *       {@link IllegalStateException}）；已经入队的元素仍可被 take/poll 取完。</li>
 *   <li>所有方法线程安全；禁止直接委托 {@link java.util.concurrent.ArrayBlockingQueue} 等现成阻塞队列。</li>
 * </ul>
 */
public final class BoundedBlockingQueue<T> {

    public BoundedBlockingQueue(int capacity) {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue 构造");
    }

    public void put(T item) throws InterruptedException {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.put");
    }

    public T take() throws InterruptedException {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.take");
    }

    public boolean offer(T item, long timeout, TimeUnit unit) throws InterruptedException {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.offer");
    }

    public T poll(long timeout, TimeUnit unit) throws InterruptedException {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.poll");
    }

    public boolean offer(T item) {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.offer 非阻塞");
    }

    public T poll() {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.poll 非阻塞");
    }

    public int size() {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.size");
    }

    public boolean isEmpty() {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.isEmpty");
    }

    public int remainingCapacity() {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.remainingCapacity");
    }

    public void shutdown() {
        throw new UnsupportedOperationException("TODO: 手撕实现 BoundedBlockingQueue.shutdown");
    }
}
