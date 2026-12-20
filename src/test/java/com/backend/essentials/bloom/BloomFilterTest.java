package com.backend.essentials.bloom;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BloomFilterTest {

    @Test
    void derivesOptimalBitAndHashCountsFromFormula() {
        int expectedInsertions = 2_000;
        double falsePositiveProbability = 0.01;
        BloomFilter filter = new BloomFilter(expectedInsertions, falsePositiveProbability);

        double ln2 = Math.log(2.0);
        int expectedBits = (int) Math.ceil(-expectedInsertions * Math.log(falsePositiveProbability) / (ln2 * ln2));
        int expectedHashes = Math.max(1, (int) Math.round(expectedBits / (double) expectedInsertions * ln2));
        assertEquals(expectedBits, filter.bitSize());
        assertEquals(expectedHashes, filter.hashFunctionCount());
        assertTrue(filter.hashFunctionCount() >= 2);
    }

    @Test
    void neverHasFalseNegativesAndKeepsFalsePositiveRateBounded() {
        int inserted = 2_000;
        BloomFilter filter = new BloomFilter(inserted, 0.01);
        assertFalse(filter.mightContain("not-present-before-add"));
        for (int i = 0; i < inserted; i++) {
            filter.add("member-" + i);
        }
        for (int i = 0; i < inserted; i++) {
            assertTrue(filter.mightContain("member-" + i), "已添加元素不允许假阴性：" + i);
        }

        int probes = 10_000;
        int falsePositives = 0;
        for (int i = 0; i < probes; i++) {
            if (filter.mightContain("outsider-" + i)) {
                falsePositives++;
            }
        }
        double observedRate = falsePositives / (double) probes;
        assertTrue(observedRate <= 0.03,
                "目标假阳性率 1%，观测 " + String.format("%.4f", observedRate) + "，超出测试容差");
    }

    @Test
    void addAndMightContainAreSafeUnderConcurrentUse() throws Exception {
        BloomFilter filter = new BloomFilter(4_000, 0.01);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                int threadId = t;
                futures.add(pool.submit(() -> {
                    for (int i = 0; i < 500; i++) {
                        filter.add("concurrent-" + threadId + "-" + i);
                    }
                }));
            }
            for (Future<?> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }
            for (int t = 0; t < 8; t++) {
                for (int i = 0; i < 500; i++) {
                    assertTrue(filter.mightContain("concurrent-" + t + "-" + i));
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void validatesConstructorAndRejectsNullElements() {
        assertThrows(IllegalArgumentException.class, () -> new BloomFilter(0, 0.01));
        assertThrows(IllegalArgumentException.class, () -> new BloomFilter(-1, 0.01));
        assertThrows(IllegalArgumentException.class, () -> new BloomFilter(10, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new BloomFilter(10, 1.0));
        assertThrows(IllegalArgumentException.class, () -> new BloomFilter(10, Double.NaN));

        BloomFilter filter = new BloomFilter(10, 0.01);
        assertThrows(NullPointerException.class, () -> filter.add(null));
        assertThrows(NullPointerException.class, () -> filter.mightContain(null));
    }
}
