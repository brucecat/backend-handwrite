package com.backend.essentials.ratelimit.distributed;

import com.backend.essentials.kafka.KafkaSupport;
import org.apache.kafka.clients.producer.RecordMetadata;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 将 {@link RateLimitEvent} 异步发布到 Kafka 的旁路工具类（非核心限流算法）。
 *
 * <p><b>定位：</b>Redis 负责限流正确性；Kafka 负责审计/监控等异步旁路。调用方在
 * {@code tryAcquire} 返回后触发本发布器即可，<b>不要</b>在限流判断内阻塞等待 future，
 * 也不要让 Kafka 的失败改变放行结果（例如 attach {@code whenComplete} 记录指标即可）。</p>
 *
 * <p>默认 topic 为 {@link #DEFAULT_TOPIC}；首次使用前可调用 {@code KafkaSupport.ensureTopic}
 * 创建 topic，或使用已存在的 topic。消息 key 为事件中的限流逻辑 key，value 为
 * {@link RateLimitEvent#toJson()}。</p>
 */
public final class KafkaRateLimitEventPublisher {

    public static final String DEFAULT_TOPIC = "backend-handwrite-ratelimit-events";

    private final String topic;

    public KafkaRateLimitEventPublisher() {
        this(DEFAULT_TOPIC);
    }

    public KafkaRateLimitEventPublisher(String topic) {
        Objects.requireNonNull(topic, "topic 不能为 null");
        if (topic.isBlank()) {
            throw new IllegalArgumentException("topic 不能为空");
        }
        this.topic = topic;
    }

    public String topic() {
        return topic;
    }

    /**
     * 异步发送一条限流决策事件；返回的 future 可用于测试或指标回调，
     * 限流热路径不要阻塞等待它完成。
     */
    public CompletableFuture<RecordMetadata> publish(RateLimitEvent event) {
        Objects.requireNonNull(event, "event 不能为 null");
        return KafkaSupport.sendAsync(topic, event.key(), event.toJson());
    }
}
