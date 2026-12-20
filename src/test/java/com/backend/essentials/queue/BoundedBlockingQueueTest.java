package com.backend.essentials.queue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoundedBlockingQueueTest {

    @Test
    void nonBlockingOfferAndPollRespectFifoAndCapacity() {
        BoundedBlockingQueue<String> queue = new BoundedBlockingQueue<>(2);
        assertTrue(queue.isEmpty());
        assertEquals(2, queue.remainingCapacity());
        assertNull(queue.poll());

        assertTrue(queue.offer("A"));
        assertTrue(queue.offer("B"));
        assertFalse(queue.offer("C"));
        assertEquals(2, queue.size());
        assertEquals(0, queue.remainingCapacity());
        assertFalse(queue.isEmpty());

        assertEquals("A", queue.poll());
        assertEquals("B", queue.poll());
        assertNull(queue.poll());
        assertEquals(2, queue.remainingCapacity());
    }

    @Test
    void putBlocksWhenFullAndWakesAfterTake() throws Exception {
        BoundedBlockingQueue<Integer> queue = new BoundedBlockingQueue<>(2);
        queue.put(1);
        queue.put(2);
        AtomicBoolean returned = new AtomicBoolean(false);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread producer = new Thread(() -> {
            try {
                queue.put(3);
                returned.set(true);
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        producer.start();
        Thread.sleep(100);
        assertTrue(producer.isAlive());
        assertFalse(returned.get(), "队列已满时 put 必须阻塞");
        assertEquals(2, queue.size());

        assertEquals(1, queue.take());
        producer.join(3_000);
        assertFalse(producer.isAlive());
        assertNull(failure.get());
        assertTrue(returned.get());
        assertEquals(2, queue.size());
        assertEquals(2, queue.take());
        assertEquals(3, queue.take());
    }

    @Test
    void takeBlocksWhenEmptyAndWakesAfterPut() throws Exception {
        BoundedBlockingQueue<String> queue = new BoundedBlockingQueue<>(1);
        AtomicReference<String> taken = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread consumer = new Thread(() -> {
            try {
                taken.set(queue.take());
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        consumer.start();
        Thread.sleep(100);
        assertTrue(consumer.isAlive());
        assertNull(taken.get(), "队列为空时 take 必须阻塞");
        assertTrue(queue.offer("wake-up"));
        consumer.join(3_000);
        assertFalse(consumer.isAlive());
        assertNull(failure.get());
        assertEquals("wake-up", taken.get());
        assertTrue(queue.isEmpty());
    }

    @Test
    void timedOfferAndPollReturnOnTimeoutAndTransferElements() throws Exception {
        BoundedBlockingQueue<String> queue = new BoundedBlockingQueue<>(1);
        assertTrue(queue.offer("first", 100, TimeUnit.MILLISECONDS));
        long started = System.nanoTime();
        assertFalse(queue.offer("second", 80, TimeUnit.MILLISECONDS));
        long offerElapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        assertTrue(offerElapsedMs >= 50, "offer 应等待到超时，而不是立即失败，实际 " + offerElapsedMs + "ms");
        assertEquals("first", queue.poll(100, TimeUnit.MILLISECONDS));

        started = System.nanoTime();
        assertNull(queue.poll(80, TimeUnit.MILLISECONDS));
        long pollElapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        assertTrue(pollElapsedMs >= 50, "poll 应等待到超时，实际 " + pollElapsedMs + "ms");
    }

    @Test
    void blockingWaitThrowsInterruptedExceptionAndKeepsJdkInterruptSemantics() throws Exception {
        BoundedBlockingQueue<String> queue = new BoundedBlockingQueue<>(1);
        AtomicBoolean interrupted = new AtomicBoolean(false);
        AtomicBoolean flagRestored = new AtomicBoolean(false);
        Thread consumer = new Thread(() -> {
            try {
                queue.take();
            } catch (InterruptedException e) {
                interrupted.set(true);
                flagRestored.set(Thread.currentThread().isInterrupted());
            }
        });
        consumer.start();
        Thread.sleep(80);
        consumer.interrupt();
        consumer.join(2_000);
        assertTrue(interrupted.get());
        assertFalse(flagRestored.get(), "Condition.await 抛出 InterruptedException 时清除中断标记");
    }

    @Test
    void shutdownRejectsNewElementsButDrainsExistingOnes() throws Exception {
        BoundedBlockingQueue<Integer> queue = new BoundedBlockingQueue<>(2);
        queue.put(1);
        queue.put(2);
        queue.shutdown();
        assertFalse(queue.offer(3));
        assertFalse(queue.offer(3, 10, TimeUnit.MILLISECONDS));
        assertThrows(IllegalStateException.class, () -> queue.put(3));
        assertEquals(1, queue.poll());
        assertEquals(2, queue.poll());
        assertTrue(queue.isEmpty());
        assertEquals(2, queue.remainingCapacity());
    }

    @Test
    void supportsConcurrentProducersAndConsumersWithoutLossOrDuplicate() throws Exception {
        BoundedBlockingQueue<Integer> queue = new BoundedBlockingQueue<>(16);
        int producers = 4;
        int perProducer = 200;
        int consumers = 2;
        int perConsumer = producers * perProducer / consumers;
        ExecutorService pool = Executors.newFixedThreadPool(producers + consumers);
        AtomicInteger consumedCount = new AtomicInteger();
        AtomicInteger sum = new AtomicInteger();
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int p = 0; p < producers; p++) {
                int producerId = p;
                futures.add(pool.submit(() -> {
                    for (int i = 0; i < perProducer; i++) {
                        queue.put(producerId * perProducer + i);
                    }
                    return null;
                }));
            }
            for (int c = 0; c < consumers; c++) {
                futures.add(pool.submit(() -> {
                    for (int i = 0; i < perConsumer; i++) {
                        int value = queue.take();
                        consumedCount.incrementAndGet();
                        sum.addAndGet(value);
                    }
                    return null;
                }));
            }
            for (Future<?> future : futures) {
                future.get(8, TimeUnit.SECONDS);
            }
            int total = producers * perProducer;
            assertEquals(total, consumedCount.get());
            assertEquals(total * (total - 1) / 2, sum.get());
            assertTrue(queue.isEmpty());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void validatesCapacityAndRejectsNullElements() {
        assertThrows(IllegalArgumentException.class, () -> new BoundedBlockingQueue<String>(0));
        assertThrows(IllegalArgumentException.class, () -> new BoundedBlockingQueue<String>(-1));
        BoundedBlockingQueue<String> queue = new BoundedBlockingQueue<>(1);
        assertThrows(NullPointerException.class, () -> queue.offer(null));
        assertThrows(NullPointerException.class, () -> queue.offer(null, 1, TimeUnit.MILLISECONDS));
        assertThrows(NullPointerException.class, () -> {
            try {
                queue.put(null);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            }
        });
    }
}
