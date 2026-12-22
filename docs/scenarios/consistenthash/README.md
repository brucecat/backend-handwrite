# 一致性哈希 · 场景手册

> 5 个场景都围绕你已经实现的代码：基础环、Demo、加权三方案、倾斜诊断、生产化换环。先看每个场景的流程图，再回到这里读总览。

## 场景索引

| 编号 | 场景页 | 一句话 | 对应实现 / 验证 |
| --- | --- | --- | --- |
| 01 | [key 亲和路由](01-key-affinity.md) | 虚拟节点撒环，key 顺时针找第一个 ≥ 自己的虚拟节点 | [`ConsistentHash`](../../../src/main/java/com/backend/essentials/consistenthash/ConsistentHash.java) · [`ConsistentHashTest`](../../../src/test/java/com/backend/essentials/consistenthash/ConsistentHashTest.java)（6/6 通过） |
| 02 | [节点下线与迁移](02-node-migration.md) | 3 节点下线 1 个，只迁移 C 的弧段（约 1/3） | [`ConsistentHashDemo`](../../../src/main/java/com/backend/essentials/consistenthash/ConsistentHashDemo.java) |
| 03 | [30 / 70 加权三方案](03-weighted-routing.md) | 区间划分 / 加权哈希环 / 反馈闭环的取舍 | [`WeightedLoadBalancerDemo`](../../../src/main/java/com/backend/essentials/consistenthash/WeightedLoadBalancerDemo.java) |
| 04 | [哈希倾斜诊断](04-hash-skew-diagnosis.md) | 量环上弧长，不靠采样猜偏差来源 | [`HashBiasDiagnostic`](../../../src/main/java/com/backend/essentials/consistenthash/HashBiasDiagnostic.java) |
| 05 | [生产化动态换环](05-dynamic-ring-swap.md) | 不可变环 + `AtomicReference`，读无锁、调权 CAS | [`ProductionWeightedBalancer`](../../../src/main/java/com/backend/essentials/consistenthash/ProductionWeightedBalancer.java) |

## 代码实现总览

| 文件 | 解决的问题 | 关键设计 |
| --- | --- | --- |
| [`ConsistentHash`](../../../src/main/java/com/backend/essentials/consistenthash/ConsistentHash.java) | 手撕题 01：带虚拟节点的一致性哈希环 | `TreeMap<Long, List<T>>`；哈希输入 `node#i`；碰撞列表保序；`ceilingEntry` + `firstEntry` 回绕 |
| [`ConsistentHashDemo`](../../../src/main/java/com/backend/essentials/consistenthash/ConsistentHashDemo.java) | RPC 选择器还原 + 节点下线迁移测量 | MD5 取前 4 字节、100 虚拟节点/节点、10000 请求 |
| [`WeightedLoadBalancerDemo`](../../../src/main/java/com/backend/essentials/consistenthash/WeightedLoadBalancerDemo.java) | 30/70 加权路由三种方案对比 | 区间划分、权重×factor 虚拟节点、P 控制器反馈 |
| [`HashBiasDiagnostic`](../../../src/main/java/com/backend/essentials/consistenthash/HashBiasDiagnostic.java) | 诊断实际比例为什么偏 | 直接累加环上弧长（无符号 32 位坐标），不采样请求 |
| [`ProductionWeightedBalancer`](../../../src/main/java/com/backend/essentials/consistenthash/ProductionWeightedBalancer.java) | 生产级动态调权 | Murmur3 + `AtomicReference` 不可变环快照 + 反馈闭环 |

## 代码走读：实现里值得注意的点

