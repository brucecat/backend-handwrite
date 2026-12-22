# 场景 01 · 同一个 key，永远找到同一个节点

> **一句话**：节点集合不变时，同一个 key 的哈希位置固定，环上第一个顺时针虚拟节点也固定，所以路由是确定的。
>
> 所属专题：[一致性哈希](README.md) · 对应实现：[`ConsistentHash`](../../../src/main/java/com/backend/essentials/consistenthash/ConsistentHash.java) · 验收：[`ConsistentHashTest`](../../../src/test/java/com/backend/essentials/consistenthash/ConsistentHashTest.java)（6/6 通过）

![场景 01 流程图：key 亲和路由](../../diagrams/consistenthash/ch-01-key-affinity.svg)

## 场景

- **会话粘性**：同一个用户总被路由到同一台服务，本地缓存、会话状态不用跨节点复制。
- **缓存分片 / 分库分表**：同一个业务 key 总落同一个分片。
- **RPC 负载均衡**：请求 key 稳定地选中同一后端实例。

如果没有一致性哈希，常见做法是 `hash(key) % N`：节点数 `N` 一变，几乎所有 key 的余数都变，缓存会大面积失效。一致性哈希把节点和 key 都放到同一个环上，key 沿环顺时针找第一个虚拟节点。

## 主流程（对应流程图）

1. **输入 key**：用户 ID、请求 ID 或缓存 key，例如 `"user:42"`。
2. **求哈希**：`h = hash(key)`；哈希函数由调用方注入（测试里用固定夹具，Demo 里用 MD5 / FNV / Murmur3）。
3. **在环上找位置**：`TreeMap.ceilingEntry(h)`，返回哈希值 `>= h` 的最小虚拟节点；这是一个有序表上的「向上取整」查询，复杂度 `O(log N)`。
4. **找不到就回绕**：`ceilingEntry` 为 `null` 说明 key 落在最大虚拟节点之后，取 `ring.firstEntry()`。
5. **落到物理节点**：取该哈希位置 `List<T>` 的第一个元素；哈希碰撞时先加入的节点优先。

## 代码对照

- 环的数据结构是 `TreeMap<Long, List<T>>`：key 是虚拟节点哈希，value 是落在该哈希位置的物理节点列表（按加入顺序）。
- 虚拟节点命名严格为 `node.toString() + "#" + i`（`i` 从 0 开始），哈希函数由构造函数注入。
- `addNode` 幂等：重复添加同一节点不改变环；`removeNode` 删除该节点全部虚拟副本并按相同字符串重算哈希，存在返回 `true`、不存在返回 `false`。
- `size()` 是物理节点数；`virtualNodeCount()` 是虚拟节点副本总数（碰撞在同一哈希位置的多份也计入）。
- 空环返回 `Optional.empty()`；`node` / `key` 为 `null` 抛 `NullPointerException`；构造时 `virtualNodes < 1` 抛 `IllegalArgumentException`。
- **复杂度**：`addNode` / `removeNode` `O(V log(N·V))`；`locate` `O(log(N·V))`。N 物理节点、V 虚拟节点数。
- **线程安全**：本实现没有同步，默认单线程或由调用方加锁；读多写少的生产做法见[场景 05](05-dynamic-ring-swap.md)。

## 走一遍（取自测试夹具）

夹具：

```text
A#0 = 10    A#1 = 30
B#0 = 20    B#1 = 40
C#0 = 50    C#1 = 70
```

```text
k-05 → h=5  → ceiling=10（A#0）→ A
k-25 → h=25 → ceiling=30（A#1）→ A
k-35 → h=35 → ceiling=40（B#1）→ B
k-75 → h=75 → 没有 ≥75 → 回绕 firstKey=10（A#0）→ A
```

最后一行正是环的语义：75 之后没有节点，顺时针绕回环首的 10，所以 key 仍然交给 A。测试 `routesClockwiseOnHashRingAndHandlesWrapAround` 断言了这些结果。

## 边界与易错点

- **空环**：`locate` 返回 `Optional.empty()`，不抛异常。
- **哈希值可以为负**：`TreeMap` 按自然顺序排序，负值同样参与环；不要为了「看起来正常」取绝对值，否则会改变映射。
- **哈希碰撞**：不能简单 `put` 覆盖；本实现用列表保存顺序，先加入者优先；移除先加入者后，后加入者自然接管。
- **虚拟节点总数**：碰撞副本也计数；这与「物理节点个数」是两个不同查询。
- **重复添加**：幂等，`size()` 与 `virtualNodeCount()` 都不变。
- **基础类不支持权重**：所有物理节点的虚拟节点数相同；加权方案见[场景 03](03-weighted-routing.md)。

## 面试追问

- 为什么不用 `hash % N`？节点数变化时迁移比例分别是多少？
- 虚拟节点的作用是什么？为什么能降低数据倾斜？数量怎么选？
- `TreeMap` 的 `ceilingEntry` 与 `tailMap` 在实现上有什么差别？
- 并发读多写少时如何避免锁竞争？（不可变环快照 + `AtomicReference`，见场景 05）
- 一致性哈希适合哪些场景？范围分片、Raft 分片与它有何不同？

## 下一步

[场景 02 · 节点下线时只迁移相邻弧段](02-node-migration.md)
