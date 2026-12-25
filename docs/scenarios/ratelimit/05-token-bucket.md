# 场景 05 · 令牌桶：按需补令牌，不用定时器

> **一句话**：只保存 `tokens` 与 `last` 两份状态；请求到达时按经过时间补令牌，再看够不够扣。容量控制突发，速率控制平均。
>
> 所属专题：[限流器](README.md) · 对应实现：[`TokenBucketRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/TokenBucketRateLimiter.java)（02-C，已手写实现，验收通过 ✓；`permits <= 0` 现抛 `IllegalArgumentException`，`permits > capacity` 返回 `false`）· 验收：[`RateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/RateLimiterTest.java)

![场景 05 流程图：令牌桶](../../diagrams/ratelimit/rl-05-token-bucket.svg)

## 场景

接口希望「平均每秒 10 个请求，但允许短时间突发最多 3 个」——例如登录验证码发送、消息推送、API 配额。令牌桶用「令牌」表示额度：

- 桶里最多攒 `capacity` 个令牌（容量，控制突发上限）；
- 每经过一个补令牌间隔，补 1 个令牌（速率，控制平均）；
- 请求携带 `permits` 个令牌的需求：够就扣、放行；不够就拒绝。

桶初始为满。**不需要后台线程定时补令牌**：请求到达时按经过的时间补算即可（图中的「按需计算代币，无需循环」）。

## 主流程（对应流程图）

1. 初始：`tokens = capacity`（满桶），`last = now`。
2. 请求到达，读取 `now`；注入时钟必须非递减，回拨抛 `IllegalStateException`。
3. 按需补令牌：
   ```text
   elapsed = now − last
   tokens = min(capacity, tokens + elapsed × rate)
   last = now
   ```
4. 判断 `tokens < permits`：
   - 是：拒绝，不扣令牌；
   - 否：`tokens -= permits`，放行。
5. 返回结果。没有请求就不补——状态只有 `tokens` 和 `last`。

> 图中伪代码用浮点 `tokens` 与 `rate`（个/秒）；本仓库骨架的契约是「每满一个 `refillIntervalMillis` 补 1 个，不足一个间隔的剩余时间保留」。两者在 `rate = 1000 / refillIntervalMillis` 时等价：小数令牌在小数间隔后可用，整数令牌版本把小数部分表示为剩余时间。

## 契约细节

- `capacity >= 1`、`refillIntervalMillis >= 1`；非法参数抛 `IllegalArgumentException`；`clockMillis == null` 抛 `NullPointerException`。
- 桶初始为满：`capacity` 个令牌；每经过一个完整的 `refillIntervalMillis` 补 1 个令牌，但不超过容量。
- **不足一个间隔的剩余时间必须保留**到下一次补充。
- 一次申请多个令牌须一次满足，成功才原子扣减；失败不扣减。
- 线程安全；注入时钟必须非递减，回拨抛 `IllegalStateException`。

## 走一遍（测试轨迹，`capacity=3, refillInterval=100ms`）

```text
t=0      tryAcquire(3) → 放行，tokens=0
t=99     tryAcquire(1) → 拒绝（还没满一个间隔）
t=250    已过 2 个完整间隔：+2 → 申请 2 个成功，tokens=0，余下 50ms 保留
t=300    又满 1 个间隔：+1 → 申请 1 个成功
t=10000  长期空闲：最多封顶在 3 个 → tryAcquire(3) 成功
```

`250ms` 时补了 2 个，但 `250` 不是 `100` 的整数倍：剩下的 `50ms` 不能在 `250` 被丢掉，否则 `300ms` 时就不够再补 1 个。这就是契约里「剩余时间必须保留」的含义。

## 边界与易错点

- **初始满桶**：桶一开始是满的，允许启动瞬间的突发；如果业务要冷启动不突发，需要额外规定初始令牌数。
- **cap 封顶**：空闲再久也只能攒到 `capacity`，不能「欠账」或超过突发上限。
- **剩余时间保留**：用 `lastRefillTime += intervals * intervalMillis` 只推进已补充的整数个间隔，不要直接把 `last` 设为 `now`（会丢掉余数）。
- **一次申请多个令牌**：先检查 `tokens`，够才扣；失败不扣任何令牌。`permits` 大于 `capacity` 时永远无法成功。
- **时钟回拨**：抛 `IllegalStateException`；使用单调时钟（或注入时钟）避免墙上时钟跳变导致令牌计算错误。
- **并发**：补令牌 + 判断 + 扣减必须在同一把锁/原子操作内；否则可能超发或丢令牌。
- **定时器 vs 按需**：定时补充需要调度线程和额外状态；按需补算只用两个状态，是更常见的选择。
- **容量与速率**：`capacity` 决定能承受多长的突发（突发量），`rate` 决定长期平均吞吐。两者不要互相替代：只调大容量会让长期速率不受控。

## 面试追问

- 令牌桶与漏桶的区别？哪个允许突发？
- 为什么初始是满的？桶容量和补充速率分别控制什么？
- 如何不用定时器实现补令牌？不足一个间隔的时间怎么处理？
- `tokens` 用浮点好还是整数 + 剩余时间好？各有什么边界问题？
- 令牌桶在 Redis 中怎么实现分布式版本？`TIME`、Lua、key TTL 怎么配合？
- 如果业务要求「每个用户独立限流」，状态怎么存放？怎么避免 key 无限增长？

## 下一步

[场景 06 · 限流算法怎么选](06-algorithm-selection.md)
