package com.backend.essentials.cache;

/**
 * 手撕题 04：O(1) LRU 缓存。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code capacity >= 1}，否则构造抛 {@link IllegalArgumentException}。</li>
 *   <li>key / value 不能为 null；{@link #get} 命中返回值并把该 key 标记为最近使用；
 *       未命中返回 null 且不改变顺序。</li>
 *   <li>{@link #put} 对已存在 key 只更新 value 并标记最近使用，不增加容量；
 *       对新 key 在满容量时先淘汰最久未使用的 key。</li>
 *   <li>{@link #remove} 返回被移除的 value，不存在返回 null；{@link #clear} 清空。</li>
 *   <li>{@code get/put/remove/size} 平均时间复杂度 O(1)，不使用 LinkedHashMap；
 *       本练习不要求 LRU 本身线程安全，但 README 的进阶题会要求你加锁/并发改造。</li>
 * </ul>
 */
public final class LruCache<K, V> {

    public LruCache(int capacity) {
        throw new UnsupportedOperationException("TODO: 手撕实现 LruCache 构造");
    }

    public V get(K key) {
        throw new UnsupportedOperationException("TODO: 手撕实现 LruCache.get");
    }

    public void put(K key, V value) {
        throw new UnsupportedOperationException("TODO: 手撕实现 LruCache.put");
    }

    public V remove(K key) {
        throw new UnsupportedOperationException("TODO: 手撕实现 LruCache.remove");
    }

    public int size() {
        throw new UnsupportedOperationException("TODO: 手撕实现 LruCache.size");
    }

    public int capacity() {
        throw new UnsupportedOperationException("TODO: 手撕实现 LruCache.capacity");
    }

    public void clear() {
        throw new UnsupportedOperationException("TODO: 手撕实现 LruCache.clear");
    }
}
