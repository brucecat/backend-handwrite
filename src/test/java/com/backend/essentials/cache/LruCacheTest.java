package com.backend.essentials.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LruCacheTest {

    @Test
    void evictsLeastRecentlyUsedAndGetRefreshesRecency() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        assertNull(cache.get("A"));
        cache.put("A", 1);
        cache.put("B", 2);
        assertEquals(1, cache.get("A"));
        cache.put("C", 3);

        assertNull(cache.get("B"), "B 是最久未使用的 key，应被淘汰");
        assertEquals(1, cache.get("A"));
        assertEquals(3, cache.get("C"));
        assertEquals(2, cache.size());
        assertEquals(2, cache.capacity());
    }

    @Test
    void putExistingKeyUpdatesValueWithoutEvictionAndRefreshesRecency() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("A", 10);
        cache.put("C", 3);

        assertEquals(10, cache.get("A"));
        assertNull(cache.get("B"));
        assertEquals(3, cache.get("C"));
        assertEquals(2, cache.size());
    }

    @Test
    void removeFreesCapacityAndClearResetsCache() {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("A", 1);
        cache.put("B", 2);
        assertEquals(1, cache.remove("A"));
        assertNull(cache.remove("A"));
        assertEquals(1, cache.size());

        cache.put("C", 3);
        assertEquals(2, cache.get("B"));
        assertEquals(3, cache.get("C"));

        cache.clear();
        assertEquals(0, cache.size());
        assertNull(cache.get("B"));
        assertNull(cache.get("C"));
    }

    @Test
    void capacityOneEvictsPreviousEntry() {
        LruCache<Integer, String> cache = new LruCache<>(1);
        cache.put(1, "one");
        assertEquals("one", cache.get(1));
        cache.put(2, "two");
        assertNull(cache.get(1));
        assertEquals("two", cache.get(2));
        cache.put(2, "TWO");
        assertEquals("TWO", cache.get(2));
        assertEquals(1, cache.size());
    }

    @Test
    void validatesCapacityAndRejectsNullKeyOrValue() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, String>(0));
        assertThrows(IllegalArgumentException.class, () -> new LruCache<String, String>(-1));

        LruCache<String, String> cache = new LruCache<>(2);
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, "v"));
        assertThrows(NullPointerException.class, () -> cache.put("k", null));
        assertThrows(NullPointerException.class, () -> cache.remove(null));
    }
}