- **基础环**：`TreeMap<Long, List<T>>` 同时解决排序、顺时针查找、回绕、哈希碰撞与移除接管。`virtualNodeCount()` 统计的是**虚拟节点副本数**（碰撞在同一哈希下的多份也算），所以全碰撞测试里 3 个节点 ×2 仍返回 6。
- **碰撞规则**：同一哈希位置追加到列表尾部，先加入的节点优先；移除后列表头部自然变成下一个节点。
- **复杂度**：`addNode` / `removeNode` 为 `O(V log(N·V))`，`locate` 为 `O(log(N·V))`，N 物理节点、V 虚拟节点数。`removeNode` 按相同 `node#i` 字符串重算哈希，因此移除精确。
- **不是线程安全**：`TreeMap`、`HashMap`、`ArrayList` 均未同步；并发场景的读多写少改造见[场景 05](05-dynamic-ring-swap.md) 的不可变快照思路。
- **基础类不支持权重**：所有物理节点虚拟节点数相同；权重需要「虚拟节点数 = 权重 × factor」或反馈闭环，见[场景 03](03-weighted-routing.md)。
- **`ConsistentHashDemo` 是简化版**：环上 `put` 会覆盖同哈希的旧节点（没有碰撞列表）；它适合演示路由与迁移，碰撞健壮性以 `ConsistentHash` 为准。
- **Demo 的 MD5 字节序**：注释写「大端序」，代码 `result = bytes[3]<<24 | bytes[2]<<16 | bytes[1]<<8 | bytes[0]` 实际等价于按小端序读取前 4 字节。只影响哈希值本身，不影响一致性路由与迁移结论。
- **两个环的坐标口径**：`HashBiasDiagnostic` 用 `hash & 0xFFFFFFFFL` 的无符号 `long` 坐标；`ProductionWeightedBalancer` 的 `TreeMap<Integer>` 用有符号排序。两者只是环的起点（旋转）不同，弧长比例与路由关系不变；但**不要在同一个公式里混用两种坐标**。
- **加权 Demo 的反馈**：`FeedbackController` 是只有比例项的 P 控制器，限幅 `[0.01, 0.99]`；生产版把限幅收到 `[0.05, 0.95]` 并把权重四舍五入为整数百分比。

## 本轮实测数字

| 实验 | 结果 |
| --- | --- |
| `ConsistentHashTest` | 6/6 通过 |
| `ConsistentHashDemo`（3 节点 ×100 虚拟节点，10000 请求） | 下线前 A 3117 / B 3525 / C 3358；C 下线后 A 4617 / B 5383；迁移 3358（33.58% ≈ 1/3） |
| `WeightedLoadBalancerDemo` 方案一（区间划分，100 万请求） | A = 30.2325%，偏差 +0.2325% |
| `WeightedLoadBalancerDemo` 方案二（加权环，100 万请求） | factor=10 → 29.3144%；factor=100 → 28.6494%；factor=1000 → 29.1269% |
| `WeightedLoadBalancerDemo` 方案三（模拟 A 侧 +8% 偏差） | 第 10 轮设定 27.843% → 实测 30.071%；下一轮设定 27.822% |
| `HashBiasDiagnostic`（弧长覆盖率，目标 30%） | factor=100：FNV-1a A#i 31.7746%、node-a#i 32.7576%；Murmur3 A#i 29.3227%、node-a#i 30.1906%。factor=1000：FNV-1a 29.7886% / 29.5438%；Murmur3 29.8306% / 30.0709% |
| `ProductionWeightedBalancer`（100 万请求） | A = 29.9944%，偏差 −0.0056%；虚拟节点 99999（100000 个位置中 1 次碰撞被 `putIfAbsent` 跳过） |
| `ProductionWeightedBalancer` 反馈闭环（模拟 +8%） | 第 8 轮设定 27.92% → 实测 30.15%，新设定 28%（整数百分比） |

> 以上均为本机 Java 21 实跑输出。`WeightedLoadBalancerDemo` 的采样比例与 `HashBiasDiagnostic` 的弧长比例口径不同：前者受请求 key 分布与碰撞重哈希影响，后者只看环本身。

## 运行方式

```powershell
cd 后端常考
mvn -q -DskipTests test-compile
mvn test -Dtest=ConsistentHashTest

java -cp target/classes com.backend.essentials.consistenthash.ConsistentHashDemo
java -cp target/classes com.backend.essentials.consistenthash.WeightedLoadBalancerDemo
java -cp target/classes com.backend.essentials.consistenthash.HashBiasDiagnostic
java -cp target/classes com.backend.essentials.consistenthash.ProductionWeightedBalancer
```

## 延伸追问

- 虚拟节点越多越好吗？虚拟节点数、哈希质量、内存与查找成本如何权衡？
- 为什么节点下线只会影响它负责的弧段，而不是所有 key？
- 权重是静态比例、节点集合变化、运行时偏差，这三种诉求分别该选哪套方案？
- 哈希倾斜诊断为什么可以完全不采样请求？它忽略了什么（例如请求 key 分布本身不均匀）？
- 不可变快照 + 原子替换带来了哪些并发好处，又付出了什么代价？
