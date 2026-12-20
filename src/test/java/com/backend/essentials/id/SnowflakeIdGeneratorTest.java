package com.backend.essentials.id;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnowflakeIdGeneratorTest {

    @Test
    void packsTimestampDatacenterWorkerAndSequenceBits() {
        long epoch = 1_000_000L;
        AtomicLong now = new AtomicLong(epoch + 123L);
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(5, 9, epoch, now::get);

        long expectedBase = (123L << 22) | (5L << 17) | (9L << 12);
        long first = generator.nextId();
        long second = generator.nextId();
        assertEquals(expectedBase, first);
        assertEquals(expectedBase | 1L, second);
        assertEquals(0L, first >>> 63, "符号位必须恒为 0");
        assertEquals(epoch + 123L, epoch + (first >>> 22));
        assertEquals(5L, (first >>> 17) & 0x1FL);
        assertEquals(9L, (first >>> 12) & 0x1FL);
        assertEquals(0L, first & 0xFFFL);
    }

    @Test
    void advancesToNextMillisecondWhenSequenceIsExhausted() {
        long epoch = 1_600_000_000_000L;
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 2, epoch, System::currentTimeMillis);
        Set<Long> ids = new HashSet<>();
        long previous = -1L;
        for (int i = 0; i < 10_000; i++) {
            long id = generator.nextId();
            assertTrue(id > previous, "ID 必须严格递增");
            assertTrue(ids.add(id), "ID 不得重复");
            previous = id;
        }
    }

    @Test
    void rejectsClockRollbackAndTimesBeforeEpoch() {
        long epoch = 10_000L;
        AtomicLong now = new AtomicLong(20_000L);
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(0, 0, epoch, now::get);
        generator.nextId();
        now.set(19_999L);
        assertThrows(IllegalStateException.class, generator::nextId);

        SnowflakeIdGenerator beforeEpoch = new SnowflakeIdGenerator(0, 0, epoch, () -> 9_999L);
        assertThrows(IllegalStateException.class, beforeEpoch::nextId);
    }

    @Test
    void generatedIdsAreUniqueAcrossConcurrentThreads() throws Exception {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(3, 7, 1_600_000_000_000L, System::currentTimeMillis);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<List<Long>>> futures = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                futures.add(pool.submit(() -> {
                    List<Long> local = new ArrayList<>(2_000);
                    for (int i = 0; i < 2_000; i++) {
                        local.add(generator.nextId());
                    }
                    return local;
                }));
            }
            Set<Long> all = new HashSet<>();
            for (Future<List<Long>> future : futures) {
                for (Long id : future.get(10, TimeUnit.SECONDS)) {
                    assertTrue(all.add(id), "并发生成的 ID 重复：" + id);
                }
            }
            assertEquals(16_000, all.size());
            assertTrue(Collections.min(all) > 0L);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void validatesWorkerDatacenterEpochAndClock() {
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(-1, 0, 0, () -> 100L));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(32, 0, 0, () -> 100L));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(0, -1, 0, () -> 100L));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(0, 32, 0, () -> 100L));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(0, 0, -1, () -> 100L));
        assertThrows(NullPointerException.class, () -> new SnowflakeIdGenerator(0, 0, 0, null));
    }
}
