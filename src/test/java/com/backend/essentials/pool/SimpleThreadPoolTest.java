package com.backend.essentials.pool;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class SimpleThreadPoolTest {

    @Test
    void executesAcceptedTasksAndGracefullyTerminates() throws Exception {
        SimpleThreadPool pool = new SimpleThreadPool(2, 4, 16, 1_000);
        try {
            int taskCount = 200;
            CountDownLatch done = new CountDownLatch(taskCount);
            AtomicInteger sum = new AtomicInteger();
            for (int i = 1; i <= taskCount; i++) {
                int value = i;
                pool.execute(() -> {
                    sum.addAndGet(value);
                    done.countDown();
                });
            }
            assertTrue(done.await(5, TimeUnit.SECONDS), "所有已接受任务都应被执行");
            assertEquals(taskCount * (taskCount + 1) / 2, sum.get());

            pool.shutdown();
            assertTrue(pool.isShutdown());
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
            assertTrue(pool.isTerminated());
            assertEquals(taskCount, pool.getTaskCount());
            assertEquals(taskCount, pool.getCompletedTaskCount());
            assertEquals(0, pool.getPoolSize());
            assertEquals(0, pool.getQueueSize());
            assertThrows(RejectedExecutionException.class, () -> pool.execute(() -> { }));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void respectsCorePoolSizeQueueCapacityMaxPoolSizeAndRejectionHandler() throws Exception {
        int core = 2;
        int max = 4;
        int queueCapacity = 2;
        List<Runnable> rejected = Collections.synchronizedList(new ArrayList<>());
        SimpleThreadPool pool = new SimpleThreadPool(
                core, max, queueCapacity, 1_000, (task, executor) -> rejected.add(task));
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch blockersStarted = new CountDownLatch(4);
        try {
            Runnable blocker = () -> {
                blockersStarted.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            };
            pool.execute(blocker);
            pool.execute(blocker);
            awaitUntil(() -> pool.getPoolSize() == 2 && pool.getActiveCount() == 2, "应先启动两个核心线程");

            CountDownLatch queuedRan = new CountDownLatch(2);
            pool.execute(queuedRan::countDown);
            pool.execute(queuedRan::countDown);
            assertEquals(2, pool.getQueueSize());
            assertEquals(2, pool.getPoolSize(), "队列未满时不应创建非核心线程");

            pool.execute(blocker);
            pool.execute(blocker);
            assertTrue(blockersStarted.await(3, TimeUnit.SECONDS));
            awaitUntil(() -> pool.getPoolSize() == max, "应扩展到 maxPoolSize");
            assertEquals(4, pool.getActiveCount());
            assertEquals(2, pool.getQueueSize());

            pool.execute(() -> fail("超过 maxPoolSize 且队列已满时必须进入拒绝策略"));
            assertEquals(1, rejected.size());
            assertEquals(6, pool.getTaskCount(), "被拒绝任务不计入已接受任务");

            release.countDown();
            assertTrue(queuedRan.await(3, TimeUnit.SECONDS));
            awaitUntil(() -> pool.getCompletedTaskCount() == 6, "全部已接受任务应完成");
            pool.shutdown();
            assertTrue(pool.awaitTermination(3, TimeUnit.SECONDS));
            assertEquals(6, pool.getCompletedTaskCount());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void workerSurvivesTaskExceptionsAndContinuesWithLaterTasks() throws Exception {
        SimpleThreadPool pool = new SimpleThreadPool(1, 1, 4, 100);
        try {
            CountDownLatch done = new CountDownLatch(1);
            pool.execute(() -> {
                throw new IllegalStateException("simulated business exception");
            });
            pool.execute(() -> {
                throw new AssertionError("simulated error");
            });
            pool.execute(done::countDown);
            assertTrue(done.await(3, TimeUnit.SECONDS), "任务抛异常后工作线程必须继续执行队列任务");
            awaitUntil(() -> pool.getCompletedTaskCount() == 3, "异常结束的任务也应计入 completed");
            assertEquals(3, pool.getTaskCount());
            pool.shutdown();
            assertTrue(pool.awaitTermination(3, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void gracefulShutdownRejectsNewTasksButDrainsQueuedTasks() throws Exception {
        SimpleThreadPool pool = new SimpleThreadPool(1, 1, 4, 100);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        try {
            pool.execute(() -> {
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(started.await(3, TimeUnit.SECONDS));
            CountDownLatch queuedDone = new CountDownLatch(2);
            pool.execute(queuedDone::countDown);
            pool.execute(queuedDone::countDown);
            assertEquals(2, pool.getQueueSize());

            pool.shutdown();
            assertTrue(pool.isShutdown());
            assertThrows(RejectedExecutionException.class, () -> pool.execute(() -> { }));
            assertFalse(pool.awaitTermination(100, TimeUnit.MILLISECONDS),
                    "工作线程尚在执行任务时不能终止");

            release.countDown();
            assertTrue(queuedDone.await(3, TimeUnit.SECONDS), "shutdown 后必须执行已排队任务");
            assertTrue(pool.awaitTermination(3, TimeUnit.SECONDS));
            assertTrue(pool.isTerminated());
            assertEquals(3, pool.getCompletedTaskCount());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void shutdownNowReturnsUnstartedTasksInterruptsWorkerAndTerminates() throws Exception {
        SimpleThreadPool pool = new SimpleThreadPool(1, 1, 4, 100);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch blockerRelease = new CountDownLatch(1);
        AtomicBoolean interrupted = new AtomicBoolean(false);
        CountDownLatch queuedRan = new CountDownLatch(2);
        try {
            pool.execute(() -> {
                started.countDown();
                try {
                    blockerRelease.await();
                } catch (InterruptedException e) {
                    interrupted.set(true);
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(started.await(3, TimeUnit.SECONDS));
            pool.execute(queuedRan::countDown);
            pool.execute(queuedRan::countDown);
            assertEquals(2, pool.getQueueSize());

            List<Runnable> pending = pool.shutdownNow();
            assertEquals(2, pending.size(), "shutdownNow 应返回尚未开始的任务");
            assertTrue(pool.isShutdown());
            assertEquals(0, pool.getQueueSize());
            assertTrue(pool.awaitTermination(3, TimeUnit.SECONDS));
            assertTrue(interrupted.get(), "正在运行的任务应收到中断");
            assertTrue(pool.isTerminated());
            assertEquals(2, queuedRan.getCount(), "被移除队列的任务不应再执行");
            assertEquals(1, pool.getCompletedTaskCount());
            assertThrows(RejectedExecutionException.class, () -> pool.execute(() -> { }));
        } finally {
            blockerRelease.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void nonCoreWorkerExpiresAfterKeepAliveButCoreWorkerStays() throws Exception {
        SimpleThreadPool pool = new SimpleThreadPool(1, 2, 1, 60);
        CountDownLatch coreStarted = new CountDownLatch(1);
        CountDownLatch releaseCore = new CountDownLatch(1);
        try {
            pool.execute(() -> {
                coreStarted.countDown();
                try {
                    releaseCore.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(coreStarted.await(3, TimeUnit.SECONDS));

            CountDownLatch queuedDone = new CountDownLatch(1);
            pool.execute(queuedDone::countDown);
            CountDownLatch nonCoreTaskDone = new CountDownLatch(1);
            pool.execute(nonCoreTaskDone::countDown);
            assertTrue(nonCoreTaskDone.await(3, TimeUnit.SECONDS));
            assertTrue(queuedDone.await(3, TimeUnit.SECONDS));

            awaitUntil(() -> pool.getPoolSize() == 1,
                    "非核心线程空闲超过 keepAlive 后应退出，保留 corePoolSize 个核心线程");
            assertEquals(1, pool.getActiveCount());
            releaseCore.countDown();
            awaitUntil(() -> pool.getCompletedTaskCount() == 3, "3 个已接受任务应完成");
            awaitUntil(() -> pool.getPoolSize() == 1 && pool.getActiveCount() == 0,
                    "空闲核心线程不应自动退出");
            assertEquals(0, pool.getQueueSize());
            pool.shutdown();
            assertTrue(pool.awaitTermination(3, TimeUnit.SECONDS));
        } finally {
            releaseCore.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void validatesConstructorAndTaskArguments() {
        assertThrows(IllegalArgumentException.class, () -> new SimpleThreadPool(0, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new SimpleThreadPool(2, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new SimpleThreadPool(1, 2, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new SimpleThreadPool(1, 2, 1, -1));
        assertThrows(NullPointerException.class, () -> new SimpleThreadPool(1, 2, 1, 1, null));

        SimpleThreadPool pool = new SimpleThreadPool(1, 1, 1, 10);
        try {
            assertThrows(NullPointerException.class, () -> pool.execute(null));
        } finally {
            pool.shutdownNow();
        }
    }

    private static void awaitUntil(BooleanSupplier condition, String message) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() >= deadline) {
                fail(message);
            }
            Thread.sleep(10);
        }
    }
}
