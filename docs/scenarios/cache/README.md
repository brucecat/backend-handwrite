# LRU 缓存 · 场景手册

> 从「手撕 O(1) LRU」到「带过期时间的 LRU」：同一个缓存问题，多一个 TTL 维度，淘汰条件就变成两条线。

## 场景索引

| 编号 | 场景页 | 一句话 | 仓库状态 |
| --- | --- | --- | --- |
| 01 | [LRU：get 也要“续命”](01-lru-basics.md) | HashMap + 双向链表；get 命中移到头，满容量淘汰尾 | [`LruCache`](../../../src/main/java/com/backend/essentials/cache/LruCache.java)（已有题，待手撕） |
| 02 | [带过期时间的 LRU](02-lru-with-ttl.md) | 每节点多存 `expireAt`；TTL 与 LRU 是两条独立的线 | 场景扩展（暂无 TTL 手写类） |

## 当前 `LruCache` 契约速览（来自 Javadoc）

- `capacity >= 1`，否则 `IllegalArgumentException`；`key` / `value` 不能为 `null`。
- `get` 命中返回值并标记为最近使用；未命中返回 `null` 且不改变顺序。
- `put` 已存在 key 只更新 value 并标记最近使用，不增加容量；新 key 满容量时先淘汰最久未使用的 key。
- `remove` 返回被移除的 value，不存在返回 `null`；`clear` 清空。
- `get/put/remove/size` 平均 `O(1)`，不使用 `LinkedHashMap`；本练习不要求 LRU 本身线程安全。

验收测试：[`LruCacheTest`](../../../src/test/java/com/backend/essentials/cache/LruCacheTest.java)。当前类仍是 `TODO` 占位，测试会按预期失败。

## 学习路径

1. [场景 01](01-lru-basics.md)：先把手写 LRU 的指针操作、容量边界、`get` 刷新顺序过一遍。
2. [场景 02](02-lru-with-ttl.md)：加上 `expireAt`，想清楚「惰性过期 / 主动清理」「固定 TTL / 滑动 TTL」「过期节点占容量」这三个问题。

## 面试横向对比

- **LRU vs LFU**：LRU 看最近访问时间，适合有明显局部性的热点；LFU 看频次，适合长期热点但可能被历史高频污染；两者都与 TTL 是正交维度。
- **严格 LRU vs Redis 近似 LRU**：Redis 用采样淘汰而不是维护完整双向链表，省内存但可能选不到真正最久未用的。
- **LRU + TTL**：Redis 中 `maxmemory-policy allkeys-lru` 与 key 的 `expire` 是两套机制：过期是「还能不能用」，LRU 是「内存满了淘汰谁」。
