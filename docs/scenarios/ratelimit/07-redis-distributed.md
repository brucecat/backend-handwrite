# 场景 07 · Redis 分布式限流：多实例共享同一份计数状态

> **一句话**：本地内存限流在每个实例里各算各的；多副本部署时，把限流状态放到 Redis，用 Lua / Redisson 在一次原子调用里完成「读取状态 → 判定 → 写回」。
>
> 所属专题：[限流器](README.md) · 工具类：[`RedisSupport`](../../../src/main/java/com/backend/essentials/redis/RedisSupport.java) · 冒烟 Demo：[`RedisSupportDemo`](../../../src/main/java/com/backend/essentials/redis/RedisSupportDemo.java)
>
> **边界**：本页只交付 Redis 基础设施封装与场景解析；`RedisRateLimiter` 的具体算法实现仍由你自己手撕，不在仓库提供参考答案。分布式令牌桶 02-F 与分布式滑动窗口 02-G 已在新包 `com.backend.essentials.ratelimit.distributed` 中提供 TODO 骨架、契约与验收测试（见 [限流器场景手册](README.md)）。

![Redis 分布式限流流程图](../../diagrams/ratelimit/redis-distributed-ratelimit.svg)

## 为什么需要 Redis 限流

假设同一个服务有 3 个实例，配置「每租户每秒 100 次」：

- 只用本地内存计数器：每个实例最多各放行 100 次，全局实际可能放行 300 次；
- Kubernetes 扩缩容、滚动发布时，本地计数随实例消失，额度被重置；
- 网关多副本、Client 连接被负载均衡打散，同一个租户的请求会落到不同实例。

所以要有一个**所有实例共享的状态存储**，最常用的是 Redis：

```text
单机内存：instance1 计 100 + instance2 计 100 + instance3 计 100 = 全局 300
Redis：   3 个实例读写同一个 key = 全局 100
```

## 远端 Redis 连接信息

本轮实测 `111.228.10.93:6379` TCP 可达，`PING` 返回 `+PONG`（当时未启用鉴权），该机 Redis 已使用的库：

| DB | 说明 |
| --- | --- |
| db0 | 26 个键（已有业务） |
| db9 | 8 个键（已有业务） |
| db14 | 6 个键（agent-gateway 使用） |
| **db15** | **0 个键，本仓库默认使用** |

默认配置不写密码，全部由环境变量覆盖：

| 环境变量 | 默认值 | 含义 |
| --- | --- | --- |
| `REDIS_HOST` | `111.228.10.93` | Redis 地址 |
| `REDIS_PORT` | `6379` | Redis 端口 |
| `REDIS_DATABASE` | `15` | 独立 DB，避免影响已有业务 |
| `REDIS_PASSWORD` | 空 | 若 Redis 开启鉴权，由运行环境注入 |
| `REDIS_CLIENT_NAME` | `backend-handwrite` | 便于在 Redis 客户端列表定位 |
| `REDIS_CONNECT_TIMEOUT_MS` | `3000` | 连接超时 |

> 凭证不入库、不进 remote URL、不作运行时依赖；Redis 若启用密码，请在你自己的终端/部署环境设置 `REDIS_PASSWORD`。

## 依赖与工具类

`pom.xml` 已新增：

```xml
<dependency>
    <groupId>org.redisson</groupId>
    <artifactId>redisson</artifactId>
    <version>3.52.0</version>
</dependency>
```

[`RedisSupport`](../../../src/main/java/com/backend/essentials/redis/RedisSupport.java) 提供：

- `client()`：懒加载、线程安全的 `RedissonClient` 单例；
- `buildConfig()`：单机 Redis 配置（连接池、超时、重试退避、客户端名、可选密码）；
- `key(String... parts)`：统一 key 前缀 `backend-handwrite:ratelimit:`；
- `execute(Function<RedissonClient, T>)` / `executeVoid(Consumer<RedissonClient>)`：在共享客户端上执行任意 Redis 操作；
- `rateLimiter(String name)`：返回 Redisson 的 `RRateLimiter` 句柄；
- `ping()`：连通性探测；
- `configSummary()`：输出非敏感连接摘要；
- `shutdown()`：关闭客户端。

运行冒烟 Demo：

```powershell
cd 后端常考
mvn -q -DskipTests test-compile
java -cp "target/classes;$env:MAVEN_CP" com.backend.essentials.redis.RedisSupportDemo
```

> 若当前工作区里其他正在手撕的类尚未编译通过，可先用 Maven  classpath 单独编译 `redis` 包；本轮已单独验证 `RedisSupport` 与 `RedisSupportDemo` 编译无警告，且 `ping = true`。

## 两条落地路径（实现留给你）

### 路径 A：基于 Redisson `RRateLimiter`

```java
RRateLimiter limiter = RedisSupport.rateLimiter("tenant:42:chat:tokenBucket");
// 下面这些由你按 RateLimiter 契约自行封装：
// limiter.setRate(Rate.create(RateIntervalUnit.SECONDS).perClient(100));
// limiter.tryAcquire(permits);
```

