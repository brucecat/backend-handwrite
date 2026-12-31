package com.backend.essentials.ratelimit.distributed;

import com.backend.essentials.ratelimit.RateLimiter;
import com.backend.essentials.redis.RedisSupport;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

import java.util.List;
import java.util.Objects;

/**
 * 手撕题 02-F：基于 Redis 的分布式令牌桶限流器（多实例共享同一份状态）。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code key} 为 {@code null} 抛 {@link NullPointerException}，为空白抛
 *       {@link IllegalArgumentException}；{@code capacity >= 1}、{@code refillIntervalMillis >= 1}，
 *       否则抛 {@link IllegalArgumentException}。</li>
 *   <li>Redis 状态键固定为 {@code RedisSupport.key("token-bucket", key)}，所有状态都放在该键下；
 *       相同 key 的多个 Java 实例（甚至多台应用实例）共享同一份桶状态。</li>
 *   <li>桶按满桶初始化：首次使用该 key 时持有 {@code capacity} 个令牌。</li>
 *   <li>每经过一个完整的 {@code refillIntervalMillis} 补充 1 个令牌，但不超过容量；
 *       不足一个间隔的剩余时间必须保留到下一次，不能直接丢弃（与本地令牌桶语义一致）。</li>
 *   <li>{@link #tryAcquire(int)}：{@code permits <= 0} 抛 {@link IllegalArgumentException}；
 *       {@code permits > capacity} 返回 false；令牌足够时原子扣除 {@code permits} 并返回 true，
 *       不足时返回 false 且不扣除任何令牌（本次已补充的令牌/时间状态可以更新）。</li>
 *   <li>一次申请多个许可必须全有或全无，失败时不得部分扣除。</li>
 *   <li>线程安全且多实例正确：读取状态、补充令牌、判断、扣减必须由 Redis 端一次原子操作完成
 *       （例如 Lua 脚本 / Redisson {@code RScript}）；不允许在 Java 中先读后写。</li>
 *   <li>时钟必须使用 Redis 服务器时间（毫秒，Lua 中通过 {@code TIME} 获取），保证多实例看到同一时钟。</li>
 * </ul>
 *
 * <h2>实现提示</h2>
 * <p>可通过 {@code RedisSupport.execute(client -> client.getScript().eval(...))} 执行 Lua 脚本，
 * 脚本内对状态键读写并返回是否放行；Lua 脚本要用 {@code EVAL/EVALSHA} 或 Redisson 封装，
 * 确保「补令牌 + 判断 + 扣减」原子执行。构造参数校验失败要在不访问 Redis 的情况下先抛异常。</p>
 */
public final class RedisTokenBucketRateLimiter implements RateLimiter {

    /**
     * 令牌桶 Lua 脚本。
     *
     * <p>KEYS[1]：Redis 状态键。</p>
     * <p>ARGV[1]：桶容量 capacity。</p>
     * <p>ARGV[2]：补充一个令牌所需的毫秒数 refillIntervalMillis。</p>
     * <p>ARGV[3]：本次申请的令牌数 permits。</p>
     *
     * <p>返回值：</p>
     * <ul>
     *     <li>1：申请成功。</li>
     *     <li>0：申请失败。</li>
     * </ul>
     */
    private static final String LUA_SCRIPT = """
                local stateKey = KEYS[1]
                local capacity = tonumber(ARGV[1])
                local refillIntervalMillis = tonumber(ARGV[2])
                local permits = tonumber(ARGV[3])
            
                -- 使用 Redis 服务器时钟，避免多个应用实例本地时钟不一致。
                local time = redis.call('TIME')
                local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
            
                -- 读取桶状态。首次访问时，桶按满桶初始化
                local state = redis.call('HMGET', stateKey, 'tokens', 'lastRefill')
                local tokens = tonumber(state[1])
                local lastRefill = tonumber(state[2])
            
                if tokens == nil then
                    tokens = capacity
                    lastRefill = now
                end
            
                -- 只补充完整间隔对应的令牌
                -- lastRefill 只向前推进完整间隔，不足一个间隔的时间保留到下一次。
                local elapsedMillis = now - lastRefill
                local refillCount = math.floor(elapsedMillis / refillIntervalMillis)
            
                if refillCount > 0 then
                    tokens = math.min(capacity, tokens + refillCount)
                    lastRefill = lastRefill + refillCount * refillIntervalMillis
                end
            
            
                -- 多许可申请必须全有或全无。
                -- 令牌不足时不扣减，但已经补充的令牌和推进后的时间可以写回。
                if tokens < permits then
                    redis.call('HSET', stateKey,
                        'tokens', tokens,
                        'lastRefill', lastRefill)
                    return 0
                end
            
                -- 令牌足够，一次性扣除 permits。
                redis.call('HSET', stateKey,
                    'tokens', tokens - permits,
                    'lastRefill', lastRefill)
                return 1
            """;

    /**
     * Redis 中保存令牌桶状态的最终 Key，由 RedisSupport 统一生成前缀。
     */
    private final String redisKey;

    /**
     * 令牌桶最大容量，即允许的最大突发请求数。
     */
    private final int capacity;

    /**
     * 每补充一个令牌所需的时间间隔，单位毫秒；不足一个间隔的剩余时间保留到下一次。
     */
    private final long refillIntervalMillis;


    public RedisTokenBucketRateLimiter(String redisKey, int capacity, long refillIntervalMillis) {
        // 构造阶段先校验参数，不访问 Redis。
        Objects.requireNonNull(redisKey, "key 不能为 null");
        if (redisKey.isBlank()) {
            throw new IllegalArgumentException("key 不能为空白字符串");
        }
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity 必须 >= 1");
        }
        if (refillIntervalMillis < 1) {
            throw new IllegalArgumentException("refillIntervalMillis 必须 >= 1");
        }

        this.redisKey = redisKey;
        this.capacity = capacity;
        this.refillIntervalMillis = refillIntervalMillis;
    }

    @Override
    public boolean tryAcquire(int permits) {
        if (permits <= 0) {
            throw new IllegalArgumentException("permits 必须 > 0");
        }

        // 申请数量超过桶容量时，永远不可能成功。
        if (permits > capacity) {
            return false;
        }

        // RedisSupport.execute 会传入共享的 RedissonClient。
        // 这里通过 RScript 执行 Lua，保证补令牌、判断、扣减和写回原子完成。
        Long result = RedisSupport.execute(redissonClient -> {
            RScript script = redissonClient.getScript(StringCodec.INSTANCE);
            return script.eval(
                    RScript.Mode.READ_WRITE,
                    LUA_SCRIPT,
                    RScript.ReturnType.INTEGER,
                    List.of(RedisSupport.key("token-bucket", redisKey)),
                    String.valueOf(capacity),
                    String.valueOf(refillIntervalMillis),
                    String.valueOf(permits)
            );
        });
        // Lua 返回 1 表示成功，返回 0 表示失败。
        return Long.valueOf(1L).equals(result);
    }
}
