# 后端常考 · 场景手册（带流程图）

> 把题目放回真实场景里读懂：每个场景一页，先看流程图，再对照代码、走一遍数字、记住边界与追问。
>
> 覆盖 **3 个专题、14 个场景**；每个场景配一张独立 SVG 流程图，放在 [`docs/diagrams/`](../diagrams/)，GitHub 与本地都能直接打开放大。
>
> 9 大专题的核心算法流程图（未实现和已实现的题都有）统一放在根 [README](../../README.md) 的「算法流程图」章节。

## 这本手册解决什么问题

- 骨架类的 Javadoc 告诉你「实现什么」，但面试官常问「这个东西在什么场景下用、为什么这样设计」。
- 本手册把 `后端常考` 里的实现、Demo 与你提供的限流算法图，整理成**场景 → 流程 → 数字 → 边界**的读法。
- 流程图强调核心决策路径，不追求画全所有代码分支；精确契约仍以源码 Javadoc 与验收测试为准。

## 场景地图

### 01 一致性哈希（5 个场景 · 已有代码实测）

| 场景 | 一句话 | 对应实现 |
| --- | --- | --- |
| [01 同一个 key，永远找到同一个节点](consistenthash/01-key-affinity.md) | 虚拟节点撒环 + 顺时针 ceiling 查找，key 路由稳定 | [`ConsistentHash`](../../src/main/java/com/backend/essentials/consistenthash/ConsistentHash.java) |
| [02 下线一个节点，只迁移它负责的那一段环](consistenthash/02-node-migration.md) | 3 节点下线 1 个：只有 C 的弧段改投，迁移率约 1/3 | [`ConsistentHashDemo`](../../src/main/java/com/backend/essentials/consistenthash/ConsistentHashDemo.java) |
| [03 A 30% / B 70%：三种加权方案怎么选](consistenthash/03-weighted-routing.md) | 区间划分 / 加权哈希环 / 反馈闭环 的取舍与实测 | [`WeightedLoadBalancerDemo`](../../src/main/java/com/backend/essentials/consistenthash/WeightedLoadBalancerDemo.java) |
| [04 30 / 70 为什么偏了？把环切开量弧长](consistenthash/04-hash-skew-diagnosis.md) | 不采样请求，直接量弧长；FNV-1a vs Murmur3 | [`HashBiasDiagnostic`](../../src/main/java/com/backend/essentials/consistenthash/HashBiasDiagnostic.java) |
| [05 线上调权不锁读：不可变环 + AtomicReference](consistenthash/05-dynamic-ring-swap.md) | 读无锁；调权时重建整环后原子替换 | [`ProductionWeightedBalancer`](../../src/main/java/com/backend/essentials/consistenthash/ProductionWeightedBalancer.java) |

专题导读与代码走读：[一致性哈希场景手册](consistenthash/README.md)。

### 02 限流器（7 个场景 · 按图中 5 种算法去重 + Redis 分布式场景）

| 场景 | 一句话 | 仓库内对应 |
| --- | --- | --- |
| [01 固定窗口计数：简单，但卡在窗口边界](ratelimit/01-fixed-window.md) | 每窗独立计数，时间轴整除切窗；边界会突刺 | [`FixedWindowRateLimiter`](../../src/main/java/com/backend/essentials/ratelimit/FixedWindowRateLimiter.java)（02-A，已完成 ✓） |
| [02 滑动窗口日志：每个许可留一个时间戳](ratelimit/02-sliding-window-log.md) | 先清理过期、再比较、再记录；任意窗口精确 | [`SlidingWindowRateLimiter`](../../src/main/java/com/backend/essentials/ratelimit/SlidingWindowRateLimiter.java)（02-B，已完成 ✓） |
| [03 滑动窗口计数：用两格计数器估算](ratelimit/03-sliding-window-counter.md) | 当前窗 + 上一窗 × 重叠比例；O(1) 近似 | [`SlidingWindowCounterRateLimiter`](../../src/main/java/com/backend/essentials/ratelimit/SlidingWindowCounterRateLimiter.java)（02-E，已完成 ✓） |
| [04 漏桶：请求排队，按固定速率流出](ratelimit/04-leaky-bucket.md) | FIFO 队列容量 B、流出速率 r；队满拒绝 | [`LeakyBucketRateLimiter`](../../src/main/java/com/backend/essentials/ratelimit/LeakyBucketRateLimiter.java)（02-D，水位版，已完成 ✓） |
| [05 令牌桶：按需补令牌，不用定时器](ratelimit/05-token-bucket.md) | 保存 tokens 与 last，到达时按 elapsed × rate 补 | [`TokenBucketRateLimiter`](../../src/main/java/com/backend/essentials/ratelimit/TokenBucketRateLimiter.java)（02-C，已完成 ✓） |
| [06 限流算法怎么选：先问你要什么形状的流量](ratelimit/06-algorithm-selection.md) | 精度 / 内存 / 突发 / 延迟四个维度的决策树 | [`RateLimiterTest`](../../src/test/java/com/backend/essentials/ratelimit/RateLimiterTest.java) |
| [07 Redis 分布式限流：多实例共享同一份计数状态](ratelimit/07-redis-distributed.md) | Redis + Lua / Redisson 原子判定；本地预检与故障降级 | [`RedisSupport`](../../src/main/java/com/backend/essentials/redis/RedisSupport.java)（基础设施工具类，不含算法实现） |