适合快速获得 Redisson 内置的分布式令牌桶/速率限制能力，但**不要在题库里直接把它当成手撕答案**；建议你自己再写一层 `RedisRateLimiter implements RateLimiter`，把 `permits <= 0`、多许可原子、返回语义、异常降级与可观测指标补齐。

### 路径 B：自定义 Lua 脚本

把你已经手撕过的 5 种算法搬到 Redis：

- 固定窗口：`INCR` + `EXPIRE`，或用 Lua 一次完成「判断窗口 + 计数」；
- 滑动窗口日志：Redis `ZSET` 存时间戳，Lua 一次完成 `ZREMRANGEBYSCORE` → `ZCARD` → `ZADD`；
- 滑动窗口计数：两个 `INCR` 计数器 + 当前窗编号/偏移，Lua 一次完成估算与扣减；
- 漏桶（水位）：Lua 一次完成漏水、进位和容量判断；
- 令牌桶：Lua 一次完成补令牌、扣令牌、写回。

关键约束：**读取状态、计算、写回必须在同一个 Lua 脚本里完成**。不要用「先 GET、再在 Java 里判断、再 SET」两步操作，并发下会超发。

## 核心设计要点

### 1. key 设计

```text
backend-handwrite:ratelimit:{tenantId}:{routeId}:{algorithm}
backend-handwrite:ratelimit:{tenantId}:{model}:{rpm}
backend-handwrite:ratelimit:{tenantId}:{model}:{tpm}
backend-handwrite:ratelimit:{tenantId}:{model}:{concurrency}
```

- 带前缀，避免和其他项目共用 Redis 时误删；
- 带维度（租户、用户、路由、模型、算法），别所有接口共用一个桶；
- 每个 key 设置 `EXPIRE`，空闲租户要能自动回收；
- Redis Cluster 下可以用 hash tag 把同一租户的多个 key 放到同一槽，例如 `{tenant:42}:rpm` / `{tenant:42}:tpm`。

### 2. 原子性

Redis 单线程执行命令，Lua 脚本在执行期间不会被其他命令打断，因此：

```text
读取状态 → 计算额度 → 判断 → 写回/不写回 → 设置 TTL
```

放在一个 Lua 脚本里，就能做到多实例下「全有或全无」。Redisson 的 `RRateLimiter` 内部也是类似思路。

### 3. 时钟来源

- 固定窗口、滑动窗口计数、令牌桶都依赖时间；
- 优先用 Redis `TIME` 作为统一时间源，或保证所有网关实例 NTP 同步；
- 不要把「墙上时钟 `currentTimeMillis`」和「单调时钟 `nanoTime`」混在同一个估算公式里；
- 测试时通过注入时钟或可控 Redis 时间保证确定性。

### 4. 多级限流

不要把 Redis 当成唯一防线：

```text
边缘网关（APISIX / Nginx）  粗粒度 IP / 连接数限流，挡住滥用
  ↓
本地限流                    每实例挡瞬时突发，减少 Redis 压力
  ↓
Redis 全局限流              租户 / 用户 / 路由 / 模型级别的权威计数
  ↓
并发 / 配额 / 熔断          长连接、Token 预算、下游保护
```

Redis 全局限流负责「跨实例准确」，本地预检负责「低延迟与降载」，两者职责不同，不要在同一个维度上重复扣减。

### 5. Redis 故障与降级

Redis 不可用、超时或脚本报错时，必须显式选择策略：

| 策略 | 含义 | 适用 |
| --- | --- | --- |
| fail-open | 暂时放行 | 核心交易链路，宁可短时超限也不能全站不可用 |
| fail-closed | 直接拒绝 | 保护下游不被打挂，如昂贵 LLM 调用 |
| 本地保守限流 | 退化为每实例一个更严格的小额度 | 兼顾可用性与保护，推荐作为默认降级 |

同时给 Redis 调用设置连接超时、读超时、重试上限和熔断；不要把 Redis 延迟算进业务超时预算里无限叠加。

## 分布式限流扩展：Redis + Kafka 的落点（2026-12-25）

新包 `com.backend.essentials.ratelimit.distributed` 已放好两道 TODO 题型与配套基础设施：

| 题型 | 骨架（TODO） | 验收测试 | 关键契约 |
| --- | --- | --- | --- |
| 02-F 分布式令牌桶 | [`RedisTokenBucketRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/distributed/RedisTokenBucketRateLimiter.java) | [`RedisTokenBucketRateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/distributed/RedisTokenBucketRateLimiterTest.java)（5 条） | 状态键 `RedisSupport.key("token-bucket", key)`；桶满初始化；每 `refillIntervalMillis` 补 1 个并保留余数时间；`permits <= 0` 抛 `IllegalArgumentException`；`permits > capacity` 返回 false；多许可全有或全无；用 Redis TIME + Lua/RScript 原子执行 |
| 02-G 分布式滑动窗口 | [`RedisSlidingWindowRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/distributed/RedisSlidingWindowRateLimiter.java) | [`RedisSlidingWindowRateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/distributed/RedisSlidingWindowRateLimiterTest.java)（6 条） | 状态键 `RedisSupport.key("sliding-window", key)`；ZSET 滑动窗口日志精确版；窗口 `(now-window, now]`；`ZREMRANGEBYSCORE` 清理 `<= now-window`；`ZCARD + permits <= limit` 才写入 `permits` 条唯一成员；Redis TIME + Lua/RScript 原子执行 |

