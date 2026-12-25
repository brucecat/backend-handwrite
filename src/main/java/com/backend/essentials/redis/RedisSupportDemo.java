package com.backend.essentials.redis;

/**
 * Redis 工具类冒烟 Demo：不实现限流算法，仅验证连接、key 命名空间与 Redisson 句柄。
 *
 * <p>运行：
 * <pre>
 * mvn -q -DskipTests test-compile
 * java -cp target/classes com.backend.essentials.redis.RedisSupportDemo
 * </pre>
 * 如需改地址/库/密码，设置环境变量 REDIS_HOST / REDIS_PORT / REDIS_DATABASE / REDIS_PASSWORD。</p>
 */
public final class RedisSupportDemo {

    public static void main(String[] args) {
        System.out.println("Redis target : " + RedisSupport.configSummary());
        System.out.println("ping         : " + RedisSupport.ping());
        System.out.println("sample key   : " + RedisSupport.key("tenant:42", "chat"));
        System.out.println("limiter type : " + RedisSupport.rateLimiter("demo").getClass().getSimpleName());
        RedisSupport.shutdown();
    }
}
