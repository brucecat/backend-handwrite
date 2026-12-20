package com.backend.essentials.cache;

/**
 * 手撕题 05：O(1) LFU 缓存。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code capacity >= 1}，否则构造抛 {@link IllegalArgumentException}。</li>
 *   <li>key / value 不能为 null。新 key 初始访问频次为 1，并视为当前频次组里最近使用。</li>
 *   <li>{@link #get} 命中返回值，频次 +1，并刷新为当前频次组最近使用；未命中返回 null。</li>
 *   <li>{@link #put} 新 key 满容量时淘汰“访问频次最小”的 key；频次相同则淘汰
 *       “最久未使用”的 key。put 已存在 key 视为一次访问：更新 value、频次 +1、刷新最近使用。</li>
 *   <li>所有操作平均时间复杂度 O(1)（提示：按频次分组 + 每组一条双向链表；不要每次排序）。</li>
 *   <li>本练习不要求线程安全；不得直接调用现成 LFU 缓存库。</li>
 * </ul>
 */
public final class LfuCache<K, V> {

    public LfuCache(int capacity) {
        throw new UnsupportedOperationException("TODO: 手撕实现 LfuCache 构造");
    }

    public V get(K key) {
        throw new UnsupportedOperationException("TODO: 手撕实现 LfuCache.get");
    }

    public void put(K key, V value) {
        throw new UnsupportedOperationException("TODO: 手撕实现 LfuCache.put");
    }

    public int size() {
        throw new UnsupportedOperationException("TODO: 手撕实现 LfuCache.size");
    }

    public int capacity() {
        throw new UnsupportedOperationException("TODO: 手撕实现 LfuCache.capacity");
    }

    public void clear() {
        throw new UnsupportedOperationException("TODO: 手撕实现 LfuCache.clear");
    }
}
