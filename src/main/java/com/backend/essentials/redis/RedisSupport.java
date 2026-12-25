package com.backend.essentials.redis;

import org.redisson.Redisson;
import org.redisson.api.RBucket;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;

import java.time.Duration;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Redis / Redisson 连接与命名工具。
 *
 * <p>该类只负责建立连接、统一 key 前缀与暴露基础 Redis 对象句柄，<b>不实现任何限流算法</b>。
 * 限流核心逻辑仍由你基于 {@code com.backend.essentials.ratelimit.RateLimiter} 契约自行手撕。</p>
 *
 * <h2>连接配置（不入库任何密码）</h2>
 * <ul>
 *   <li>{@code REDIS_HOST}：默认 {@code 111.228.10.93}（用户提供的远端 Redis）。</li>
 *   <li>{@code REDIS_PORT}：默认 {@code 6379}。</li>
 *   <li>{@code REDIS_DATABASE}：默认 {@code 15}；避开该服务器上已有的 db0 / db9 / db14。</li>
 *   <li>{@code REDIS_PASSWORD}：默认空；若 Redis 启用鉴权，由运行环境注入，不写进代码或仓库。</li>
 *   <li>{@code REDIS_CLIENT_NAME}：默认 {@code backend-handwrite}，便于在 Redis 客户端列表定位。</li>
 * </ul>
 *
 * <p>默认所有 key 使用前缀 {@code backend-handwrite:ratelimit:}，
 * 通过 {@link #key(String...)} 生成，避免和其他项目共用 Redis 时误删或误覆盖。</p>
 */
public final class RedisSupport {

    public static final String DEFAULT_HOST = "111.228.10.93";
    public static final int DEFAULT_PORT = 6379;
    public static final int DEFAULT_DATABASE = 15;
    public static final String KEY_PREFIX = "backend-handwrite:ratelimit";

    private static volatile RedissonClient client;

    private RedisSupport() {
    }

    /** 获取懒加载、线程安全的 Redisson 单例客户端。 */
    public static RedissonClient client() {
        RedissonClient current = client;
        if (current == null || current.isShutdown()) {
            synchronized (RedisSupport.class) {
                current = client;
                if (current == null || current.isShutdown()) {
                    current = Redisson.create(buildConfig());
                    client = current;
                }
            }
        }
        return current;
    }

    /** 构造 Redisson 配置；密码从环境变量读取，未设置时不调用 setPassword。 */
    public static Config buildConfig() {
        String host = env("REDIS_HOST", DEFAULT_HOST);
        int port = envInt("REDIS_PORT", DEFAULT_PORT);
        int database = envInt("REDIS_DATABASE", DEFAULT_DATABASE);
        int connectTimeout = envInt("REDIS_CONNECT_TIMEOUT_MS", 3_000);
        String clientName = env("REDIS_CLIENT_NAME", "backend-handwrite");
        String password = env("REDIS_PASSWORD", "");

        Config config = new Config();
        var server = config.useSingleServer()
                .setAddress("redis://" + host + ":" + port)
                .setDatabase(database)
                .setClientName(clientName)
                .setConnectionPoolSize(16)
                .setConnectionMinimumIdleSize(2)
                .setConnectTimeout(connectTimeout)
                .setTimeout(2_000)
                .setRetryAttempts(2)
                .setRetryDelay(attempt -> Duration.ofMillis(500));
        if (password != null && !password.isBlank()) {
            server.setPassword(password);
        }
        return config;
    }

    /** 生成统一命名空间的 key，例如 {@code backend-handwrite:ratelimit:tenant:42:chat}。 */
    public static String key(String... parts) {
        Objects.requireNonNull(parts, "parts 不能为 null");
        if (parts.length == 0) {
            return KEY_PREFIX;
        }
        StringBuilder sb = new StringBuilder(KEY_PREFIX);
        for (String part : parts) {
            Objects.requireNonNull(part, "key 片段不能为 null");
            if (part.isBlank()) {
                throw new IllegalArgumentException("key 片段不能为空");
            }
            sb.append(':').append(part);
        }
        return sb.toString();
    }

    /** 在共享 RedissonClient 上执行一段 Redis 操作。 */
    public static <T> T execute(Function<RedissonClient, T> action) {
        Objects.requireNonNull(action, "action 不能为 null");
        return action.apply(client());
    }

    /** 在共享 RedissonClient 上执行无返回值的 Redis 操作。 */
    public static void executeVoid(Consumer<RedissonClient> action) {
        Objects.requireNonNull(action, "action 不能为 null");
        action.accept(client());
    }

    /**
     * 获取 Redisson 分布式限流器句柄（仅返回句柄，不设置速率、不替你实现限流算法）。
     *
     * <p>你可以在自己的 {@code RedisRateLimiter} 中调用它，再用
     * {@code setRate(...)} / {@code tryAcquire(...)} 完成具体策略；
     * 或者用 {@link #execute(Function)} 执行自定义 Lua 脚本。</p>
     */
    public static RRateLimiter rateLimiter(String name) {
        return client().getRateLimiter(key(name));
    }

    /** 连通性探测；成功返回 true。 */
    public static boolean ping() {
        RBucket<String> health = client().getBucket(key("_health", "ping"));
        health.set("pong", Duration.ofSeconds(10));
        return "pong".equals(health.get());
    }

    /** 关闭客户端；下次调用 client() 会重新建立。 */
    public static void shutdown() {
        RedissonClient current = client;
        if (current != null && !current.isShutdown()) {
            current.shutdown();
        }
        client = null;
    }

    /** 输出非敏感的连接摘要，便于命令行验证当前指向哪台 Redis。 */
    public static String configSummary() {
        String host = env("REDIS_HOST", DEFAULT_HOST);
        int port = envInt("REDIS_PORT", DEFAULT_PORT);
        int database = envInt("REDIS_DATABASE", DEFAULT_DATABASE);
        return "redis://" + host + ":" + port + "/" + database
                + " (prefix=" + KEY_PREFIX + ")";
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        if (value == null) {
            value = System.getProperty(name);
        }
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static int envInt(String name, int defaultValue) {
        String value = env(name, null);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " 必须是整数，实际为 " + value, e);
        }
    }
}
