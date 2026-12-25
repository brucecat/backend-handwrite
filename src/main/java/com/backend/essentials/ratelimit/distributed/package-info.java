/**
 * 分布式限流场景（Redis 状态 + Kafka 事件旁路）。
 *
 * <h2>架构约定</h2>
 * <ul>
 *   <li><b>Redis 是权威状态</b>：{@link RedisTokenBucketRateLimiter} 与
 *       {@link RedisSlidingWindowRateLimiter} 把限流状态放在 Redis，用 Redis 端原子操作
 *       （Lua 脚本 / Redisson RScript）完成「读状态 → 判定 → 写回」，并用 Redis 服务器时间
 *       作为统一时钟，保证多实例部署下不超发。连接与 key 前缀复用
 *       {@code com.backend.essentials.redis.RedisSupport}。</li>
 *   <li><b>Kafka 是异步旁路</b>：限流判定完成后可通过
 *       {@link KafkaRateLimitEventPublisher} 把 {@link RateLimitEvent} 异步投递到 Kafka，
 *       用于审计、监控、计费或告警。Kafka 不在限流关键路径上：发送失败、超时或积压
 *       不得改变本次放行/拒绝结果，也不要阻塞 {@code tryAcquire}。</li>
 *   <li>两个限流器题型目前为 TODO 骨架，核心实现由你手写；见各自的 Javadoc 契约与
 *       {@code src/test/java/com/backend/essentials/ratelimit/distributed/} 下的验收测试。</li>
 *   <li>分布式测试连接 {@code RedisSupport} 配置的 Redis（默认 {@code 111.228.10.93:6379/15}）；
 *       Redis 不可达时通过 JUnit Assumption 跳过。Kafka 冒烟见
 *       {@code com.backend.essentials.kafka.KafkaSupportDemo}。</li>
 * </ul>
 */
package com.backend.essentials.ratelimit.distributed;
