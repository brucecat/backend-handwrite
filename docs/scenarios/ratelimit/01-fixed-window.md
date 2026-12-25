# 场景 01 · 固定窗口计数：简单，但卡在窗口边界

> **一句话**：时间轴按固定长度切成窗口，每个窗口独立计数；当前窗口计数到上限就拒绝（429）。
>
> 所属专题：[限流器](README.md) · 对应实现：[`FixedWindowRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/FixedWindowRateLimiter.java)（02-A，已手写实现，验收通过 ✓；`tryAcquire(0/-1)` 已按契约抛 `IllegalArgumentException`）· 验收：[`RateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/RateLimiterTest.java)

![场景 01 流程图：固定窗口计数](../../diagrams/ratelimit/rl-01-fixed-window.svg)

## 场景

例如：每个用户每秒最多 3 次下单请求。最简单直接的做法是：

- 把时间轴切成 1 秒一个的窗口：`[0,1s)`、`[1s,2s)`、`[2s,3s)`……
- 每个窗口一个计数器；窗口内前 3 个请求放行，第 4 个开始返回 429。
- 下一个窗口计数清零，重新开始。

## 主流程（对应流程图）

1. 请求到达，读取 `now`（可注入的 `LongSupplier` 时钟）。
2. 计算窗口编号：`windowIndex = Math.floorDiv(now, windowMillis)`。
3. 如果窗口编号变了：重置 `used = 0`，记录新窗口；否则沿用当前计数。
4. 判断 `used + permits ≤ limit`：满足则 `used += permits` 放行；不满足则拒绝，**不扣额度**（不允许一次申请多个许可时部分消耗）。
5. 全程互斥，保证「判断 + 扣减」是原子的。

## 契约细节

- `windowMillis >= 1`、`limit >= 1`；非法构造参数抛 `IllegalArgumentException`，`clockMillis == null` 抛 `NullPointerException`。
- 窗口按时间轴整除划分（`floorDiv`），不是「第一次请求开始计时」。
- 一次申请多个许可要么全部成功并扣减，要么失败且不扣减；已用额度不会因为失败回退。
- 线程安全。
- 固定窗口的契约**没有**要求检测时钟回拨（只按窗口编号切分）。

## 走一遍

### 图中的例子：`window = 1s, limit = 3`

```text
窗口 0s~1s：count 0 → 1 → 2 → 3；第 4 个 → HTTP 429
窗口 1s~2s：计数重置，重新从 0 开始
```

### 测试中的例子：`limit = 2, window = 1000`

```text
now = 1000（窗口 1）：放行 2 个
now = 1999（还在窗口 1）：第 3 个被拒
now = 2000（窗口 2）：又能放 2 个
```

多许可：`limit=5, now=0` 时 `tryAcquire(3)` 成功；再 `tryAcquire(3)` 失败，但剩下 2 个额度仍然可用。

## 边界与易错点

- **窗口边界突刺**：这是固定窗口的固有缺陷。`0.9s` 在窗口 0 放行 3 个，`1.1s` 进入新窗口又放行 3 个 → 0.2 秒内通过了 6 个，实际速率达到配置的 2 倍。要消除这个问题，用[滑动窗口日志](02-sliding-window-log.md) 或[滑动窗口计数](03-sliding-window-counter.md)。
- **`floorDiv` 而非 `/`**：契约明确按时间轴整除；负数时间（如果注入）用 `floorDiv` 才能保持一致的分窗语义。
- **`permits` 校验**：`permits <= 0` 抛 `IllegalArgumentException`，不要静默返回 `true`。
- **并发**：`windowIndex` 判断与 `used` 更新必须在同一个临界区；否则两个线程可能都看到额度足够，造成超发。
- **多许可失败**：先判断剩余额度是否足够，再一次性扣减；不要先扣再回滚（中断/异常时容易出错）。
- **与漏桶/令牌桶区别**：固定窗口只是计数，不做排队也不平滑；瞬时突发可能正好卡在两个窗口边界。

## 面试追问

- 固定窗口为什么会「临界突刺」？怎么解决？代价是什么？
- 窗口怎么对齐？`floorDiv` 与从第一次请求开始计时有什么区别？
- 令牌桶的 `capacity` 与固定窗口的 `limit` 哪个更适合控制突发？
- 分布式场景（多实例）怎么实现固定窗口计数？Redis `INCR` + `EXPIRE` 的原子性/过期问题怎么处理？

## 下一步

[场景 02 · 滑动窗口日志](02-sliding-window-log.md)