**去重说明**：你图里的固定窗口、滑动窗口日志、令牌桶三个算法，仓库已有题目（02-A / 02-B / 02-C），本手册不重复建题，只补场景页和流程图；**漏桶、滑动窗口计数**此前没有，现已补为新增题型（02-D / 02-E），场景页同步解析。限流器 5 个本地实现类现已手写完成，`RateLimiterTest` **11/11 通过**，详见 [限流器场景手册的做题判定](ratelimit/README.md#做题判定2026-12-25)。场景 07 是 Redis 分布式限流扩展，交付 `RedisSupport` 工具类与场景解析；2026-12-25 又在 `com.backend.essentials.ratelimit.distributed` 新增 02-F [`RedisTokenBucketRateLimiter`](../../src/main/java/com/backend/essentials/ratelimit/distributed/RedisTokenBucketRateLimiter.java) / 02-G [`RedisSlidingWindowRateLimiter`](../../src/main/java/com/backend/essentials/ratelimit/distributed/RedisSlidingWindowRateLimiter.java) 的 TODO 骨架与 11 条验收测试，并配套 Kafka 工具 [`KafkaSupport`](../../src/main/java/com/backend/essentials/kafka/KafkaSupport.java) 与异步事件发布器 [`KafkaRateLimitEventPublisher`](../../src/main/java/com/backend/essentials/ratelimit/distributed/KafkaRateLimitEventPublisher.java)。特别提醒：仓库的 `SlidingWindowRateLimiter` 是**滑动窗口日志**，不是图中的滑动窗口计数；`LeakyBucketRateLimiter` 的题型采用水位/计量版，不是图中的 FIFO 排队版。

专题导读与契约速览：[限流器场景手册](ratelimit/README.md)。

### 04 LRU 缓存（2 个场景）

| 场景 | 一句话 | 仓库内对应 |
| --- | --- | --- |
| [01 LRU：get 也要“续命”](cache/01-lru-basics.md) | HashMap + 双向链表；get 命中要移到头，满容量淘汰尾 | [`LruCache`](../../src/main/java/com/backend/essentials/cache/LruCache.java)（已有，待手撕） |
| [02 带过期时间的 LRU：先看“死没死”，再看“用没用”](cache/02-lru-with-ttl.md) | 每节点多存 expireAt；TTL 与 LRU 是两条独立的线 | 场景扩展（暂无 TTL 手写类） |

专题导读：[LRU 缓存场景手册](cache/README.md)。

## 怎么读

1. **先看图**：流程图里的编号就是主流程；右侧/下方是一眼能看懂的示例与数字。
2. **对照代码**：每页顶部链接到对应实现类与验收测试；数字例子尽量直接取自测试夹具或 Demo 输出。
3. **读边界**：每个场景单列「易错点 / 边界」，这是面试追问最多的地方。
4. **合上再看**：照着流程图复述一遍，确认能说清每一步为什么存在。

## 约定与边界

- 本手册是**场景解析**，不替代实现与测试；限流器 5 个实现类已由你手写完成（判定见 [限流器场景手册](ratelimit/README.md)），本手册**不提供实现或参考答案**；LRU + TTL 仍只有场景解析，未新增手写类；Redis 分布式限流提供 `RedisSupport` 基础设施工具类，不含限流算法实现。核心实现统一由你手撕。
- 所有实测数字来自本机 Java 21 / Maven 3.9 上实跑对应 `main` 的输出，或直接取自 `src/test` 的夹具；换机器、换 key 集合会有采样波动。
- 评测与面试请以 **Javadoc 契约 + 验收测试** 为准；流程图是理解工具，不是规范文本。
- 流程图 SVG 为纯文本、无外部依赖，字体使用系统中文字体回退；如修改，保留 `viewBox` 即可继续缩放。

## 相关文档

- [README · 题目清单与手撕规则](../../README.md)
- [INTERVIEW · 口头追问与自评表](../INTERVIEW.md)
- [一致性哈希的实现文件目录](../../src/main/java/com/backend/essentials/consistenthash/)
- [限流器实现文件目录](../../src/main/java/com/backend/essentials/ratelimit/)
- [缓存实现文件目录](../../src/main/java/com/backend/essentials/cache/)
