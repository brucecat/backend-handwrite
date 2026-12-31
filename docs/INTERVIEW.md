# 面试口头追问与手撕复盘

> 写完代码只完成了一半。把 Javadoc 契约、代码结构、复杂度和边界用 3 分钟讲清楚，面试官才会相信你“会写”，而不是“背过”。

## 使用方法

1. **自测计时**：不看 README 的核心考点，只打开题目类的 Javadoc，计时 25–45 分钟写完并跑过对应测试。
2. **口述复盘**：合上代码，按下面每题的问题自问自答；答不上的回到源码/测试再补一遍。
3. **检查边界**：至少手动写过一个反例/并发测试，不能只靠现有测试变绿。
4. **二刷**：隔 3 天再在空白文件里重写一遍，目标是不看 API 也能 20 分钟内写完关键结构。

## 各专题追问

### 01 一致性哈希 · `ConsistentHash`

> 场景与流程图：[一致性哈希场景手册](scenarios/consistenthash/README.md)（key 亲和 / 迁移 / 加权 / 倾斜诊断 / 动态换环）

- 用一句话说清：为什么普通取模 `hash % N` 在节点变化时会大量迁移，而一致性哈希只影响相邻区间？
- 虚拟节点解决什么问题？虚拟节点越多，分布越均匀，但代价是什么？
- 如何用 `TreeMap<Long, ...>` 实现顺时针查询与回绕？哈希碰撞怎么办？
- 删除一个物理节点时如何清理它的所有虚拟节点？节点重复添加怎么保持幂等？
- **复杂度**：`addNode` / `removeNode` O(V log(N·V))，`locate` O(log(N·V))，N 物理节点、V 虚拟节点数。
- **常见追问**：节点权重不同怎么处理？一致性哈希适合什么场景（缓存、分片、负载均衡）？和 Raft 分片/范围分片有何不同？
- **加权实战（见 README 扩展实现）**：权重如何映射为虚拟节点数（`虚拟节点数 = 权重 × factor`）？为什么 FNV-1a 对 `A#i` / `B#i` 这类相似命名会产生系统性倾斜，而 Murmur3 不会？哈希函数的雪崩性和虚拟节点数量，哪个对比例精度影响更大？
- **稳定控制**：如何用一个 P 控制器（`权重 += Kp × (目标 − 实测)`）把运行时偏差收敛？为什么需要限幅和死区？生产环境为什么要把环做成不可变快照 + `AtomicReference` 整体替换，而不是原地修改？

### 02 限流器 · `RateLimiter`

> 场景与流程图：[限流器场景手册](scenarios/ratelimit/README.md)（固定窗口 / 滑动日志 / 滑动计数 / 漏桶 / 令牌桶 / 选型）

> 分布式扩展：[场景 07 · Redis 分布式限流](scenarios/ratelimit/07-redis-distributed.md) 与 [`RedisSupport`](../src/main/java/com/backend/essentials/redis/RedisSupport.java)（只给工具类，算法实现仍由你手撕）。

> 分布式限流实战：02-F [`RedisTokenBucketRateLimiter`](../src/main/java/com/backend/essentials/ratelimit/distributed/RedisTokenBucketRateLimiter.java) 已完成（5/5 通过，Lua + `RScript` 原子操作 + Redis TIME）；02-G [`RedisSlidingWindowRateLimiter`](../src/main/java/com/backend/essentials/ratelimit/distributed/RedisSlidingWindowRateLimiter.java) 已完成（6/6 通过，ZSET 滑动窗口日志 + Lua 原子脚本 + Redis TIME）；配套 [`KafkaSupport`](../src/main/java/com/backend/essentials/kafka/KafkaSupport.java) 与 [`KafkaRateLimitEventPublisher`](../src/main/java/com/backend/essentials/ratelimit/distributed/KafkaRateLimitEventPublisher.java)。

