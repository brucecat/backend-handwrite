# 场景 02 · 滑动窗口日志：每个许可留一个时间戳

> **一句话**：每个成功发放的许可都记下时间戳；任意时刻淘汰过期时间戳，再比较「日志长度 + 本次申请」是否超过上限。
>
> 所属专题：[限流器](README.md) · 对应实现：[`SlidingWindowRateLimiter`](../../../src/main/java/com/backend/essentials/ratelimit/SlidingWindowRateLimiter.java)（02-B，已手写实现，验收通过 ✓；`tryAcquire` 已加 `synchronized`，并发恰好 100）· 验收：[`RateLimiterTest`](../../../src/test/java/com/backend/essentials/ratelimit/RateLimiterTest.java)

![场景 02 流程图：滑动窗口日志](../../diagrams/ratelimit/rl-02-sliding-log.svg)

## 场景

固定窗口的「边界突刺」来自「窗口一重置，计数就清零」。如果要求**任意连续 1 秒内**最多 3 个请求，就需要真正的滑动窗口。

滑动窗口日志的做法最直接：记录每个成功许可的时间戳。每次请求到达时，先剔除已经滑出窗口的时间戳，再看剩余数量是否还有额度。

## 主流程（对应流程图）

1. 请求到达，读取 `now`；注入时钟必须非递减（检测到回拨抛 `IllegalStateException`）。
2. **先清理**：`while 队首 <= now − window` 弹出。窗口是左开右闭 `(now − window, now]`，恰好落在左端点的许可已经过期。
3. **再比较**：`log.size() + permits <= limit`？
4. **最后记录**：成功则把 `permits` 个 `now` 记入日志并放行；失败则一个都不记。

注意顺序：**先清理 → 再比较 → 最后记录**，这样「本次申请」不会污染本次判断。图的标题说「日志长度 2 ≤ 阈值 2 → 放行；超过则拒绝」，对应的正是第 3 步。

## 契约细节

- `limit >= 1`、`windowMillis >= 1`；非法参数抛 `IllegalArgumentException`；`clockMillis == null` 抛 `NullPointerException`。
- 任意连续 `windowMillis` 毫秒内成功发放的许可总数不超过 `limit`；窗口 `(now − windowMillis, now]`。
- 一次申请多个许可要么全部记入，要么失败且不记录。
- 线程安全；时钟回拨抛 `IllegalStateException`。
- 空间 `O(limit)`；每次判定均摊 `O(1)`（需要淘汰过期许可）。

## 走一遍（测试轨迹，`limit=2, window=1000`）

```text
t=10000  tryAcquire() → 放行，日志 [10000]
t=10001  tryAcquire() → 放行，日志 [10000, 10001]
t=10500  tryAcquire() → 拒绝：窗口 (9500, 10500] 里有 2 个
t=10999  tryAcquire() → 拒绝：窗口 (9999, 10999] 里仍有 2 个
t=11000  tryAcquire() → 放行：窗口 (10000, 11000]，10000 已过期，只剩 10001
t=11001  tryAcquire() → 放行：窗口 (10001, 11001]，10001 已过期
```

测试还验证了多许可：`limit=3, now=0` 时 `tryAcquire(2)` 成功；再 `tryAcquire(2)` 失败且不记录；`tryAcquire(1)` 成功；`now=1000` 时又能申请 `2` 个。

## 边界与易错点

- **左端点算过期**：`t <= now − window` 的许可都应淘汰。如果写成 `<`，`t = now − window` 的许可会多占一个位置，窗口就变成右闭左也闭了。
- **时钟回拨**：契约要求抛 `IllegalStateException`；先检查回拨再淘汰/记录，避免时间倒流导致日志乱序。
- **多许可与失败**：先算 `size + permits`，不够就直接返回 `false`，不要先记录再回滚。
- **内存**：每条许可一个时间戳；`limit` 很大时内存与清理成本上升。如果只需要近似，用[滑动窗口计数](03-sliding-window-counter.md)。
- **并发**：清理、计数、记录三步必须在同一把锁/临界区内；否则两个线程可能同时看到「还有 1 个额度」。
- **不要与滑动窗口计数混淆**：本类对应的是**日志**版（时间戳队列），不是两格计数器估算版。

## 面试追问

- 为什么先清理再判断？反过来会怎样？
- 为什么淘汰条件是 `<= now − window`？窗口为什么定义为左开右闭？
- 一次申请多个许可时，失败会不会留下部分记录？怎么保证？
- 日志版的时间/空间复杂度是多少？`limit` 很大时怎么办？
- 有没有既能精确限制、又不需要 `O(limit)` 内存的办法？（提示：近似计数，见下一篇）

## 下一步

[场景 03 · 滑动窗口计数：用两格计数器估算](03-sliding-window-counter.md)
