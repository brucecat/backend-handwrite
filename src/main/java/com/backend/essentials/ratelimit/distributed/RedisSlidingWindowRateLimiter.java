package com.backend.essentials.ratelimit.distributed;

import com.backend.essentials.ratelimit.RateLimiter;
import com.backend.essentials.redis.RedisSupport;
import org.redisson.api.RScript;
import org.redisson.client.codec.StringCodec;

import java.util.List;
import java.util.Objects;

/**
 * 手撕题 02-G：基于 Redis 的分布式滑动窗口限流器（滑动窗口日志精确版，多实例共享）。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code key} 为 {@code null} 抛 {@link NullPointerException}，为空白抛
 *       {@link IllegalArgumentException}；{@code limit >= 1}、{@code windowMillis >= 1}，
 *       否则抛 {@link IllegalArgumentException}。</li>
 *   <li>Redis 状态键固定为 {@code RedisSupport.key("sliding-window", key)}，所有状态都放在该键下；
 *       相同 key 的多个 Java 实例（甚至多台应用实例）共享同一个滑动窗口。</li>
 *   <li>语义为任意连续 {@code windowMillis} 毫秒内成功发放的许可总数不超过 {@code limit}；
 *       窗口范围左开右闭 {@code (now - windowMillis, now]}。时间戳等于 {@code now - windowMillis}
 *       的许可视为已过期，必须被淘汰。</li>
 *   <li>{@link #tryAcquire(int)}：{@code permits <= 0} 抛 {@link IllegalArgumentException}；
 *       {@code permits > limit} 返回 false；清除已过期记录后若「当前有效许可数 + permits <= limit」，
 *       则原子记录本次 {@code permits} 个许可并返回 true；否则返回 false，且不得记录任何
 *       本次许可、不得部分记录。</li>
 *   <li>一次申请多个许可必须全有或全无；失败不得改变有效窗口内的许可总数。</li>
 *   <li>线程安全且多实例正确：淘汰过期记录、统计、判断、写入必须在 Redis 端一次原子操作完成
 *       （例如 Lua 脚本 / Redisson {@code RScript}）；不允许在 Java 中先读后写。</li>
 *   <li>时钟必须使用 Redis 服务器时间（毫秒，Lua 中通过 {@code TIME} 获取），保证多实例一致。</li>
 *   <li>空间复杂度 O(limit)：每个成功许可对应一条窗口记录；可以用 Redis ZSET（score 为时间戳），
 *       并为状态键设置合理的过期时间以便空闲清理。</li>
 * </ul>
 *
 * <h2>实现提示</h2>
 * <p>ZSET 方案：用 {@code ZREMRANGEBYSCORE key -inf (now-windowMillis)} 清理过期的 score，
 * 用 {@code ZCARD} 统计有效许可数，满足条件时用唯一成员写入 {@code permits} 条 score=now 的记录；
 * 整个流程放在同一段 Lua 脚本里，保证多线程/多实例并发下不会超发。成员必须唯一
 * （如 "now:随机数:序号"），避免 ZSET 覆盖已有成员导致计数偏小。</p>
 */
public final class RedisSlidingWindowRateLimiter implements RateLimiter {

    /** Redis 中保存滑动窗口记录的最终 Key。 */
    private final String redisKey;

    /** 单个滑动窗口内允许的最大许可数。 */
    private final int limit;

    /** 滑动窗口长度，单位毫秒。 */
    private final long windowMillis;

    /**
     * 滑动窗口 Lua 脚本。
     *
     * <p>KEYS[1]：ZSET 状态键。</p>
     * <p>ARGV[1]：窗口最大许可数 limit。</p>
     * <p>ARGV[2]：窗口长度 windowMillis。</p>
     * <p>ARGV[3]：本次申请的许可数 permits。</p>
     * <p>ARGV[4]：本次请求的唯一标识前缀，用于生成 ZSET member。</p>
     *
     * <p>返回值：</p>
     * <ul>
     *     <li>1：申请成功。</li>
     *     <li>0：申请失败。</li>
     * </ul>
     */
    private static final String LUA_SCRIPT = """
            local zsetKey = KEYS[1]
            local limit = tonumber(ARGV[1])
            local windowMillis = tonumber(ARGV[2])
            local permits = tonumber(ARGV[3])
            local requestId = ARGV[4]
            
            -- 使用 Redis 服务器时间，保证多个应用实例使用同一时钟。
            local time = redis.call('TIME')
            local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
            
            -- 窗口范围是左开右闭：(now - windowMillis, now]。
            -- score <= now - windowMillis 的记录都已经过期，必须删除
            redis.call('ZREMRANGEBYSCORE', zsetKey, '-inf', now - windowMillis)
            
            -- 清理后，ZSET 中剩余的就是当前窗口内的有效许可。
            local currentCount = redis.call('ZCARD', zsetKey)
            
            -- 多许可申请必须全有或全无。
            -- 不足时直接返回，不写入任何本次许可
            if currentCount + permits > limit then
                return 0
            end
            
            -- 满足条件时，一次性写入 permits 条记录。
            -- 每个 member 必须唯一，避免相同 score 导致 ZSET 覆盖。
            for i = 1, permits do
                local member = requestId .. ':' .. i
                redis.call('ZADD', zsetKey, now, member)
            end
            
            -- 设置一个略大于窗口长度的 TTL
            -- 即使后续不再访问, Redis也能自动清理空闲Key， 避免无限堆积
            redis.call('PEXPIRE', zsetKey, windowMillis * 2)
            
            return 1
            """;


    public RedisSlidingWindowRateLimiter(String key, int limit, long windowMillis) {
        // 构造阶段只做本地参数校验，不访问 Redis。
        Objects.requireNonNull(key, "key 不能为 null");
        if (key.isBlank()) {
            throw new IllegalArgumentException("key 不能为空白字符串");
        }
        if (limit < 1) {
            throw new IllegalArgumentException("limit 必须 >= 1");
        }
        if (windowMillis < 1) {
            throw new IllegalArgumentException("windowMillis 必须 >= 1");
        }

        this.redisKey = RedisSupport.key("sliding-window", key);
        this.limit = limit;
        this.windowMillis = windowMillis;
    }

    @Override
    public boolean tryAcquire(int permits) {
        if (permits <= 0) {
            throw new IllegalArgumentException("permits 必须 > 0");
        }

        // 一次申请数量超过窗口上限，永远不可能成功。
        if (permits > limit) {
            return false;
        }

        // 每次请求生成唯一前缀。
        // 同一个请求申请多个许可时，再通过序号 1..permits 区分 member。
        String requestId = java.util.UUID.randomUUID().toString();

        Long result = RedisSupport.execute(redissonClient -> {
            RScript script = redissonClient.getScript(StringCodec.INSTANCE);
            return script.eval(
                    RScript.Mode.READ_WRITE,
                    LUA_SCRIPT,
                    RScript.ReturnType.INTEGER,
                    List.of(redisKey),
                    String.valueOf(limit),
                    String.valueOf(windowMillis),
                    String.valueOf(permits),
                    requestId
            );
        });

        return Long.valueOf(1).equals(result);
    }
}
