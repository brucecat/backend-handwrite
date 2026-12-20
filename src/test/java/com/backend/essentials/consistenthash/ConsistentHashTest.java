package com.backend.essentials.consistenthash;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsistentHashTest {

    private static final HashFunction FIXTURE_HASH = value -> switch (value) {
        case "A#0" -> 10L;
        case "A#1" -> 30L;
        case "B#0" -> 20L;
        case "B#1" -> 40L;
        case "C#0" -> 50L;
        case "C#1" -> 70L;
        default -> Long.parseLong(value.substring(2));
    };

    @Test
    void emptyRingReturnsEmpty() {
        ConsistentHash<String> ring = new ConsistentHash<>(2, FIXTURE_HASH);
        assertEquals(Optional.empty(), ring.locate("k-05"));
        assertEquals(0, ring.size());
        assertEquals(0, ring.virtualNodeCount());
        assertThrows(NullPointerException.class, () -> ring.locate(null));
    }

    @Test
    void routesClockwiseOnHashRingAndHandlesWrapAround() {
        ConsistentHash<String> ring = new ConsistentHash<>(2, FIXTURE_HASH);
        ring.addNode("A");
        ring.addNode("B");
        ring.addNode("C");

        assertEquals(3, ring.size());
        assertEquals(6, ring.virtualNodeCount());
        assertEquals(Optional.of("A"), ring.locate("k-05"));
        assertEquals(Optional.of("A"), ring.locate("k-10"));
        assertEquals(Optional.of("B"), ring.locate("k-15"));
        assertEquals(Optional.of("A"), ring.locate("k-25"));
        assertEquals(Optional.of("B"), ring.locate("k-35"));
        assertEquals(Optional.of("C"), ring.locate("k-45"));
        assertEquals(Optional.of("C"), ring.locate("k-65"));
        assertEquals(Optional.of("A"), ring.locate("k-75"), "超过最大虚拟节点后应回绕到环首");
    }

    @Test
    void addIsIdempotentAndRemoveCleansAllVirtualNodes() {
        ConsistentHash<String> ring = new ConsistentHash<>(2, FIXTURE_HASH);
        ring.addNode("A");
        ring.addNode("A");
        assertEquals(1, ring.size());
        assertEquals(2, ring.virtualNodeCount());

        ring.addNode("B");
        ring.addNode("C");
        assertTrue(ring.removeNode("A"));
        assertFalse(ring.removeNode("A"));
        assertEquals(2, ring.size());
        assertEquals(4, ring.virtualNodeCount());

        assertEquals(Optional.of("B"), ring.locate("k-05"));
        assertEquals(Optional.of("B"), ring.locate("k-25"));
        assertEquals(Optional.of("C"), ring.locate("k-45"));

        ring.addNode("A");
        assertEquals(Optional.of("A"), ring.locate("k-05"));
    }

    @Test
    void hashCollisionsKeepEarlierNodeAndRemovingUncoversNext() {
        ConsistentHash<String> ring = new ConsistentHash<>(2, ignored -> 0L);
        ring.addNode("A");
        ring.addNode("B");
        ring.addNode("C");

        assertEquals(3, ring.size());
        assertEquals(6, ring.virtualNodeCount());
        assertEquals(Optional.of("A"), ring.locate("anything"));
        assertTrue(ring.removeNode("A"));
        assertEquals(Optional.of("B"), ring.locate("anything"));
        assertTrue(ring.removeNode("B"));
        assertEquals(Optional.of("C"), ring.locate("anything"));
        assertTrue(ring.removeNode("C"));
        assertEquals(Optional.empty(), ring.locate("anything"));
    }

    @Test
    void virtualNodesDistributeKeysAcrossNodes() {
        HashFunction fnv = value -> {
            long hash = 0xcbf29ce484222325L;
            for (byte b : value.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
                hash ^= (b & 0xffL);
                hash *= 0x100000001b3L;
            }
            return hash;
        };
        ConsistentHash<String> ring = new ConsistentHash<>(200, fnv);
        ring.addNode("node-1");
        ring.addNode("node-2");
        ring.addNode("node-3");

        Map<String, Integer> counts = new HashMap<>();
        int total = 30_000;
        for (int i = 0; i < total; i++) {
            String owner = ring.locate("user-" + i).orElseThrow();
            counts.merge(owner, 1, Integer::sum);
        }
        assertEquals(3, counts.size());
        for (String node : new String[]{"node-1", "node-2", "node-3"}) {
            int count = counts.getOrDefault(node, 0);
            assertTrue(count > 6_000 && count < 14_000,
                    "节点 " + node + " 分布异常：" + count + " / " + total);
        }
    }

    @Test
    void rejectsInvalidConstructorArguments() {
        assertThrows(IllegalArgumentException.class, () -> new ConsistentHash<String>(0, FIXTURE_HASH));
        assertThrows(IllegalArgumentException.class, () -> new ConsistentHash<String>(-3, FIXTURE_HASH));
        assertThrows(NullPointerException.class, () -> new ConsistentHash<String>(3, null));
    }
}
