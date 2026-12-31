# 后端常考 · Java 手撕题库

> **只给骨架、契约和验收测试，不放参考答案。**
> 一套可编译、可运行、可用于面试前反复手撕的 Java 21 后端经典编码题。

![Java](https://img.shields.io/badge/Java-21-orange) ![Maven](https://img.shields.io/badge/Maven-3.9%2B-blue) ![JUnit](https://img.shields.io/badge/JUnit-5.10.5-green) ![状态](https://img.shields.io/badge/status-练习中-orange)

## 这是什么

`后端常考` 把后端面试里最常被要求手写的组件拆成独立专题：

- **9 大专题、15 个实现类、3 个接口、68 条 JUnit 5 验收测试**（已完成 7 个类：一致性哈希 + 限流器 5 个 + 分布式限流 2 个；8 个类仍为 `TODO` 待手撕）
- 未实现的类保留 `TODO` 和 `UnsupportedOperationException`，**不提供参考实现**
- 每个专题都有明确的行为契约（Javadoc + 测试），你可以据此自己设计数据结构、并发控制与边界处理
- 基础算法只用 JDK 21 标准库 + JUnit；分布式限流扩展额外引入 Redisson 与 kafka-clients
- 每条测试都是“可运行规格”：不用问别人自己写得对不对，`mvn test` 会告诉你

> **当前状态**：`mvn -q -DskipTests test-compile` 通过；`mvn test` 当前 68 项中 **28 通过、7 失败、33 错误**，40 项失败/错误全部来自 7 个仍为 `TODO` 的类；**一致性哈希 6/6、本地限流器 11/11、Redis 令牌桶 5/5、Redis 滑动窗口 6/6 已通过**。
>
> **实现进度**：题目 01 一致性哈希已完成，`ConsistentHashTest` 6/6 通过；限流器 5 个本地实现类已完成，`RateLimiterTest` **11/11 通过**（见下方「限流器做题判定与修复记录」）；分布式限流 02-F `RedisTokenBucketRateLimiter` 已完成（Lua 原子脚本 + Redis TIME），`RedisTokenBucketRateLimiterTest` **5/5 通过**；02-G `RedisSlidingWindowRateLimiter` 已完成（ZSET 滑动窗口日志 + Lua 原子脚本 + Redis TIME），`RedisSlidingWindowRateLimiterTest` **6/6 通过**；原有 7 个类仍为 `TODO`。同包下另有 4 个**学习 Demo / 诊断工具**（见下方「扩展实现」章节），均通过 Maven 编译并实测验证。

## 题目清单

| 编号 | 专题 | 待手写类 / 接口 | 难度 | 验收测试 | 状态 |
| --- | --- | --- | --- | --- | --- |
| 01 | 一致性哈希 | [`ConsistentHash`](src/main/java/com/backend/essentials/consistenthash/ConsistentHash.java)、[`HashFunction`](src/main/java/com/backend/essentials/consistenthash/HashFunction.java) | ★★★ | [`ConsistentHashTest`](src/test/java/com/backend/essentials/consistenthash/ConsistentHashTest.java) | [x] |
| 02-A | 限流器 · 固定窗口 | [`FixedWindowRateLimiter`](src/main/java/com/backend/essentials/ratelimit/FixedWindowRateLimiter.java)、[`RateLimiter`](src/main/java/com/backend/essentials/ratelimit/RateLimiter.java) | ★★ | [`RateLimiterTest`](src/test/java/com/backend/essentials/ratelimit/RateLimiterTest.java) | [x] |
| 02-B | 限流器 · 滑动窗口日志 | [`SlidingWindowRateLimiter`](src/main/java/com/backend/essentials/ratelimit/SlidingWindowRateLimiter.java) | ★★★ | 同上 | [x] |
| 02-C | 限流器 · 令牌桶 | [`TokenBucketRateLimiter`](src/main/java/com/backend/essentials/ratelimit/TokenBucketRateLimiter.java) | ★★★ | 同上 | [x] |
| 02-D | 限流器 · 漏桶（水位版） | [`LeakyBucketRateLimiter`](src/main/java/com/backend/essentials/ratelimit/LeakyBucketRateLimiter.java) | ★★ | 同上 | [x] |
| 02-E | 限流器 · 滑动窗口计数 | [`SlidingWindowCounterRateLimiter`](src/main/java/com/backend/essentials/ratelimit/SlidingWindowCounterRateLimiter.java) | ★★★ | 同上 | [x] |
| 02-F | 分布式限流 · Redis 令牌桶 | [`RedisTokenBucketRateLimiter`](src/main/java/com/backend/essentials/ratelimit/distributed/RedisTokenBucketRateLimiter.java) | ★★★ | [`RedisTokenBucketRateLimiterTest`](src/test/java/com/backend/essentials/ratelimit/distributed/RedisTokenBucketRateLimiterTest.java) | [x] |
| 02-G | 分布式限流 · Redis 滑动窗口 | [`RedisSlidingWindowRateLimiter`](src/main/java/com/backend/essentials/ratelimit/distributed/RedisSlidingWindowRateLimiter.java) | ★★★★ | [`RedisSlidingWindowRateLimiterTest`](src/test/java/com/backend/essentials/ratelimit/distributed/RedisSlidingWindowRateLimiterTest.java) | [x] |
| 03 | 自研有界线程池 | [`SimpleThreadPool`](src/main/java/com/backend/essentials/pool/SimpleThreadPool.java)、[`RejectedExecutionHandler`](src/main/java/com/backend/essentials/pool/RejectedExecutionHandler.java) | ★★★★★ | [`SimpleThreadPoolTest`](src/test/java/com/backend/essentials/pool/SimpleThreadPoolTest.java) | [ ] |
| 04 | LRU 缓存（O(1)） | [`LruCache`](src/main/java/com/backend/essentials/cache/LruCache.java) | ★★ | [`LruCacheTest`](src/test/java/com/backend/essentials/cache/LruCacheTest.java) | [ ] |
| 05 | LFU 缓存（O(1)） | [`LfuCache`](src/main/java/com/backend/essentials/cache/LfuCache.java) | ★★★★ | [`LfuCacheTest`](src/test/java/com/backend/essentials/cache/LfuCacheTest.java) | [ ] |
| 06 | 布隆过滤器 | [`BloomFilter`](src/main/java/com/backend/essentials/bloom/BloomFilter.java) | ★★ | [`BloomFilterTest`](src/test/java/com/backend/essentials/bloom/BloomFilterTest.java) | [ ] |
| 07 | Snowflake 分布式 ID | [`SnowflakeIdGenerator`](src/main/java/com/backend/essentials/id/SnowflakeIdGenerator.java) | ★★ | [`SnowflakeIdGeneratorTest`](src/test/java/com/backend/essentials/id/SnowflakeIdGeneratorTest.java) | [ ] |
| 08 | 有界阻塞队列（生产者-消费者） | [`BoundedBlockingQueue`](src/main/java/com/backend/essentials/queue/BoundedBlockingQueue.java) | ★★★ | [`BoundedBlockingQueueTest`](src/test/java/com/backend/essentials/queue/BoundedBlockingQueueTest.java) | [ ] |
| 09 | 平滑加权轮询负载均衡 | [`SmoothWeightedRoundRobin`](src/main/java/com/backend/essentials/loadbalance/SmoothWeightedRoundRobin.java) | ★★★ | [`SmoothWeightedRoundRobinTest`](src/test/java/com/backend/essentials/loadbalance/SmoothWeightedRoundRobinTest.java) | [ ] |

完成一项就把状态勾成 `[x]` 并提交一次，让提交历史记录你的手撕过程。

### 限流器做题判定与修复记录（2026-12-25）

> 最终结果：`mvn -q test -Dtest=RateLimiterTest` **11 项全部通过**（连续运行 10 次均通过）。限流器 5 个类均已手写完成并通过验收。

| 题型 | 实现 | 测试结果 | 判定 | 本轮修复 / 备注 |
| --- | --- | --- | --- | --- |
| 02-A 固定窗口 | `WindowState` + `AtomicReference` CAS | 3/3 相关断言通过 | ✅ **通过** | `tryAcquire(permits <= 0)` 由返回 `false` 改为抛 `IllegalArgumentException`（原 `allLimitersValidateArguments:217` 失败） |
| 02-B 滑动窗口日志 | `ConcurrentLinkedQueue` 存时间戳 | 2/2 通过 | ✅ **通过** | `tryAcquire` 加 `synchronized`，把清理、计数判断、写入 `permits` 个时间戳变为整体原子（原并发 101/103 ≠ 100） |
| 02-C 令牌桶 | 多 `AtomicLong` + CAS 自旋 | 2/2 通过 | ✅ **通过** | 拆分参数校验：`permits <= 0` 抛 `IllegalArgumentException`，`permits > capacity` 才返回 `false`；可继续考虑把多原子变量收敛为不可变快照一次性 CAS |
| 02-D 漏桶（水位版） | 不可变 `State` + `AtomicReference` CAS | 2/2 通过；参数校验通过 | ✅ **通过** | 无改动 |
| 02-E 滑动窗口计数 | `AtomicLong` 状态 + 窗口 CAS | 2/2 通过；参数校验通过 | ✅ **通过** | 修复 02-A 后并发用例暴露 101≠100，`tryAcquire` 加 `synchronized` 后通过；可继续考虑改为不可变快照一次性 CAS |

**修复小结**：`FixedWindowRateLimiter` 和 `TokenBucketRateLimiter` 的参数校验对齐了 `RateLimiter` 接口契约；`SlidingWindowRateLimiter` 与 `SlidingWindowCounterRateLimiter` 用方法级 `synchronized` 保证多步状态转换的原子性。修复后 `allLimitersValidateArguments` 继续执行到 02-D / 02-E 的断言也全部通过。

### 分布式限流扩展（Redis + Kafka · 02-F / 02-G）

- **新包**：`com.backend.essentials.ratelimit.distributed` 放分布式限流题、事件与 Kafka 旁路；`com.backend.essentials.kafka` 放 Kafka 工具；Redis 复用现有 [`RedisSupport`](src/main/java/com/backend/essentials/redis/RedisSupport.java)。
- **同机部署**：Redis `111.228.10.93:6379/15`、Kafka `111.228.10.93:9092`；均可通过环境变量覆盖，代码中不保存凭据。
- **两道分布式题型**：
  - **02-F** [`RedisTokenBucketRateLimiter`](src/main/java/com/backend/essentials/ratelimit/distributed/RedisTokenBucketRateLimiter.java)：**已完成**（`RedisTokenBucketRateLimiterTest` 5/5 通过）；多实例共享的 Redis 令牌桶；容量、补充间隔、余数时间保留、多许可全有或全无；Redis 端 Lua + `RScript` 原子操作 + Redis TIME。
  - **02-G** [`RedisSlidingWindowRateLimiter`](src/main/java/com/backend/essentials/ratelimit/distributed/RedisSlidingWindowRateLimiter.java)：**已完成**（`RedisSlidingWindowRateLimiterTest` 6/6 通过）；Redis 滑动窗口日志精确版（ZSET / Lua）；范围 `(now - window, now]`；多许可全有或全无；Redis 端 Lua + `RScript` 原子操作 + Redis TIME，member 用 `UUID:序号` 保证唯一。
- **Kafka 工具与旁路**：
  - [`KafkaSupport`](src/main/java/com/backend/essentials/kafka/KafkaSupport.java)：Producer / Admin 单例、Consumer 工厂、`send` / `sendAsync` / `poll` / `ensureTopic` / `deleteTopic` / `listTopics` / `ping` / `shutdown`；环境变量 `KAFKA_BOOTSTRAP_SERVERS`、`KAFKA_CLIENT_ID`、`KAFKA_GROUP_ID` 等。
  - [`KafkaSupportDemo`](src/main/java/com/backend/essentials/kafka/KafkaSupportDemo.java)：建 topic → 发送 → 消费 → 清理的冒烟 Demo。
  - [`RateLimitEvent`](src/main/java/com/backend/essentials/ratelimit/distributed/RateLimitEvent.java) + [`KafkaRateLimitEventPublisher`](src/main/java/com/backend/essentials/ratelimit/distributed/KafkaRateLimitEventPublisher.java)：限流决策事件的 Kafka 异步发布器（审计/监控旁路）；Kafka 不在限流关键路径，失败或积压不得改变放行判定。

**02-F 分布式令牌桶 · 流程图与示意图**

<p align="center">
  <a href="docs/diagrams/ratelimit/rl-07-redis-token-bucket.svg"><img src="docs/diagrams/ratelimit/rl-07-redis-token-bucket.svg" alt="02-F 分布式令牌桶流程图与 Redis 桶示意图" width="860"></a>
</p>

**02-F 代码执行流程图（Java 前置校验 + Redis Lua 原子区）**

<p align="center">
  <a href="docs/diagrams/ratelimit/rl-07-redis-token-bucket-flow.svg"><img src="docs/diagrams/ratelimit/rl-07-redis-token-bucket-flow.svg" alt="02-F Redis 令牌桶完整执行流程图" width="860"></a>
</p>

**02-G 分布式滑动窗口 · 流程图与示意图**

<p align="center">
  <a href="docs/diagrams/ratelimit/rl-08-redis-sliding-window.svg"><img src="docs/diagrams/ratelimit/rl-08-redis-sliding-window.svg" alt="02-G 分布式滑动窗口流程图与 ZSET 示意图" width="860"></a>
</p>

**02-G ZSET 账本原理与代码执行流程图**（左开右闭窗口 + Java 校验 → Redis Lua 原子区）：

<p align="center">
  <a href="docs/diagrams/ratelimit/rl-08-redis-sliding-window-principle.svg"><img src="docs/diagrams/ratelimit/rl-08-redis-sliding-window-principle.svg" alt="02-G 滑动窗口 ZSET 账本原理图" width="860"></a>
</p>

<p align="center">
  <a href="docs/diagrams/ratelimit/rl-08-redis-sliding-window-flow.svg"><img src="docs/diagrams/ratelimit/rl-08-redis-sliding-window-flow.svg" alt="02-G Redis 滑动窗口完整执行流程图" width="860"></a>
</p>

- **运行与验收**：
  ```bash
  mvn -q -DskipTests test-compile
  java -cp target/classes com.backend.essentials.kafka.KafkaSupportDemo
  mvn test -Dtest="RedisTokenBucketRateLimiterTest,RedisSlidingWindowRateLimiterTest"
  ```
  两个分布式测试类共 **11 条**（02-F 5 条 + 02-G 6 条），连接 `RedisSupport` 配置的 Redis（不可达时按 JUnit Assumption 跳过）；当前 **11/11 全部通过**。详见 [场景 07 · Redis 分布式限流](docs/scenarios/ratelimit/07-redis-distributed.md) 与 [`distributed` 包说明](src/main/java/com/backend/essentials/ratelimit/distributed/package-info.java)。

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

把题目放回真实场景里读：[**docs/scenarios/README.md**](docs/scenarios/README.md)（3 个专题、14 个场景，每个场景一张 SVG 流程图）。

| 专题 | 场景 | 手册 |
| --- | --- | --- |
| 01 一致性哈希 | key 亲和 / 节点下线迁移 / 30-70 加权三方案 / 哈希倾斜诊断 / 生产化动态换环 | [一致性哈希场景手册](docs/scenarios/consistenthash/README.md) |
| 02 限流器 | 固定窗口 / 滑动日志 / 滑动计数 / 漏桶 / 令牌桶 / 选型决策 / Redis 分布式限流 | [限流器场景手册](docs/scenarios/ratelimit/README.md) |
| 04 LRU | 基础 O(1) LRU / 带过期时间 TTL 的 LRU | [LRU 场景手册](docs/scenarios/cache/README.md) |

> 图中已有的固定窗口、滑动窗口日志、令牌桶不重复建题；漏桶、滑动窗口计数已补为 TODO 题型（骨架 + 契约 + 验收测试，实现仍由你手撕）；LRU + TTL 与 Redis 分布式限流仅补充场景解析与基础设施工具类，不提供限流核心实现。

## 算法流程图

> 覆盖 **9 大专题 / 原有 13 个核心题型**；不管该题是 `TODO` 还是已实现，核心算法都画了流程图。每张图都对应源码里的 Javadoc 契约，点击图片可单独打开 SVG；分布式限流 02-F / 02-G 的流程图与示意图见上方「分布式限流扩展」；更细的场景分析见 [场景手册总览](docs/scenarios/README.md)。

### 01 一致性哈希

<p align="center">
  <a href="docs/diagrams/consistenthash/ch-01-key-affinity.svg"><img src="docs/diagrams/consistenthash/ch-01-key-affinity.svg" alt="一致性哈希：虚拟节点、顺时针选点与回绕" width="860"></a>
</p>

选点：`hash(key)` → 环上第一个 `>=` 的虚拟节点 → 找不到回绕 `firstKey()`；碰撞先加入者优先。源码：[`ConsistentHash`](src/main/java/com/backend/essentials/consistenthash/ConsistentHash.java)。

**进阶：30 / 70 加权一致性哈希（扩展 Demo）**

<p align="center">
  <a href="docs/diagrams/consistenthash/ch-03-weighted-routing.svg"><img src="docs/diagrams/consistenthash/ch-03-weighted-routing.svg" alt="加权一致性哈希：区间划分、虚拟节点权重与反馈闭环" width="860"></a>
</p>

节点上下线迁移、哈希倾斜诊断、生产化换环等场景图见 [一致性哈希场景手册](docs/scenarios/consistenthash/README.md)。

### 02 限流器

#### 固定窗口计数（02-A）

<p align="center">
  <a href="docs/diagrams/ratelimit/rl-01-fixed-window.svg"><img src="docs/diagrams/ratelimit/rl-01-fixed-window.svg" alt="固定窗口计数流程图" width="860"></a>
</p>

时间轴整除切窗，每窗独立计数；`used + permits <= limit` 才放行，失败不扣额度。源码：[`FixedWindowRateLimiter`](src/main/java/com/backend/essentials/ratelimit/FixedWindowRateLimiter.java)。

#### 滑动窗口日志（02-B）

<p align="center">
  <a href="docs/diagrams/ratelimit/rl-02-sliding-log.svg"><img src="docs/diagrams/ratelimit/rl-02-sliding-log.svg" alt="滑动窗口日志流程图" width="860"></a>
</p>

每个许可留一个时间戳：先淘汰 `<= now - window`，再比较 `size + permits <= limit`，最后才记录。源码：[`SlidingWindowRateLimiter`](src/main/java/com/backend/essentials/ratelimit/SlidingWindowRateLimiter.java)。

#### 滑动窗口计数（02-E）

<p align="center">
  <a href="docs/diagrams/ratelimit/rl-03-sliding-counter.svg"><img src="docs/diagrams/ratelimit/rl-03-sliding-counter.svg" alt="滑动窗口计数流程图" width="860"></a>
</p>

两格计数器：`estimated = curCount + prevCount × (1 - elapsedFraction)`；跨多个空窗口时 `prevCount` 清零。源码：[`SlidingWindowCounterRateLimiter`](src/main/java/com/backend/essentials/ratelimit/SlidingWindowCounterRateLimiter.java)。

#### 漏桶（水位版，02-D）

<p align="center">
  <a href="docs/diagrams/ratelimit/leaky-bucket-meter.svg"><img src="docs/diagrams/ratelimit/leaky-bucket-meter.svg" alt="漏桶水位版流程图" width="860"></a>
</p>

水位 `level` 初始 0；每满一个 `leakIntervalMillis` 漏 1 个并保留余数时间；`level + permits <= capacity` 才接住。源码：[`LeakyBucketRateLimiter`](src/main/java/com/backend/essentials/ratelimit/LeakyBucketRateLimiter.java)。图中 FIFO 队列版（流量整形）见 [场景 04 漏桶](docs/scenarios/ratelimit/04-leaky-bucket.md)。

#### 令牌桶（02-C）

<p align="center">
  <a href="docs/diagrams/ratelimit/rl-05-token-bucket.svg"><img src="docs/diagrams/ratelimit/rl-05-token-bucket.svg" alt="令牌桶流程图" width="860"></a>
</p>

只保存 `tokens` 与 `last`；请求到达时按经过时间补令牌，`tokens < permits` 拒绝，否则扣减并放行。源码：[`TokenBucketRateLimiter`](src/main/java/com/backend/essentials/ratelimit/TokenBucketRateLimiter.java)。

五种限流算法的选型决策见 [场景 06 · 限流算法怎么选](docs/scenarios/ratelimit/06-algorithm-selection.md)。

#### Redis 分布式限流（场景扩展）

<p align="center">
  <a href="docs/diagrams/ratelimit/redis-distributed-ratelimit.svg"><img src="docs/diagrams/ratelimit/redis-distributed-ratelimit.svg" alt="Redis 分布式限流流程图" width="860"></a>
</p>

多实例部署时，本地内存计数器各算各的；把状态放到 Redis，用 Lua / Redisson 一次原子完成「读状态 → 判定 → 写回」。已引入 `org.redisson:redisson:3.52.0` 并封装 [`RedisSupport`](src/main/java/com/backend/essentials/redis/RedisSupport.java)（默认连接 `111.228.10.93:6379/15`，密码通过 `REDIS_PASSWORD` 环境变量注入）。详见 [场景 07 · Redis 分布式限流](docs/scenarios/ratelimit/07-redis-distributed.md)；限流核心算法仍由你手撕。

### 03 自研有界线程池

<p align="center">
  <a href="docs/diagrams/pool/thread-pool.svg"><img src="docs/diagrams/pool/thread-pool.svg" alt="自研线程池三级路由流程图" width="860"></a>
</p>

`execute` 的三级路由：core → 有界队列 → max → 拒绝；worker 循环执行并保活，任务异常不能杀死 worker；`shutdown` 先排空队列再终止。源码：[`SimpleThreadPool`](src/main/java/com/backend/essentials/pool/SimpleThreadPool.java)。

### 04 LRU 缓存

<p align="center">
  <a href="docs/diagrams/cache/lru-01-basic.svg"><img src="docs/diagrams/cache/lru-01-basic.svg" alt="LRU 缓存流程图" width="860"></a>
</p>

HashMap + 双向链表：`get` 命中也要移到头；`put` 已存在 key 不增容量，新 key 满容量淘汰链表尾。源码：[`LruCache`](src/main/java/com/backend/essentials/cache/LruCache.java)。

**进阶（未实现，仅场景）：带过期时间的 LRU**

<p align="center">
  <a href="docs/diagrams/cache/lru-02-ttl.svg"><img src="docs/diagrams/cache/lru-02-ttl.svg" alt="带过期时间的 LRU 流程图" width="860"></a>
</p>

节点多存 `expireAt`；`get` 先判断 `now < expireAt`（命中则移到头），过期就删除并返回 null；`put` 满容量时先清过期，再按 LRU 淘汰。TTL 与 LRU 是两条独立的线，详见 [场景 02 · 带 TTL 的 LRU](docs/scenarios/cache/02-lru-with-ttl.md)。

### 05 LFU 缓存

<p align="center">
  <a href="docs/diagrams/cache/lfu.svg"><img src="docs/diagrams/cache/lfu.svg" alt="LFU 缓存流程图" width="860"></a>
</p>

按频次分组 + 每组双向链表：`get` 命中、`put` 已存在都让频次 +1；淘汰 `minFreq` 组尾，同频按最久未使用；旧组为空时 `minFreq++`。源码：[`LfuCache`](src/main/java/com/backend/essentials/cache/LfuCache.java)。

### 06 布隆过滤器

<p align="center">
  <a href="docs/diagrams/bloom/bloom-filter.svg"><img src="docs/diagrams/bloom/bloom-filter.svg" alt="布隆过滤器流程图" width="860"></a>
</p>

按公式算 `m`、`k`；`add` 把双重哈希得到的 k 位全部置 1；`mightContain` 碰到一个 0 就返回 false——没有假阴性，可能有假阳性；标准版不支持删除。源码：[`BloomFilter`](src/main/java/com/backend/essentials/bloom/BloomFilter.java)。

### 07 Snowflake 分布式 ID

<p align="center">
  <a href="docs/diagrams/id/snowflake.svg"><img src="docs/diagrams/id/snowflake.svg" alt="Snowflake 64 位 ID 生成流程图" width="860"></a>
</p>

64 位布局：1 bit 符号（0）+ 41 bit 时间戳 + 5 bit 数据中心 + 5 bit worker + 12 bit 序列；同毫秒序列用尽等待下一毫秒，时钟回拨或早于 epoch 抛异常。源码：[`SnowflakeIdGenerator`](src/main/java/com/backend/essentials/id/SnowflakeIdGenerator.java)。

### 08 有界阻塞队列

<p align="center">
  <a href="docs/diagrams/queue/bounded-blocking-queue.svg"><img src="docs/diagrams/queue/bounded-blocking-queue.svg" alt="有界阻塞队列流程图" width="860"></a>
</p>

一把锁 + `notFull` / `notEmpty` 两个 Condition；等待放在 `while` 循环中；带超时版本用 `awaitNanos` 循环重算剩余时间；`shutdown` 后入队拒收但已有元素仍可取出。源码：[`BoundedBlockingQueue`](src/main/java/com/backend/essentials/queue/BoundedBlockingQueue.java)。

### 09 平滑加权轮询

<p align="center">
  <a href="docs/diagrams/loadbalance/smooth-wrr.svg"><img src="docs/diagrams/loadbalance/smooth-wrr.svg" alt="平滑加权轮询流程图" width="860"></a>
</p>

每次 `current += weight` → 选最大（并列取先加入）→ 选中者 `current -= totalWeight`；权重 5:1:1 的序列是 `A A B A C A A`，一轮内出现次数严格等于权重。源码：[`SmoothWeightedRoundRobin`](src/main/java/com/backend/essentials/loadbalance/SmoothWeightedRoundRobin.java)。

### 更多场景流程图

节点下线迁移、哈希倾斜诊断、生产化动态换环、限流算法选型决策树等场景图不在上面的核心算法列表里，统一放在 [场景手册总览](docs/scenarios/README.md)；带 TTL 的 LRU 已嵌在上面的 LRU 小节。所有 SVG 源文件位于 [`docs/diagrams/`](docs/diagrams/)。

## 快速开始

环境：JDK 21、Maven 3.9+。

```powershell
# 1. 确认骨架与测试可编译（当前应通过）
mvn -q -DskipTests test-compile

# 2. 查看题目契约：打开对应 src/main 下的类与 Javadoc
# 3. 自己实现某个专题后，只跑该测试
mvn test -Dtest=LruCacheTest

# 4. 全量验收（初始会失败，全部实现后应 68/68 通过）
mvn test
```

> 初始测试失败是正常的：失败原因全部是 `UnsupportedOperationException("TODO: 手撕实现 ...")`。不要删除测试或跳过测试来“变绿”。

### 命令行速查

| 目标 | 命令 |
| --- | --- |
| 只编译 | `mvn -q -DskipTests test-compile` |
| 单题测试 | `mvn test -Dtest=ConsistentHashTest` |
| 按方法测试 | `mvn test -Dtest=RateLimiterTest#tokenBucketStartsFullRefillsGraduallyAndKeepsRemainderTime` |
| 限流器五个本地类 | `mvn test -Dtest=RateLimiterTest` |
| 分布式限流两个新题型 | `mvn test -Dtest="RedisTokenBucketRateLimiterTest,RedisSlidingWindowRateLimiterTest"` |
| Kafka 冒烟 Demo | `java -cp target/classes com.backend.essentials.kafka.KafkaSupportDemo` |
| 全部验收 | `mvn test` |
| 清理构建产物 | `mvn clean` |

## 目录结构

```text
后端常考/
├── pom.xml                         # Java 21 + JUnit 5 + Redisson + kafka-clients，仅此一个构建文件
├── README.md                       # 项目说明、题目清单、练习法
├── docs/
│   ├── INTERVIEW.md                # 每题口头追问、复杂度与检查清单
│   ├── scenarios/                  # 13 个场景手册（场景 + 数值 + 边界 + 追问）
│   └── diagrams/                   # 场景与核心算法流程图（SVG，按专题分目录）
└── src/
    ├── main/java/com/backend/essentials/
    │   ├── consistenthash/         # 01 一致性哈希
    │   ├── ratelimit/              # 02 固定窗口 / 滑动窗口日志 / 滑动窗口计数 / 漏桶 / 令牌桶
    │   │   └── distributed/        # 02-F / 02-G 分布式限流题型 + Kafka 事件旁路
    │   ├── redis/                  # Redis / Redisson 连接与 key 工具（不含算法实现）
    │   ├── kafka/                  # KafkaSupport 工具与 KafkaSupportDemo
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
4. **限流器五件套**（`FixedWindowRateLimiter` → `SlidingWindowRateLimiter` → `SlidingWindowCounterRateLimiter` → `LeakyBucketRateLimiter` → `TokenBucketRateLimiter`）— 固定窗口、滑动日志/计数、漏桶、令牌桶与线程安全
5. **有界阻塞队列**（`BoundedBlockingQueue`）— 锁、条件变量、超时等待、关闭协议
6. **平滑加权轮询**（`SmoothWeightedRoundRobin`）— 调度公平性与并发安全
7. **一致性哈希**（`ConsistentHash`）— 虚拟节点、哈希环、碰撞与节点摘除
8. **LFU Cache**（`LfuCache`）— 按频次分桶 + 同频 LRU 淘汰
9. **自研线程池**（`SimpleThreadPool`）— 核心/最大线程、任务队列、拒绝策略、优雅关闭与空闲回收
10. **分布式限流扩展**（`RedisTokenBucketRateLimiter`、`RedisSlidingWindowRateLimiter`）— Redis 原子状态 + Redis TIME + 多实例并发；先完成本地 02-A~02-E 再挑战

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

### 02 五种限流器

- **固定窗口**：窗口边界在哪里？临界突刺（两个窗口交界）会怎样？
- **滑动窗口日志**：时间戳等于 `now - window` 是否计入窗口？多许可一次申请失败会不会扣额度？
- **滑动窗口计数**：`estimated = curCount + prevCount × (1 − elapsedFraction)` 为什么是近似？跨过多个空窗口时为什么必须清空 `prevCount`？
- **漏桶（水位版）**：初始水位为什么是 0？先漏水还是先加水？`capacity` 与 `leakIntervalMillis` 分别控制什么？
- **令牌桶**：初始桶是否满？小数时间间隔的余量如何保留？令牌不足时失败是否消耗令牌？
- 全部线程安全；构造参数与 `permits <= 0` 校验；注入时钟便于确定性测试。
- 追问：漏桶和令牌桶区别？固定窗口计数与滑动窗口计数如何处理临界问题？分布式场景怎样用 Redis Lua 实现？
- 场景与流程图：[限流器场景手册](docs/scenarios/ratelimit/README.md)（图中 5 种算法 + 选型决策 + Redis 分布式限流）

### 02 延伸 · 分布式限流（Redis + Kafka）

- **Redis 令牌桶**（02-F）：为什么桶状态要放 Redis？如何用 Lua / `RScript` 让补令牌、判断、扣减一步原子完成？为什么统一使用 Redis TIME 而不是各实例本地时钟？不足一个补充间隔的余数时间怎么保留？
- **Redis 滑动窗口日志**（02-G）：ZSET 的 score 存什么？`ZREMRANGEBYSCORE` 的边界为什么是 `<= now - window`？为什么成员必须唯一（不能只用时间戳）？一次申请多个许可如何保证全有或全无？
- **多实例并发**：为什么 Redis 单命令原子不代表多步业务原子？为什么测试要同时验证「共享同一 key 的两个 limiter 实例」和 20 线程并发恰好放行 limit 个？
- **Kafka 的职责**：`KafkaSupport` 提供哪些能力？`RateLimitEvent` / `KafkaRateLimitEventPublisher` 在架构里为何是异步旁路？如果 Kafka 超时/不可用，限流判定应该怎么办？
- 代码与测试：[`distributed` 包说明](src/main/java/com/backend/essentials/ratelimit/distributed/package-info.java)、[`KafkaSupport`](src/main/java/com/backend/essentials/kafka/KafkaSupport.java)、[场景 07](docs/scenarios/ratelimit/07-redis-distributed.md)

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

- 当前仓库是**练习进行中状态**：题目 01 一致性哈希已完成（6/6）；限流器 5 个本地类已完成（`RateLimiterTest` **11/11 通过**）；分布式限流 02-F `RedisTokenBucketRateLimiter` 已完成（**5/5 通过**）、02-G `RedisSlidingWindowRateLimiter` 已完成（**6/6 通过**）；其余 7 个类仍为 `TODO`，`KafkaSupport` 工具已就绪。
- 68 条测试中 **28 条通过**、40 条仍因未实现而失败/错误（7 失败 + 33 错误，全部来自 7 个 `TODO` 类）。全部 68 条通过后，可把 README 顶部状态改成 `全部手撕完成`，并保留你的实现提交。
- 如果需要继续练并发进阶题（读写锁、ReentrantLock、线程交替打印、Future/CompletableFuture、简易 RPC 等），可以新建 issue 或在 README 清单里追加专题后再写契约和测试。

## 练习文档

- [docs/INTERVIEW.md](docs/INTERVIEW.md)：每题口头追问、复杂度、面试表述模板与自评表
- [docs/scenarios/README.md](docs/scenarios/README.md)：场景手册总览（一致性哈希 / 限流器 / LRU，含 SVG 流程图）
- 题目源码位于 `src/main/java/com/backend/essentials/`，验收测试位于 `src/test/java/com/backend/essentials/`
