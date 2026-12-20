package com.backend.essentials.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LfuCacheTest {

    @Test
    void evictsLowestFrequencyEntry() {
        LfuCache<String, Integer> cache = new LfuCache<>(2);
        cache.put("A", 1);
        cache.put("B", 2);
        assertEquals(1, cache.get("A"));
        cache.put("C", 3);

        assertNull(cache.get("B"), "B 频次为 1，应被淘汰");
        assertEquals(1, cache.get("A"));
        assertEquals(3, cache.get("C"));
        assertEquals(2, cache.size());
        assertEquals(2, cache.capacity());
    }

    @Test
    void tieOnFrequencyEvictsLeastRecentlyUsed() {
        LfuCache<String, Integer> cache = new LfuCache<>(2);
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        assertNull(cache.get("A"), "A/B 同为频次 1，但 A 更久未使用");
        assertEquals(2, cache.get("B"));
        assertEquals(3, cache.get("C"));
    }

    @Test
    void getAndPutExistingKeyBothIncreaseFrequencyAndRefreshRecency() {
        LfuCache<String, Integer> cache = new LfuCache<>(2);
        cache.put("A", 1);
        cache.put("B", 2);
        assertEquals(1, cache.get("A"));
        cache.put("A", 10);

        assertEquals(10, cache.get("A"));
        cache.put("C", 3);
        assertNull(cache.get("B"));
        assertEquals(10, cache.get("A"));
        assertEquals(3, cache.get("C"));
    }

    @Test
    void evictedAndMissingEntriesBehaveCorrectlyAtCapacityOne() {
        LfuCache<String, Integer> cache = new LfuCache<>(1);
        assertNull(cache.get("missing"));
        cache.put("A", 1);
        cache.put("B", 2);
        assertNull(cache.get("A"));
        assertEquals(2, cache.get("B"));
        cache.put("C", 3);
        assertNull(cache.get("B"));
        assertEquals(3, cache.get("C"));
        assertEquals(1, cache.size());
    }

    @Test
    void clearResetsStateAndArgumentsAreValidated() {
        assertThrows(IllegalArgumentException.class, () -> new LfuCache<String, String>(0));
        assertThrows(IllegalArgumentException.class, () -> new LfuCache<String, String>(-5));

        LfuCache<String, String> cache = new LfuCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, "v"));
        assertThrows(NullPointerException.class, () -> cache.put("k", null));

        cache.put("A", "a");
        cache.put("B", "b");
        cache.clear();
        assertEquals(0, cache.size());
        assertNull(cache.get("A"));
        cache.put("C", "c");
        assertEquals("c", cache.get("C"));
    }
}