- 固定窗口的临界突刺问题是什么？滑动窗口日志如何消除？代价是什么？
- 滑动窗口为什么淘汰 `<= now - window` 的时间戳？多许可申请失败能不能扣部分额度？
- 滑动窗口计数为什么只需要两格计数器？`estimated = curCount + prevCount × 重叠比例` 的假设是什么？为什么跨过多个空窗口后 `prevCount` 必须清零？
- 水位版漏桶和令牌桶的状态与更新顺序有什么不同？为什么漏桶初始水位是 0、令牌桶初始令牌是满的？
- 令牌桶初始为什么是满的？令牌补充如何保留不足一个间隔的余数？容量与速率分别控制什么？
- 如果请求很多导致日志队列无限长怎么办？令牌桶的容量需要和业务峰值如何匹配？
- **复杂度**：五种实现每次申请均摊 O(1)；滑动窗口日志空间 O(limit)，固定窗口、滑动窗口计数、漏桶和令牌桶空间 O(1)。
- **并发**：线程安全如何实现？生产中如何用 `System.nanoTime()` 而非墙上时钟？如果多机部署，内存限流有什么问题？
- **常见追问**：漏桶 vs 令牌桶；固定窗口计数 vs 滑动窗口计数；Redis + Lua 分布式限流的设计要点（原子性、key TTL、时钟）。
- **分布式令牌桶（02-F）**：Redis 状态怎么存？补令牌 + 判断 + 扣减为什么必须在一个 Lua/RScript 里原子完成？不足一个 `refillIntervalMillis` 的余数时间怎么保留？为什么必须用 Redis TIME 而不是各实例本地时钟？`permits > capacity` 和 `permits <= 0` 分别怎么处理？
- **分布式滑动窗口（02-G）**：用 ZSET 做滑动窗口日志，score 和 member 分别存什么？`ZREMRANGEBYSCORE` 的清理边界为什么是 `<= now - windowMillis`？一次申请多个许可如何保证全有或全无？为什么 member 不能只用时间戳？
- **Kafka 旁路**：Redis 负责正确性、Kafka 负责异步审计，为什么 Kafka 不能放在限流关键路径上？`KafkaSupport.sendAsync` 的失败/积压对 `tryAcquire` 应无影响；`KafkaSupport` 的 Producer 为什么可共享而复用 Consumer 必须每次新建？

### 03 自研线程池 · `SimpleThreadPool`

- 任务提交的三条路径：core → 有界队列 → max，为什么不是先扩容再入队？如果队列无界会怎样？
- 工作线程怎么取任务？core 线程与非 core 线程空闲等待方式有什么不同？如何回落到 core？
- 任务抛 `RuntimeException`/`Error` 时怎么防止 worker 退出？`completedTaskCount` 怎么定义？
- `shutdown()` 后为什么队列里已接受的任务还要执行？`shutdownNow()` 返回什么，为什么？中断不响应任务的后果是什么？
- 你用了什么锁/条件变量？持锁期间执行任务会有什么后果？
- **常见追问**：线程池参数如何估算（CPU 密集 vs I/O 密集）？拒绝策略如何选？如何做动态扩缩容与监控？为什么阿里规约不推荐 `Executors.newFixedThreadPool`？

### 04 LRU Cache · `LruCache`

> 场景与流程图：[LRU 场景手册](scenarios/cache/README.md)（基础 LRU + 带过期时间的 LRU）

- 为什么使用双向链表而不是单链表？虚拟头尾节点有什么好处？
- `get` 命中、`put` 已存在 key、`put` 新 key 满容量分别怎么处理？最多需要改几次指针？
- **复杂度**：时间 O(1)，空间 O(capacity)。
- **常见追问**：如何做到线程安全？分段锁能完全保证 LRU 语义吗？Redis 的近似 LRU 为什么采样而不是维护完整链表？

### 05 LFU Cache · `LfuCache`

- 为什么需要“频次 + 最近使用”两个维度？同频淘汰谁？`minFreq` 如何维护？
- 按频次分组 + 每组一条双向链表的结构是什么？get/put 各需要哪些 O(1) 操作？put 已存在 key 时频次是否要加？
- **复杂度**：时间 O(1)，空间 O(capacity)。
- **常见追问**：访问频次溢出怎么办？LFU 对突发新热点不友好如何改进？为什么说 LFU 实现比 LRU 更容易出 bug？

### 06 布隆过滤器 · `BloomFilter`

- 为什么布隆过滤器没有假阴性、只有假阳性？位数组大小 m 与哈希个数 k 怎么算？
- 双重哈希为什么能生成 k 个位置？h2 为偶数/0 会怎样？用 `long[]` 如何定位位？
- 为什么支持删除会破坏标准布隆过滤器？Counting Bloom Filter 怎么解决？
- **并发**：多个线程同时 `add` 的不同位如何避免丢更新？同步整个方法可以但吞吐如何优化？
- **常见追问**：布隆过滤器用于缓存穿透、URL 去重、推荐过滤时怎么配合 Redis/本地缓存？如何估算误判率？

