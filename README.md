# 后端常考 · Java 手撕题库

> **只给骨架、契约和验收测试，不放参考答案。**
> 一套可编译、可运行、可用于面试前反复手撕的 Java 21 后端经典编码题。

![Java](https://img.shields.io/badge/Java-21-orange) ![Maven](https://img.shields.io/badge/Maven-3.9%2B-blue) ![JUnit](https://img.shields.io/badge/JUnit-5.10.5-green) ![状态](https://img.shields.io/badge/status-待手撕-red)

## 这是什么

`后端常考` 把后端面试里最常被要求手写的组件拆成独立专题：

- **9 大专题、11 个待实现类、3 个接口、53 条 JUnit 5 验收测试**
- 每个类都带有 `TODO` 和 `UnsupportedOperationException`，**当前没有实现**
- 每个专题都有明确的行为契约（Javadoc + 测试），你可以据此自己设计数据结构、并发控制与边界处理
- 不依赖 Spring、Redis、Netty、Guava 等框架，只用 JDK 21 标准库 + JUnit
- 每条测试都是“可运行规格”：不用问别人自己写得对不对，`mvn test` 会告诉你

> **当前状态**：`mvn -q -DskipTests test-compile` 已通过（所有骨架和测试可编译）；直接执行 `mvn test` 会故意失败（未实现的专题保持 `TODO`）。全部变绿即表示你的实现满足本仓库验收契约。
>
> **实现进度**：题目 01 一致性哈希已完成，`ConsistentHashTest` 6/6 通过；其余专题仍保持 TODO。同包下另有 4 个**学习 Demo / 诊断工具**（见下方「扩展实现」章节），均通过 Maven 编译并实测验证。

## 题目清单

| 编号 | 专题 | 待手写类 / 接口 | 难度 | 验收测试 | 状态 |
| --- | --- | --- | --- | --- | --- |
| 01 | 一致性哈希 | [`ConsistentHash`](src/main/java/com/backend/essentials/consistenthash/ConsistentHash.java)、[`HashFunction`](src/main/java/com/backend/essentials/consistenthash/HashFunction.java) | ★★★ | [`ConsistentHashTest`](src/test/java/com/backend/essentials/consistenthash/ConsistentHashTest.java) | [x] |
| 02-A | 限流器 · 固定窗口 | [`FixedWindowRateLimiter`](src/main/java/com/backend/essentials/ratelimit/FixedWindowRateLimiter.java)、[`RateLimiter`](src/main/java/com/backend/essentials/ratelimit/RateLimiter.java) | ★★ | [`RateLimiterTest`](src/test/java/com/backend/essentials/ratelimit/RateLimiterTest.java) | [ ] |
| 02-B | 限流器 · 滑动窗口日志 | [`SlidingWindowRateLimiter`](src/main/java/com/backend/essentials/ratelimit/SlidingWindowRateLimiter.java) | ★★★ | 同上 | [ ] |
| 02-C | 限流器 · 令牌桶 | [`TokenBucketRateLimiter`](src/main/java/com/backend/essentials/ratelimit/TokenBucketRateLimiter.java) | ★★★ | 同上 | [ ] |
| 03 | 自研有界线程池 | [`SimpleThreadPool`](src/main/java/com/backend/essentials/pool/SimpleThreadPool.java)、[`RejectedExecutionHandler`](src/main/java/com/backend/essentials/pool/RejectedExecutionHandler.java) | ★★★★★ | [`SimpleThreadPoolTest`](src/test/java/com/backend/essentials/pool/SimpleThreadPoolTest.java) | [ ] |
| 04 | LRU 缓存（O(1)） | [`LruCache`](src/main/java/com/backend/essentials/cache/LruCache.java) | ★★ | [`LruCacheTest`](src/test/java/com/backend/essentials/cache/LruCacheTest.java) | [ ] |
| 05 | LFU 缓存（O(1)） | [`LfuCache`](src/main/java/com/backend/essentials/cache/LfuCache.java) | ★★★★ | [`LfuCacheTest`](src/test/java/com/backend/essentials/cache/LfuCacheTest.java) | [ ] |
| 06 | 布隆过滤器 | [`BloomFilter`](src/main/java/com/backend/essentials/bloom/BloomFilter.java) | ★★ | [`BloomFilterTest`](src/test/java/com/backend/essentials/bloom/BloomFilterTest.java) | [ ] |
| 07 | Snowflake 分布式 ID | [`SnowflakeIdGenerator`](src/main/java/com/backend/essentials/id/SnowflakeIdGenerator.java) | ★★ | [`SnowflakeIdGeneratorTest`](src/test/java/com/backend/essentials/id/SnowflakeIdGeneratorTest.java) | [ ] |
| 08 | 有界阻塞队列（生产者-消费者） | [`BoundedBlockingQueue`](src/main/java/com/backend/essentials/queue/BoundedBlockingQueue.java) | ★★★ | [`BoundedBlockingQueueTest`](src/test/java/com/backend/essentials/queue/BoundedBlockingQueueTest.java) | [ ] |
| 09 | 平滑加权轮询负载均衡 | [`SmoothWeightedRoundRobin`](src/main/java/com/backend/essentials/loadbalance/SmoothWeightedRoundRobin.java) | ★★★ | [`SmoothWeightedRoundRobinTest`](src/test/java/com/backend/essentials/loadbalance/SmoothWeightedRoundRobinTest.java) | [ ] |

完成一项就把状态勾成 `[x]` 并提交一次，让提交历史记录你的手撕过程。

### 扩展实现（专题 01 延伸实战）

> 骨架题 `ConsistentHash` 的实现见同包下的 `ConsistentHash.java`（已通过验收测试）；以下文件是专题 01 的**延伸实战**，覆盖加权、哈希倾斜诊断与生产化改造。

| 文件 | 作用 | 实测结论 |
| --- | --- | --- |
| [`ConsistentHashDemo`](src/main/java/com/backend/essentials/consistenthash/ConsistentHashDemo.java) | 图中 RPC 选择器还原：MD5 取前 4 字节 + 虚拟节点 + `tailMap` 顺时针查找 + 节点下线迁移率 | 3 节点下线 1 个，迁移约 1/3 请求 |
| [`WeightedLoadBalancerDemo`](src/main/java/com/backend/essentials/consistenthash/WeightedLoadBalancerDemo.java) | 三方案对比：区间划分 / 加权一致性哈希 / P 控制器反馈闭环 | 100 万请求，区间划分偏差 +0.23% |
| [`HashBiasDiagnostic`](src/main/java/com/backend/essentials/consistenthash/HashBiasDiagnostic.java) | 哈希倾斜诊断：直接算环上弧长比例，定位 FNV-1a 对相似命名的系统性偏差 | FNV-1a factor=100 偏差 1.8%~2.8%；Murmur3 factor=1000 收敛到 ±0.2 个百分点内 |
| [`ProductionWeightedBalancer`](src/main/java/com/backend/essentials/consistenthash/ProductionWeightedBalancer.java) | 生产级 30/70 加权负载均衡：Murmur3 + 不可变环 + `AtomicReference` 原子换环 + 反馈闭环 | 100 万请求 A 占比 29.9944%，偏差 −0.0056% |

运行方式：

```bash
mvn -q -DskipTests test-compile
java -cp target/classes com.backend.essentials.consistenthash.ConsistentHashDemo
java -cp target/classes com.backend.essentials.consistenthash.WeightedLoadBalancerDemo
java -cp target/classes com.backend.essentials.consistenthash.HashBiasDiagnostic
java -cp target/classes com.backend.essentials.consistenthash.ProductionWeightedBalancer
```

### 场景手册（带流程图）

把题目放回真实场景里读：[**docs/scenarios/README.md**](docs/scenarios/README.md)（3 个专题、13 个场景，每个场景一张 SVG 流程图）。

| 专题 | 场景 | 手册 |
| --- | --- | --- |
| 01 一致性哈希 | key 亲和 / 节点下线迁移 / 30-70 加权三方案 / 哈希倾斜诊断 / 生产化动态换环 | [一致性哈希场景手册](docs/scenarios/consistenthash/README.md) |
| 02 限流器 | 固定窗口 / 滑动日志 / 滑动计数 / 漏桶 / 令牌桶 / 选型决策 | [限流器场景手册](docs/scenarios/ratelimit/README.md) |
| 04 LRU | 基础 O(1) LRU / 带过期时间 TTL 的 LRU | [LRU 场景手册](docs/scenarios/cache/README.md) |

> 图中已有的固定窗口、滑动窗口日志、令牌桶不重复建题；漏桶、滑动窗口计数、LRU + TTL 仅补充场景解析与流程图，不代写实现。

## 快速开始

环境：JDK 21、Maven 3.9+。

```powershell
# 1. 确认骨架与测试可编译（当前应通过）
mvn -q -DskipTests test-compile

# 2. 查看题目契约：打开对应 src/main 下的类与 Javadoc
# 3. 自己实现某个专题后，只跑该测试
mvn test -Dtest=LruCacheTest

# 4. 全量验收（初始会失败，全部实现后应 53/53 通过）
mvn test
```

> 初始测试失败是正常的：失败原因全部是 `UnsupportedOperationException("TODO: 手撕实现 ...")`。不要删除测试或跳过测试来“变绿”。

### 命令行速查

| 目标 | 命令 |
| --- | --- |
| 只编译 | `mvn -q -DskipTests test-compile` |
| 单题测试 | `mvn test -Dtest=ConsistentHashTest` |
| 按方法测试 | `mvn test -Dtest=RateLimiterTest#tokenBucketStartsFullRefillsGraduallyAndKeepsRemainderTime` |
| 限流器三个类 | `mvn test -Dtest=RateLimiterTest` |
| 全部验收 | `mvn test` |
| 清理构建产物 | `mvn clean` |

## 目录结构

```text
后端常考/
├── pom.xml                         # Java 21 + JUnit 5，仅此一个构建文件
├── README.md                       # 项目说明、题目清单、练习法
├── docs/
│   ├── INTERVIEW.md                # 每题口头追问、复杂度与检查清单
│   ├── scenarios/                  # 13 个场景手册（场景 + 数值 + 边界 + 追问）
│   └── diagrams/                   # 每个场景一张 SVG 流程图（按专题分目录）
└── src/
    ├── main/java/com/backend/essentials/
    │   ├── consistenthash/         # 01 一致性哈希
    │   ├── ratelimit/              # 02 固定窗口 / 滑动窗口 / 令牌桶
    │   ├── pool/                   # 03 自研线程池
    │   ├── cache/                  # 04 LRU、05 LFU
    │   ├── bloom/                  # 06 布隆过滤器
    │   ├── id/                     # 07 Snowflake
    │   ├── queue/                  # 08 有界阻塞队列
    │   └── loadbalance/            # 09 平滑加权轮询
    └── test/java/com/backend/essentials/
        └── ...                     # 与主代码同包的验收测试
```

## 推荐手撕顺序

从易到难，先练数据结构与契约，再练并发：

1. **LRU Cache**（`LruCache`）— 哈希 + 双向链表，热身 O(1) 更新与淘汰
2. **布隆过滤器**（`BloomFilter`）— 位数组、双重哈希、假阳性估算
3. **Snowflake**（`SnowflakeIdGenerator`）— 位运算、时钟回拨、序列耗尽等待
4. **限流器三件套**（`FixedWindowRateLimiter` → `SlidingWindowRateLimiter` → `TokenBucketRateLimiter`）— 滑动窗口、令牌桶与线程安全
5. **有界阻塞队列**（`BoundedBlockingQueue`）— 锁、条件变量、超时等待、关闭协议
6. **平滑加权轮询**（`SmoothWeightedRoundRobin`）— 调度公平性与并发安全
7. **一致性哈希**（`ConsistentHash`）— 虚拟节点、哈希环、碰撞与节点摘除
8. **LFU Cache**（`LfuCache`）— 按频次分桶 + 同频 LRU 淘汰
9. **自研线程池**（`SimpleThreadPool`）— 核心/最大线程、任务队列、拒绝策略、优雅关闭与空闲回收

> 难度不代表重要性：限流器、一致性哈希、线程池是后端面试最常考的三类，只是代码量/边界更多，建议留出整块时间。

## 手撕规则（建议遵守）

1. **先读契约再写代码**：每个骨架类的 Javadoc 描述参数校验、边界行为、异常类型与并发语义；测试是验收标准，不是实现提示。
2. **不查答案**：用第一轮 25–45 分钟独立写完能编译的版本；卡住先写最小可运行逻辑，再补边界。
3. **不改验收测试**：如果认为测试与契约不一致，先记下争议点，查看 JDK 约定或题解；不要为了变绿而删断言或改语义。真正需要扩展时新增自己的测试。
4. **禁止偷换内核**：
   - `SimpleThreadPool` 不得直接委托 `ThreadPoolExecutor`、`ForkJoinPool`、`Executors`；
   - `BoundedBlockingQueue` 不得直接委托 `ArrayBlockingQueue`、`LinkedBlockingQueue` 等现成阻塞队列；
   - `LruCache` 不得用 `LinkedHashMap` 一行搞定；请手写哈希 + 双向链表；
   - 限流器与缓存不得引入 Guava、Caffeine 等第三方库。
5. **先正确再优化**：先让全部测试通过，再检查复杂度与可读性；并发题写完后用 `mvn test` 重复跑几轮，观察是否有偶发失败。
6. **每题至少讲三分钟**：完成后照着 [docs/INTERVIEW.md](docs/INTERVIEW.md) 的口头追问，自测数据结构、复杂度、边界与工程取舍。

## 每题的核心考点（自测清单）

### 01 一致性哈希

- 虚拟节点数如何影响数据倾斜？物理节点上下线时 key 迁移范围为什么变小？
- 哈希碰撞时怎样避免覆盖？如何按 `TreeMap.ceilingKey` / `firstKey` 完成顺时针回绕？
- `add/remove` 幂等与重复添加节点；空环、单节点、哈希为负值时的行为。
- 追问：节点权重不同如何实现？并发读多写少时怎样降低锁竞争？
- 场景与流程图：[一致性哈希场景手册](docs/scenarios/consistenthash/README.md)（5 个场景，含本轮 4 个 Demo 实测分析）

### 02 三种限流器

- **固定窗口**：窗口边界在哪里？临界突刺（两个窗口交界）会怎样？
- **滑动窗口日志**：时间戳等于 `now - window` 是否计入窗口？多许可一次申请失败会不会扣额度？
- **令牌桶**：初始桶是否满？小数时间间隔的余量如何保留？令牌不足时失败是否消耗令牌？
- 全部线程安全；构造参数与 `permits <= 0` 校验；注入时钟便于确定性测试。
- 追问：漏桶和令牌桶区别？固定窗口计数与滑动窗口计数如何处理临界问题？分布式场景怎样用 Redis Lua 实现？
- 场景与流程图：[限流器场景手册](docs/scenarios/ratelimit/README.md)（图中 5 种算法 + 选型决策）

### 03 自研线程池

- 提交任务的三级路由：core → 有界队列 → max；为什么 queue 满后才能扩到 max？
- 工作线程如何循环取任务？核心线程、非核心线程空闲等待与 `keepAliveMillis` 如何退出？
- 任务抛 `RuntimeException` / `Error` 为什么不能杀死 worker？计数怎么统计？
- `shutdown` 与 `shutdownNow` 语义：为何队列中的已接受任务要执行完？`shutdownNow` 返回什么？如何中断？
- `awaitTermination`、`isShutdown`、`isTerminated` 的线程安全与状态可见性。
- 追问：无界队列有什么风险？拒绝策略有哪些？如何监控活跃线程数、队列长度、完成任务数？

### 04 LRU Cache

- 为什么 `get` 也算访问要移到链表头？`put` 已存在 key 不能误增容量。
- 删除节点时双向指针、map 清理、容量判断的边界；cap=1 情况。
- 追问：线程安全 LRU 怎么做？为什么继承 `LinkedHashMap` 不是面试想要的手写答案？
- 场景与流程图：[LRU 场景手册](docs/scenarios/cache/README.md)（基础 LRU + 带过期时间的 LRU）

### 05 LFU Cache

- 频次 + 最近使用度的二维淘汰；`minFreq` 如何在 O(1) 内定位最小频次？
- 同频组内用 LRU 链表维护顺序；更新已有 key 与新增 key 的区别。
- 追问：如果 access 次数巨大如何避免频次溢出？频次衰减（aging）如何设计？

### 06 布隆过滤器

- m、k 公式；为什么会有假阳性而没有假阴性？为什么不能删除元素？
- 双重哈希生成 k 个位置，h2 为 0 时退化，如何修正？
- 线程安全（位数组并发写）如何保证？`long[]` 的位定位与掩码。
- 追问：Counting Bloom Filter / Cuckoo Filter 如何支持删除？布隆过滤器在缓存穿透中怎么用？

### 07 Snowflake

- 位布局：1 bit sign + 41 bit 时间戳 + 5 bit 数据中心 + 5 bit worker + 12 bit 序列。
- 同毫秒 4096 序列耗尽后为何必须等待下一毫秒？等待时如何避免忙等/CPU 打满？
- 时钟回拨拒绝、时钟早于 epoch 拒绝；线程安全如何实现？
- 追问：如何扩展序列位数？如果机器规模变大如何分配 workerId？时钟回拨除了抛异常还能怎么处理？

### 08 有界阻塞队列

- 用 `ReentrantLock` + 两个 `Condition`（notEmpty / notFull），为什么不能只用一个条件？
- `put/take` 循环检查条件防虚假唤醒；带超时版本如何处理剩余等待时间与 `awaitNanos` 返回值？
- 中断语义：抛出 `InterruptedException` 时锁必须在 finally 释放；关闭后队列中已有元素仍要可取。
- `shutdown` 后 `put`/`offer` 的语义；`remainingCapacity` 线程安全。
- 追问：生产者-消费者出现死锁的常见原因？如何支持多消费者与公平锁？

### 09 平滑加权轮询

- 普通加权轮询与平滑加权轮询的差异；为什么权重 5:1:1 时顺序不是连续的 5 个 A？
- 每次 `current += weight`，选最大并减 total；相等时如何保证稳定顺序？
- 删除节点如何调整 total、避免残留 current 权重影响后续调度？
- 追问：并发安全如何做？节点权重动态变化时怎么改？与一致性哈希负载均衡分别适用什么场景？

## 状态说明与后续

- 当前仓库是**练习起步状态**：只有题目、接口、骨架与测试，**不含任何参考解法**。
- 如果把全部 53 条测试写完并全部通过，可把 README 顶部状态改成 `全部手撕完成`，并保留你的实现提交。
- 如果需要继续练并发进阶题（读写锁、ReentrantLock、线程交替打印、Future/CompletableFuture、简易 RPC 等），可以新建 issue 或在 README 清单里追加专题后再写契约和测试。

## 练习文档

- [docs/INTERVIEW.md](docs/INTERVIEW.md)：每题口头追问、复杂度、面试表述模板与自评表
- [docs/scenarios/README.md](docs/scenarios/README.md)：场景手册总览（一致性哈希 / 限流器 / LRU，含 SVG 流程图）
- 题目源码位于 `src/main/java/com/backend/essentials/`，验收测试位于 `src/test/java/com/backend/essentials/`
