# 限流器 · 场景手册

> 你提供的图里是 5 种限流算法：固定窗口计数、漏桶、滑动窗口日志、滑动窗口计数、令牌桶。本手册逐个给出场景与流程图；仓库已有的题目不重复建页，缺的补齐题型（骨架 + 契约 + 验收测试）与场景解析，并额外增加 Redis 分布式限流场景。**5 个限流器实现类现已由你手写完成，`RateLimiterTest` 11/11 通过，下面附做题判定与修复记录。**
>
> 返回：[场景手册总览](../README.md)

## 5 种算法 · 仓库对照与去重

| 图里的算法 | 仓库是否已有手写类 | 本手册场景页 | 内存 | 输出/突发特征 |
| --- | --- | --- | --- | --- |
| 固定窗口计数 Fixed Window | ✅ [`FixedWindowRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/FixedWindowRateLimiter.java)（02-A，已完成 ✓） | [01 固定窗口](01-fixed-window.md) | O(1) | 每窗独立计数；窗口边界可双倍突刺 |
| 滑动窗口日志 Sliding Window Log | ✅ [`SlidingWindowRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/SlidingWindowRateLimiter.java)（02-B，已完成 ✓） | [02 滑动日志](02-sliding-window-log.md) | O(limit) | 任意连续窗口精确；内存随 limit 涨 |
| 滑动窗口计数 Sliding Window Counter | ✅ [`SlidingWindowCounterRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/SlidingWindowCounterRateLimiter.java)（02-E，已完成 ✓） | [03 滑动计数](03-sliding-window-counter.md) | O(1) | 两格加权估算，近似；比固定窗口平滑 |
| 漏桶 Leaky Bucket | ✅ [`LeakyBucketRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/LeakyBucketRateLimiter.java)（02-D，水位版，已完成 ✓） | [04 漏桶](04-leaky-bucket.md) | 图中队列版 O(B)；题型水位版 O(1) | 队列版排队后恒速流出；水位版按固定间隔漏水、超容量拒绝 |
| 令牌桶 Token Bucket | ✅ [`TokenBucketRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/TokenBucketRateLimiter.java)（02-C，已完成 ✓） | [05 令牌桶](05-token-bucket.md) | O(1) | 允许容量范围内的突发，限制平均速率 |
| Redis 分布式限流 | 🛠 基础设施：[`RedisSupport`](../../../src/main/java/com/backend/essentials/redis/RedisSupport.java)（不含算法实现） | [07 Redis 分布式限流](07-redis-distributed.md) | 共享 Redis 状态 | 多实例原子判定，支持本地预检与故障降级 |

另加一页选型决策：[06 限流算法怎么选](06-algorithm-selection.md)。

### 分布式限流扩展（02-F / 02-G，TODO 待手撕）

新增包 `com.backend.essentials.ratelimit.distributed`，把限流搬到「多实例共享 Redis 状态 + Kafka 异步事件」的架构：

| 题型 | TODO 骨架 | 验收测试 | 要点 |
| --- | --- | --- | --- |
| 02-F 分布式令牌桶 | [`RedisTokenBucketRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/distributed/RedisTokenBucketRateLimiter.java) | [`RedisTokenBucketRateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/distributed/RedisTokenBucketRateLimiterTest.java)（5 条） | 状态键 `RedisSupport.key("token-bucket", key)`；Redis TIME + Lua/RScript 原子补令牌/判断/扣减；保留不足一个间隔的余数时间 |
| 02-G 分布式滑动窗口 | [`RedisSlidingWindowRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/distributed/RedisSlidingWindowRateLimiter.java) | [`RedisSlidingWindowRateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/distributed/RedisSlidingWindowRateLimiterTest.java)（6 条） | 状态键 `RedisSupport.key("sliding-window", key)`；ZSET 滑动窗口日志精确版，窗口 `(now-window, now]`；`ZREMRANGEBYSCORE` + `ZCARD` + 写入原子完成 |

- **Redis 是权威状态**：`RedisSupport` 默认连接 `111.228.10.93:6379/15`，测试会通过 JUnit Assumption 检查可达性，每个测试使用唯一逻辑 key 并在结束后删除对应 Redis key；当前两套新测试共 11 条，因 TODO 全红属预期基线。
- **Kafka 是异步旁路**：[`KafkaSupport`](../../../src/main/java/com/backend/essentials/kafka/KafkaSupport.java) 默认连接同机的 `111.228.10.93:9092`，提供 Producer/Admin 单例、Consumer 工厂、`send`/`sendAsync`/`poll`/`ensureTopic`/`deleteTopic`/`listTopics`/`ping`/`shutdown`；[`KafkaSupportDemo`](../../../src/main/java/com/backend/essentials/kafka/KafkaSupportDemo.java) 实跑建 topic → 发送 → 消费 → 清理。
- **事件发布**：[`RateLimitEvent`](../../../src/main/java/com/backend/essentials/ratelimit/distributed/RateLimitEvent.java) + [`KafkaRateLimitEventPublisher`](../../../src/main/java/com/backend/essentials/ratelimit/distributed/KafkaRateLimitEventPublisher.java) 把放行/拒绝决策异步写入 Kafka 供审计/监控；Kafka 失败或积压不得影响 `tryAcquire` 判定。
- 详细契约与实现提示见 [`distributed` 包说明](../../../src/main/java/com/backend/essentials/ratelimit/distributed/package-info.java) 与 [`07-redis-distributed.md`](07-redis-distributed.md)。

**02-F 分布式令牌桶 · 流程图与示意图**

![02-F 分布式令牌桶流程图与 Redis 桶示意图](../../diagrams/ratelimit/rl-07-redis-token-bucket.svg)

**02-F 代码执行流程图**（Java 前置校验 + Redis Lua 原子区）：

![02-F Redis 令牌桶完整执行流程图](../../diagrams/ratelimit/rl-07-redis-token-bucket-flow.svg)

**02-G 分布式滑动窗口 · 流程图与示意图**

![02-G 分布式滑动窗口流程图与 ZSET 示意图](../../diagrams/ratelimit/rl-08-redis-sliding-window.svg)

![02-G 滑动窗口 ZSET 账本原理图](../../diagrams/ratelimit/rl-08-redis-sliding-window-principle.svg)

![02-G Redis 滑动窗口完整执行流程图](../../diagrams/ratelimit/rl-08-redis-sliding-window-flow.svg)

### 做题判定与修复记录（2026-12-25）

`mvn -q test -Dtest=RateLimiterTest`：**11 项运行，11 通过，0 失败，0 错误**（连续运行 10 次均通过）。

| 题型 | 实现方式 | 结果 | 本轮修复 / 备注 |
| --- | --- | --- | --- |
| 02-A 固定窗口 | `WindowState` + `AtomicReference` CAS | 3/3 相关断言通过 | `tryAcquire(permits <= 0)` 由返回 `false` 改为抛 `IllegalArgumentException`（原 `allLimitersValidateArguments:217` 失败） |
| 02-B 滑动窗口日志 | `ConcurrentLinkedQueue` 存时间戳 | 2/2 通过 | `tryAcquire` 加 `synchronized`，把清理、计数判断、写入 `permits` 个时间戳变为整体原子（原并发 101/103 ≠ 100） |
| 02-C 令牌桶 | 多 `AtomicLong` + CAS 自旋 | 2/2 通过 | 拆分参数校验：`permits <= 0` 抛 `IllegalArgumentException`，`permits > capacity` 才返回 `false`；建议后续收敛为不可变快照一次性 CAS |
| 02-D 漏桶（水位版） | 不可变 `State` + `AtomicReference` CAS | 2/2 通过；校验通过 | 无改动 |
| 02-E 滑动窗口计数 | `AtomicLong` 状态 + 窗口 CAS | 2/2 通过；校验通过 | 共享校验修复后并发用例 101≠100 暴露，`tryAcquire` 加 `synchronized` 后通过；可继续考虑不可变快照一次性 CAS |

> 注：`allLimitersValidateArguments` 修复 02-A 后继续执行到 02-D / 02-E 的 `tryAcquire(0/-1)` 断言，全部通过。

### 去重说明（重要）

- **固定窗口、滑动窗口日志、令牌桶**已经在仓库里（`FixedWindowRateLimiter` / `SlidingWindowRateLimiter` / `TokenBucketRateLimiter`，均有 Javadoc 契约与 `RateLimiterTest` 验收测试）。本次**没有新建重复的题或实现**，只补场景页与流程图。
- **漏桶、滑动窗口计数**此前没有，本次新增为题型（02-D、02-E）：最初只提供 TODO 骨架、Javadoc 契约与验收测试，**没有代写 Java 实现**；现已由你手写完成，判定见上表。场景页同步更新了对应契约与链接。
- 特别提醒：`SlidingWindowRateLimiter` 的类名只写「滑动窗口」，但它对应的是**滑动窗口日志**（保存时间戳）的契约，不是滑动窗口计数。`LeakyBucketRateLimiter` 的题型契约是**水位/计量版**（先漏水，再判断容量），不是图中展示的 FIFO 排队版；两种语义都在场景页里讲清楚了。
- 限流器 5 个实现类均已手写完成（不再有 `TODO`）；`mvn test -Dtest=RateLimiterTest` 已 **11/11 通过**。
- Redis 分布式限流场景已引入 `org.redisson:redisson:3.52.0` 与 [`RedisSupport`](../../../src/main/java/com/backend/essentials/redis/RedisSupport.java)；默认连接远端 `111.228.10.93:6379/15`，密码通过环境变量 `REDIS_PASSWORD` 注入。**不提供 `RedisRateLimiter` 实现**，核心算法仍由你手撕。

## 五种算法速览（图中思想的文字版）

| 算法 | 核心状态 | 放行条件 | 一句话 |
| --- | --- | --- | --- |
| 固定窗口计数 | 当前窗口编号 + 已用计数 | `used + permits ≤ limit` | 时间轴切成固定长度的窗口，每窗单独计数 |
| 滑动窗口日志 | 每个许可的时间戳队列 | 淘汰过期后 `size + permits ≤ limit` | 先清理、再加入、再比较日志长度 |
| 滑动窗口计数 | 上一窗计数 + 当前窗计数 | 估算 `cur + prev × 重叠比例` ≤ limit | 用两格计数器近似连续窗口 |
| 漏桶 | FIFO 队列 + 漏出节拍 | 队列未满则入队；按 r 恒速流出 | 请求排队，平滑输出 |
| 令牌桶 | `tokens` + `last` 时间 | 按经过时间补令牌，够用则扣 | 按需计算，无需循环 |

## 共同契约（来自 [`RateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/RateLimiter.java) 与五个实现类的 Javadoc）

