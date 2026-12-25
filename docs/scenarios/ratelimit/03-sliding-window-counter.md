# 场景 03 · 滑动窗口计数：用两格计数器估算

> **一句话**：用「当前窗口已计数 + 上一窗口计数 × 还重叠的比例」来估算任意时刻的窗口用量；只保存两个计数器，`O(1)` 内存，换来近似。
>
> 所属专题：[限流器](README.md) · 对应题型：[`SlidingWindowCounterRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/SlidingWindowCounterRateLimiter.java)（02-E，已手写实现，验收通过 ✓；`tryAcquire` 已加 `synchronized`）· 验收：[`RateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/RateLimiterTest.java)
>
> 提醒：现有 `SlidingWindowRateLimiter` 是滑动窗口**日志**，不是本页的滑动窗口计数。

![场景 03 流程图：滑动窗口计数](../../diagrams/ratelimit/rl-03-sliding-counter.svg)

## 场景

固定窗口简单但有边界突刺；滑动窗口日志精确但每条许可要存时间戳，内存 `O(limit)`。如果 `limit` 很大（比如每用户每秒 10000 次）、实例很多，日志的内存不划算。

滑动窗口计数用两个计数器近似：

- 上一窗口计数 `prevCount`
- 当前窗口计数 `curCount`
- 当前窗口已走的时间比例 `elapsed / windowMillis`

假设上一窗口内的请求均匀分布，那么当前时刻回看一个窗口，上一窗口里仍有 `1 − elapsed/window` 的比例与当前窗口重叠：

```text
estimated = curCount + prevCount × (1 − elapsed / windowMillis)
```

图中的数字：上一窗 5、当前窗 3、当前走过 30% → 上窗重叠 70% →

```text
3 + 5 × 0.7 = 6.5
```

再用 `estimated + permits <= limit` 决定是否放行。

## 主流程（对应流程图）

1. 请求到达，读取 `now`；注入时钟非递减，检测到回拨抛 `IllegalStateException`。
2. 算当前窗口 `cur = floorDiv(now, windowMillis)`，已过时间 `elapsed = floorMod(now, windowMillis)`。
3. 窗口切换：`prevCount = curCount; curCount = 0`；如果跨了多个窗口，上一窗是空的 → `prevCount = 0`。
4. 估算：`estimated = curCount + prevCount × (1 − elapsed / windowMillis)`。
5. 判断 `estimated + permits <= limit`：满足则 `curCount += permits` 放行；否则拒绝，不扣当前窗额度。

## 数值例子（图中的数字）

```text
limit 先假设为 7：
上一窗的 5 个请求，仍然与当前窗重叠 70% → 折算 3.5
当前窗已用 3 个 → 估算窗口内用量 = 3 + 3.5 = 6.5
再申请 1 个：6.5 + 1 = 7.5 > 7 → 拒绝
```

如果把 `limit` 设为 8，则 `7.5 <= 8` → 放行。**别把 6.5 四舍五入成 7 再比较**，会改变边界结果；契约应写清用浮点估算值与 limit 比较。

## 与滑动日志的取舍

| 维度 | 滑动窗口日志 | 滑动窗口计数 |
| --- | --- | --- |
| 精度 | 任意连续窗口精确 | 近似（假设上一窗请求均匀） |
| 内存 | O(limit)，每条许可一个时间戳 | O(1)，两个计数 + 窗口编号 |
| 实现 | 时间戳队列/环形数组 | 三个状态字段 |
| 边界突刺 | 完全消除 | 比固定窗口平滑，但极端窗口边界仍可能短暂超限 |
| 适用 | 精度优先、limit 不大 | 海量 key、内存敏感、可接受近似 |

> 为什么是近似？上一窗的请求如果集中在窗口开头或结尾，按均匀比例折算就会高估或低估。

## 题型契约（已写入 Javadoc）

[`SlidingWindowCounterRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/SlidingWindowCounterRateLimiter.java) 已由你手写实现，[`RateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/RateLimiterTest.java) 中相关测试通过（2/2，且构造与 `permits <= 0` 校验单独检查通过）。契约要点：

- 构造参数：`limit >= 1`、`windowMillis >= 1`、`clockMillis != null`。
- `tryAcquire(permits)`：`permits <= 0` 抛 `IllegalArgumentException`；一次申请多个许可要么全成、要么全不成，失败不改变任何计数。
- 时钟回拨抛 `IllegalStateException`；首次调用时记录当前窗口。
- 窗口换到下一窗时 `previousCount = 旧 currentCount`、`currentCount = 0`；一次跨过多个窗口时 `previousCount` 必须清零，而不是沿用陈旧计数。
- 用 `double` 计算 `estimated = currentCount + previousCount × (1 − elapsedFraction)`，仅当 `estimated + permits <= limit` 时放行（`== limit` 也放行）；比较时不要四舍五入。

**代码走读提示**：当前实现把 `currentWindowIndex / previousCount / currentCount / lastTime` 拆成多个 `AtomicLong`，窗口迁移与「估算 + 增加」不是同一个原子操作；现已用方法级 `synchronized` 保证多步状态转换的原子性并通过并发用例。后续仍建议改为不可变状态快照 + 单个 `AtomicReference` 的 CAS 自旋，以获得更细粒度的无锁并发。

## 边界与易错点

- **跨越多个窗口**：如果请求很久没来，`cur - lastWindow > 1` 时，上一窗是空的，`prevCount` 要清零；只判断「窗口是否变了」不够。
- **时钟回拨**：先检测，再更新状态；否则会把当前窗计数当成上一窗，甚至把计数清零。
- **`windowMillis` 不能为 0**：`elapsed / windowMillis` 与 `floorDiv` 都会出问题；构造时校验。
- **精度**：两个窗口的近似在请求均匀时较好；流量脉冲明显或热点 key 集中时误差会大。需要严格保证时用滑动窗口日志。
- **状态数量**：只需 `windowIndex`、`prevCount`、`curCount`（再加锁/原子）；比日志省内存，适合海量 key 的本地限流。
- **并发**：检查 `estimated + permits`、更新 `curCount`、滚动窗口要在同一个临界区。

## 面试追问

- 滑动窗口计数为什么是近似？什么流量模式下误差大？
- 它和固定窗口相比，如何缓解临界突刺？
- 为什么只需要两格？能否推广到多格？代价是什么？
- `limit` 和 `window` 都很大时，选择日志还是计数？
- 分布式场景中，这个计数器如何在 Redis 中存？跨实例时怎么保证原子性？

## 下一步

[场景 04 · 漏桶：请求排队，按固定速率流出](04-leaky-bucket.md)
