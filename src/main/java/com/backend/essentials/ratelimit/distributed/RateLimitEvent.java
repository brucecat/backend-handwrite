package com.backend.essentials.ratelimit.distributed;

import java.util.Objects;

/**
 * 限流决策事件，供 Kafka 异步审计/监控使用；不参与限流主判定。
 *
 * @param key             限流逻辑 key（例如 {@code tenant:42:chat}）
 * @param algorithm       算法标识（如 {@code token-bucket}、{@code sliding-window}）
 * @param permits         本次申请的许可数，必须 >= 1
 * @param allowed         本次是否放行
 * @param timestampMillis 事件发生时间（毫秒时间戳，>= 0）
 */
public record RateLimitEvent(
        String key,
        String algorithm,
        int permits,
        boolean allowed,
        long timestampMillis) {

    public RateLimitEvent {
        Objects.requireNonNull(key, "key 不能为 null");
        Objects.requireNonNull(algorithm, "algorithm 不能为 null");
        if (key.isBlank()) {
            throw new IllegalArgumentException("key 不能为空");
        }
        if (algorithm.isBlank()) {
            throw new IllegalArgumentException("algorithm 不能为空");
        }
        if (permits < 1) {
            throw new IllegalArgumentException("permits 必须 >= 1");
        }
        if (timestampMillis < 0) {
            throw new IllegalArgumentException("timestampMillis 必须 >= 0");
        }
    }

    /** 序列化为单行 JSON（字段固定，按需转义 key/algorithm）。 */
    public String toJson() {
        return "{\"key\":\"" + escape(key)
                + "\",\"algorithm\":\"" + escape(algorithm)
                + "\",\"permits\":" + permits
                + ",\"allowed\":" + allowed
                + ",\"timestampMillis\":" + timestampMillis + "}";
    }

    private static String escape(String s) {
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