- `permits <= 0` 抛 `IllegalArgumentException`；构造参数非法（`limit < 1`、`windowMillis < 1`、`capacity < 1`、`refillIntervalMillis < 1`、`leakIntervalMillis < 1`）抛 `IllegalArgumentException`；时钟为 `null` 抛 `NullPointerException`。
- **多许可原子性**：一次申请多个许可，要么全部成功并扣减/记录，要么失败且不扣减、不部分消耗。
- **线程安全**：所有实现必须线程安全。
- **可注入时钟**：`LongSupplier clockMillis` 用于确定性测试；滑动窗口日志、滑动窗口计数、漏桶、令牌桶都要求时钟非递减，检测到回拨抛 `IllegalStateException`。
- 固定窗口不要求检测回拨（只按 `floorDiv(now, windowMillis)` 切窗）；其余四个需要。
- **漏桶 vs 滑动窗口计数**：漏桶的水位记录“已接住但还没漏出的许可”，滑动窗口计数记录“当前窗 + 上一窗的重叠估算”；两者空间都是 O(1)（不含图中队列版）。

## 对应验收测试

[`RateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/RateLimiterTest.java) 覆盖了：

- 固定窗口：epoch 边界重置、多许可不部分消耗、20 线程 × 20 次并发恰好放行 100 个。
- 滑动窗口日志：`(now-window, now]` 左开右闭；`t = now - window` 的许可过期；时钟回拨；并发恰好 100。
- 滑动窗口计数：上一窗权重（走过 50% 时折算一半）、窗口切换、跨多个空窗口清零、多许可原子失败、时钟回拨、并发恰好 100。
- 漏桶（水位版）：初始水位 0、按间隔漏出、`250ms` 的 `50ms` 余量保留到 `300ms`、长期空闲后水位漏空、失败不加水、时钟回拨、并发恰好 100。
- 令牌桶：初始满桶、逐渐补充、`250ms` 时余下的 `50ms` 保留到 `300ms`、长期空闲封顶、时钟回拨、并发恰好 100。
- 参数校验：0 / 负数 / null 时钟、`tryAcquire(0)` / `tryAcquire(-1)`。
- Redis 连通性冒烟：`java -cp target/classes com.backend.essentials.redis.RedisSupportDemo`（详见 [场景 07](07-redis-distributed.md)）。

## 推荐阅读顺序

先看 [01 固定窗口](01-fixed-window.md) 理解「窗口」的切法与边界问题，再看 [02 滑动窗口日志](02-sliding-window-log.md) 的精确解与内存代价，接着 [03 滑动窗口计数](03-sliding-window-counter.md) 如何用 O(1) 换近似；然后看 [04 漏桶](04-leaky-bucket.md) 与 [05 令牌桶](05-token-bucket.md) 的「整形 vs 放行突发」差异，用 [06 选型](06-algorithm-selection.md) 串起来；最后看 [07 Redis 分布式限流](07-redis-distributed.md) 把本地算法扩展到多实例场景。

## 运行

```powershell
cd 后端常考
mvn test -Dtest=RateLimiterTest
```

> 当前 11/11 通过；不要为了变绿删测试或改契约。
