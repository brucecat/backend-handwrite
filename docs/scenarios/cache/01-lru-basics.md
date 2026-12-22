# 场景 01 · LRU：get 也要“续命”

> **一句话**：HashMap 负责 O(1) 找到节点，双向链表负责 O(1) 把最近使用的节点移到头、把最久未使用的节点从尾淘汰；**get 命中也是一次访问**，也要移到头。
>
> 所属专题：[LRU 缓存](README.md) · 对应实现：[`LruCache`](../../../src/main/java/com/backend/essentials/cache/LruCache.java)（已有题，待手撕）· 验收：[`LruCacheTest`](../../../src/test/java/com/backend/essentials/cache/LruCacheTest.java)

![场景 01 流程图：基础 LRU](../../diagrams/cache/lru-01-basic.svg)

## 场景

本地缓存只放得下少量热点数据（例如容量 2 或 200）。读请求多、写请求少：

- 最近被访问过的数据，下次继续命中的概率更高 → 留在缓存；
- 最久没被访问的数据更可能已经冷了 → 容量满时优先淘汰它。

数据结构：

```text
HashMap<key, Node>           O(1) 按 key 定位节点
head ⇄ nodeA ⇄ nodeB ⇄ tail  O(1) 移到链表头 / 摘除链表尾（用哨兵简化边界）
```

- 链表头 = 最近使用（MRU）
- 链表尾 = 最久未使用（LRU）
- 容量满时删除链表尾节点，同时从 `map` 删除它的 key。

## 主流程（对应流程图）

### `get(key)`

1. `map` 中查 key。
2. 命中：把节点移到链表头（标记最近使用），返回 value。
3. 未命中：返回 `null`，**不改变链表顺序**。

### `put(key, value)`

1. key 已存在：只更新 value，并移到链表头；**容量不变**，不会误淘汰别的 key。
2. key 不存在：先判断 `size == capacity`；满则删除链表尾（LRU）并从 `map` 移除该 key。
3. 新节点插到链表头并写入 `map`；`size` 加 1。

> 无论读写，所有指针操作都必须同步更新 `map` 与双向链表的 `prev/next`；顺序搞错就会出现「map 里有、链表里没有」的脏状态。

## 走一遍（测试例子，`capacity=2`）

```text
put("A", 1)          → 链表：A
put("B", 2)          → 链表：B → A           （B 最近使用）
get("A") → 1         → 链表：A → B           （A 被访问，移到头）
put("C", 3)          → 已满，淘汰尾 B；链表：C → A
get("B") → null      （被淘汰）
get("A") → 1；get("C") → 3；size() = 2
```

再看「更新已存在 key」：`put A=1, put B=2, put A=10 → put C=3`，淘汰的是 B 而不是 A（A 刚被更新），之后 `get("A") = 10`。

## 契约细节

- `capacity >= 1`；`get/put/remove(null)` 抛 `NullPointerException`；`put(key, null)` 也抛 NPE。
- `remove(key)` 返回被移除的 value，不存在返回 `null`；`clear()` 清空；`capacity()` 返回构造时的容量；`size()` 返回当前条目数。
- 平均 `O(1)`；题目要求手写哈希 + 双向链表，不用 `LinkedHashMap`。
- 本练习不要求 LRU 本身线程安全。

## 边界与易错点

- **`get` 也要移动**：只用 `put` 维护最近使用的实现不是 LRU；测试会先 `get("A")` 再 `put("C")` 验证淘汰的是 B。
- **`put` 已存在 key**：不能先「删除旧节点」再插入并错误地增加 `size`；直接更新与移动即可。
- **容量 1**：`put` 新 key 时先淘汰旧尾节点再插头；别让 `head` / `tail` 指向被删掉的节点。
- **未命中不改顺序**：`get` 未命中返回 `null`，不能把「空值」当成一次访问。
- **哨兵节点**：用 `head` / `tail` 两个哑节点可以让「空链表、单节点、头部/尾部删除」都不需要特殊判断，减少指针 bug。
- **别用 `LinkedHashMap`**：`accessOrder=true` 能一行实现，但这是面试要求手写的核心结构。
- **线程安全**：本练习不要求。生产上可用一把锁包住 get/put；分段锁能提高并发但会弱化全局 LRU 顺序，严格语义与吞吐要权衡。

## 面试追问

- 为什么用双向链表而不是单链表？哈希表里存节点引用有什么作用？
- 一次 `get` / `put` 最多需要改几处指针？`put` 已存在的 key 需要改变容量吗？
- `get` 命中时为什么也要移到头？LRU 的「最近」是写入时间还是访问时间？
- 容量为 1 时能不能正常工作？空缓存、尾节点就是头节点怎么处理？
- 线程安全 LRU 怎么实现？Redis 为什么用近似 LRU（采样）而不是完整链表？

## 下一步

[场景 02 · 带过期时间的 LRU](02-lru-with-ttl.md)
