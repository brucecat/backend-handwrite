package com.backend.essentials.loadbalance;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmoothWeightedRoundRobinTest {

    @Test
    void smoothSequenceMatchesNginxAlgorithmAndDistributionRatios() {
        SmoothWeightedRoundRobin<String> lb = new SmoothWeightedRoundRobin<>();
        lb.addNode("A", 5);
        lb.addNode("B", 1);
        lb.addNode("C", 1);
        List<String> cycle = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            cycle.add(lb.next().orElseThrow());
        }
        assertEquals(List.of("A", "A", "B", "A", "C", "A", "A"), cycle);

        AtomicInteger a = new AtomicInteger();
        AtomicInteger b = new AtomicInteger();
        AtomicInteger c = new AtomicInteger();
        for (int i = 0; i < 700; i++) {
            String node = lb.next().orElseThrow();
            switch (node) {
                case "A" -> a.incrementAndGet();
                case "B" -> b.incrementAndGet();
                case "C" -> c.incrementAndGet();
                default -> throw new AssertionError("unknown node " + node);
            }
        }
        assertEquals(500, a.get());
        assertEquals(100, b.get());
        assertEquals(100, c.get());
        assertEquals(3, lb.size());
    }

    @Test
    void smallerWeightsFollowSmoothOrder() {
        SmoothWeightedRoundRobin<String> lb = new SmoothWeightedRoundRobin<>();
        lb.addNode("A", 2);
        lb.addNode("B", 1);
        List<String> cycle = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            cycle.add(lb.next().orElseThrow());
        }
        assertEquals(List.of("A", "B", "A"), cycle);
    }

    @Test
    void removeUpdatesTotalWeightAndAllowsReAddingNode() {
        SmoothWeightedRoundRobin<String> lb = new SmoothWeightedRoundRobin<>();
        lb.addNode("A", 3);
        lb.addNode("B", 1);
        lb.addNode("C", 2);
        assertTrue(lb.removeNode("B"));
        assertFalse(lb.removeNode("B"));
        assertEquals(2, lb.size());

        AtomicInteger a = new AtomicInteger();
        AtomicInteger c = new AtomicInteger();
        for (int i = 0; i < 500; i++) {
            String node = lb.next().orElseThrow();
            assertFalse(node.equals("B"), "已移除节点不应被选中");
            if (node.equals("A")) {
                a.incrementAndGet();
            } else {
                c.incrementAndGet();
            }
        }
        assertEquals(300, a.get());
        assertEquals(200, c.get());

        lb.addNode("B", 1);
        assertEquals(3, lb.size());
    }

    @Test
    void emptyPoolReturnsEmptyOptional() {
        SmoothWeightedRoundRobin<String> lb = new SmoothWeightedRoundRobin<>();
        assertEquals(Optional.empty(), lb.next());
        assertEquals(0, lb.size());
    }

    @Test
    void concurrentNextPreservesExactWeightedTotals() throws Exception {
        SmoothWeightedRoundRobin<String> lb = new SmoothWeightedRoundRobin<>();
        lb.addNode("A", 3);
        lb.addNode("B", 1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        AtomicInteger a = new AtomicInteger();
        AtomicInteger b = new AtomicInteger();
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                futures.add(pool.submit(() -> {
                    for (int i = 0; i < 1_000; i++) {
                        String node = lb.next().orElseThrow();
                        if (node.equals("A")) {
                            a.incrementAndGet();
                        } else if (node.equals("B")) {
                            b.incrementAndGet();
                        } else {
                            throw new AssertionError("unknown node " + node);
                        }
                    }
                    return null;
                }));
            }
            for (Future<?> future : futures) {
                future.get(8, TimeUnit.SECONDS);
            }
            assertEquals(6_000, a.get());
            assertEquals(2_000, b.get());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void validatesNodeWeightAndDuplicates() {
        SmoothWeightedRoundRobin<String> lb = new SmoothWeightedRoundRobin<>();
        assertThrows(NullPointerException.class, () -> lb.addNode(null, 1));
        assertThrows(IllegalArgumentException.class, () -> lb.addNode("A", 0));
        assertThrows(IllegalArgumentException.class, () -> lb.addNode("A", -1));
        lb.addNode("A", 1);
        assertThrows(IllegalArgumentException.class, () -> lb.addNode("A", 2));
        assertThrows(NullPointerException.class, () -> lb.removeNode(null));
    }
}