### 07 Snowflake · `SnowflakeIdGenerator`

- 画出 64 位布局，41 位相对时间戳能用多少年？12 位序列每毫秒最多多少 ID？
- 同毫秒序列用尽怎么办？自旋等待有什么 CPU 风险？时钟回拨为什么危险？
- 位运算与 epoch 处理，`sequence` 自增如何保证原子性和可见性？
- **常见追问**：workerId 如何分配与回收？时钟回拨可不可以等待/抛错/切备用位？如何保证严格全局递增？为什么不用 UUID？

### 08 有界阻塞队列 · `BoundedBlockingQueue`

- 为什么需要 `notEmpty` 和 `notFull` 两个 Condition？只用一个 Condition 会怎样？
- 为什么等待条件要用 `while` 而不是 `if`？带超时等待如何计算剩余时间？
- 阻塞等待被中断时锁如何释放？异常抛出后中断标志是什么状态？
- `shutdown` 后为什么入队拒绝但出队仍可消费剩余元素？`offer(timeout)` 超时返回什么？
- **常见追问**：生产者-消费者什么情况下死锁？公平锁和非公平锁区别？如何保证高吞吐与低延迟？

### 09 平滑加权轮询 · `SmoothWeightedRoundRobin`

- 普通加权轮询（5 个 A 再 1 个 B）有什么问题？Nginx 平滑算法为什么序列是 `A,A,B,A,C,A,A`？
- 每轮 `current += weight`，选中最大者后 `current -= total` 的数学含义？
- 节点权重相同怎么保证插入顺序？删除节点后 total 怎么变？并发下怎么保证分布严格？
- **常见追问**：最少连接、响应时间加权、一致性哈希在选择负载均衡算法时各自适合什么场景？

## 自评表

每完成一题填写：

| 题目 | 独立完成时间 | 一次通过测试 | 能讲清复杂度 | 能答出 2 个追问 | 手动补边界测试 | 隔 3 天重写 |
| --- | --- | --- | --- | --- | --- | --- |
| 01 一致性哈希 | 已完成（6/6 通过） | 是 | 是 | 是 | 加权/倾斜诊断已补 | 待二刷 |
| 02-A 固定窗口 | 已完成（CAS 快照） | 是（参数校验已修：`permits <= 0` 抛 IAE） | 是 | 待自测 | 已补参数校验 | 待二刷 |
| 02-B 滑动窗口 | 已完成（时间戳队列 + 同步） | 是（`tryAcquire` 加 `synchronized` 后并发恰好 100） | 是 | 待自测 | 已补并发原子性 | 待二刷 |
| 02-C 令牌桶 | 已完成（CAS 自旋） | 是（2/2 + 参数校验已修） | 是 | 待自测 | 已补 `permits <= 0` 抛 IAE | 待二刷 |
| 02-D 漏桶（水位版） | 已完成（不可变快照） | 是（2/2 + 校验） | 是 | 待自测 | 可补 | 待二刷 |
| 02-E 滑动窗口计数 | 已完成（两格计数 + 同步） | 是（2/2 + 校验） | 是 | 待自测 | 已补并发原子性 | 待二刷 |
| 02-F 分布式令牌桶（Redis） | 已完成（5/5 通过） | 是（Lua 脚本三处修正后验收全绿） | 是 | 待自测 | 已补 Lua 原子扣减 | 待二刷 |
| 02-G 分布式滑动窗口（Redis） | 已完成（6/6 通过） | 是（ZSET 日志 + Lua 原子脚本 + Redis TIME） | 是 | 待自测 | member 唯一、全有或全无、TTL 空闲清理 | 待二刷 |
| 03 线程池 | | | | | | |
| 04 LRU | | | | | | |
| 05 LFU | | | | | | |
| 06 布隆过滤器 | | | | | | |
| 07 Snowflake | | | | | | |
| 08 阻塞队列 | | | | | | |
| 09 平滑加权轮询 | | | | | | |

## 面试表述模板

```text
这道题我分三层实现：
1. 数据结构：选什么结构、为什么能到目标复杂度；
2. 核心流程：get/put/acquire/execute 的关键步骤；
3. 并发与边界：锁、条件变量、参数校验、异常/回滚/关闭语义。

复杂度是……；主要边界有……；如果上生产还需要考虑……
```

> 规则：自己实现并讲清楚才是你的；README/测试可以看，但不要把仓库改成堆满参考答案的仓库。手撕题的长期价值在于你能在无提示环境下重新推导出来。