**Kafka 工具类（同一台服务器 `111.228.10.93:9092`）**：

- [`KafkaSupport`](../../../src/main/java/com/backend/essentials/kafka/KafkaSupport.java)：环境变量配置、共享 `KafkaProducer` / `AdminClient` 单例、`newConsumer(groupId)` 工厂、`send` / `sendAsync` / `poll` / `ensureTopic` / `deleteTopic` / `listTopics` / `ping` / `shutdown`；`KafkaSupportDemo` 可实跑建 topic → 发送 → 消费 → 删除。
- [`RateLimitEvent`](../../../src/main/java/com/backend/essentials/ratelimit/distributed/RateLimitEvent.java) 与 [`KafkaRateLimitEventPublisher`](../../../src/main/java/com/backend/essentials/ratelimit/distributed/KafkaRateLimitEventPublisher.java)：放行/拒绝决策的异步审计事件，JSON 为 value、限流 key 为 message key。
- **架构边界**：Redis 是限流正确性的权威状态；Kafka 只做异步旁路（审计、监控、计费），不参与判定，也不要在 `tryAcquire` 里阻塞等待发送结果。Kafka 不可用时放行结果不受影响。
- **测试地址**：Redis 默认 `111.228.10.93:6379/15`（`RedisSupport`），Kafka 默认 `111.228.10.93:9092`（`KafkaSupport`）；凭据全部走环境变量。

**02-F 分布式令牌桶 · 流程图与示意图**

![02-F 分布式令牌桶流程图与 Redis 桶示意图](../../diagrams/ratelimit/rl-07-redis-token-bucket.svg)

**02-F 代码执行流程图**（Java 前置校验 + Redis Lua 原子区）：

![02-F Redis 令牌桶完整执行流程图](../../diagrams/ratelimit/rl-07-redis-token-bucket-flow.svg)

**02-G 分布式滑动窗口 · 流程图与示意图**

![02-G 分布式滑动窗口流程图与 ZSET 示意图](../../diagrams/ratelimit/rl-08-redis-sliding-window.svg)

**02-G ZSET 账本原理与代码执行流程图**（左开右闭窗口 + Java 校验 → Redis Lua 原子区）：

![02-G 滑动窗口 ZSET 账本原理图](../../diagrams/ratelimit/rl-08-redis-sliding-window-principle.svg)

![02-G Redis 滑动窗口完整执行流程图](../../diagrams/ratelimit/rl-08-redis-sliding-window-flow.svg)

**手撕步骤建议**：

1. 先看 `RedisTokenBucketRateLimiter` 的 Javadoc 契约，写 Lua 脚本完成「取 Redis TIME → 补令牌并保留余数 → 判断 → 扣减/写回」，用 `RedisSupport.execute(client -> client.getScript().eval(...))` 执行；
2. 再实现 `RedisSlidingWindowRateLimiter`：ZSET 成员必须唯一（如 `now:UUID:序号`），`ZREMRANGEBYSCORE` 与 `ZCARD`、`ZADD` 都在同一脚本里；
3. 构造校验与 `permits <= 0` 按 `RateLimiter` 契约抛 `IllegalArgumentException`，`permits > capacity/limit` 返回 false；
4. 运行 `mvn test -Dtest="RedisTokenBucketRateLimiterTest,RedisSlidingWindowRateLimiterTest"`（依赖远端 Redis 可达，否则 JUnit Assumption 跳过），连续多跑几次验证并发稳定性；
5. Kafka 旁路先用 `KafkaSupportDemo` 验证连通性，再通过 `KafkaRateLimitEventPublisher` 在限流判定之后异步发事件。

## 面试追问

- 为什么多个实例不能各用本地内存计数器？扩容/缩容时会发生什么？
- 为什么「GET → Java 判断 → SET」不是原子操作？举个例子说明并发超发。
- Redis Lua 脚本为什么适合限流？有哪些缺点（脚本复杂度、热 key、单点/主从切换）？
- 固定窗口、滑动窗口日志、令牌桶分别如何用 Redis 数据结构表达？
- 多租户场景下怎么设计 key、TTL 和 hash tag？
- Redis 故障时选择 fail-open 还是 fail-closed？为什么很多系统会做「本地保守限流」？
- 同一个租户同时限制 RPM、TPM、并发数时，如何避免多个 Redis 调用之间出现部分扣减？
- 为什么分布式令牌桶/滑动窗口的「读 → 算 → 写」必须在一个 Lua/RScript 里完成？为什么统一使用 Redis TIME？
- 为什么 Kafka 适合做限流事件的异步旁路而不适合放进限流判定的关键路径？

## 下一步

回到 [限流器场景手册](README.md) 或查看 [限流算法选型](06-algorithm-selection.md)。
