package com.backend.essentials.kafka;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Kafka 连接与基础操作封装（基础设施工具类，不含限流算法实现）。
 *
 * <p>与 {@code RedisSupport} 对齐：默认连接同一台服务器 {@code 111.228.10.93:9092}，
 * 所有配置通过环境变量（或 JVM 同名系统属性）覆盖，不在代码/仓库中保存任何凭据。</p>
 *
 * <h2>配置</h2>
 * <ul>
 *   <li>{@code KAFKA_BOOTSTRAP_SERVERS}：默认 {@code 111.228.10.93:9092}。</li>
 *   <li>{@code KAFKA_CLIENT_ID}：默认 {@code backend-handwrite}。</li>
 *   <li>{@code KAFKA_GROUP_ID}：默认 {@code backend-handwrite-group}（未显式传 groupId 时使用）。</li>
 *   <li>{@code KAFKA_AUTO_OFFSET_RESET}：默认 {@code earliest}。</li>
 *   <li>{@code KAFKA_SECURITY_PROTOCOL}：默认 {@code PLAINTEXT}；如需 SASL，可再设
 *       {@code KAFKA_SASL_MECHANISM} 与 {@code KAFKA_SASL_JAAS_CONFIG}。</li>
 *   <li>{@code KAFKA_REQUEST_TIMEOUT_MS}（默认 5000）、{@code KAFKA_DELIVERY_TIMEOUT_MS}（默认 15000）、
 *       {@code KAFKA_SEND_TIMEOUT_MS}（默认 15000）、{@code KAFKA_ADMIN_TIMEOUT_MS}（默认 5000）。</li>
 * </ul>
 *
 * <h2>线程与生命周期</h2>
 * <ul>
 *   <li>{@link #producer()} 与 {@link #admin()} 是进程级共享实例，懒加载、线程安全；
 *       {@link #shutdown()} 关闭并清空，下次调用重新创建。</li>
 *   <li>{@link KafkaConsumer} 不是线程安全的：{@link #newConsumer(String)} 每次返回独立实例，调用方负责关闭；
 *       {@link #poll(String, String, Duration, int)} 内部创建并自动关闭。</li>
 * </ul>
 */
public final class KafkaSupport {

    public static final String DEFAULT_BOOTSTRAP_SERVERS = "111.228.10.93:9092";
    public static final String DEFAULT_CLIENT_ID = "backend-handwrite";
    public static final String DEFAULT_GROUP_ID = "backend-handwrite-group";
    public static final String DEFAULT_AUTO_OFFSET_RESET = "earliest";
    public static final String DEFAULT_SECURITY_PROTOCOL = "PLAINTEXT";

    private static volatile KafkaProducer<String, String> producer;
    private static volatile AdminClient admin;

    private KafkaSupport() {
    }

    /** 当前生效的连接摘要（不含任何凭据）。 */
    public static String configSummary() {
        return "kafka://" + bootstrapServers() + " (clientId=" + clientId()
                + ", group=" + defaultGroupId() + ", security=" + securityProtocol() + ")";
    }

    // ------------------------------------------------------------------
    // 配置
    // ------------------------------------------------------------------

    /** Producer 配置：幂等 + acks=all，失败重试受 delivery.timeout.ms 约束。 */
    public static Properties producerProperties() {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers());
        props.put(ProducerConfig.CLIENT_ID_CONFIG, clientId() + "-producer");
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.ACKS_CONFIG, "all");
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, "true");
        props.put(ProducerConfig.RETRIES_CONFIG, Integer.MAX_VALUE);
        props.put(ProducerConfig.LINGER_MS_CONFIG, 0);
        props.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, requestTimeoutMs());
        props.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, Math.max(deliveryTimeoutMs(), requestTimeoutMs() + 1));
        props.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, requestTimeoutMs());
        applySecurity(props);
        return props;
    }

    /** Consumer 配置（key/value 为 String，关闭自动提交，首次消费从 auto.offset.reset 开始）。 */
    public static Properties consumerProperties(String groupId) {
        String gid = isBlank(groupId) ? defaultGroupId() : groupId;
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers());
        props.put(ConsumerConfig.CLIENT_ID_CONFIG, clientId() + "-consumer-" + gid);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, gid);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, env("KAFKA_AUTO_OFFSET_RESET", DEFAULT_AUTO_OFFSET_RESET));
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        props.put(ConsumerConfig.ALLOW_AUTO_CREATE_TOPICS_CONFIG, "false");
        props.put(ConsumerConfig.REQUEST_TIMEOUT_MS_CONFIG, requestTimeoutMs());
        applySecurity(props);
        return props;
    }

    /** AdminClient 配置。 */
    public static Properties adminProperties() {
        Properties props = new Properties();
        props.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers());
        props.put(AdminClientConfig.CLIENT_ID_CONFIG, clientId() + "-admin");
        int request = Math.max(1000, adminTimeoutMs() - 1000);
        props.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, request);
        props.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, adminTimeoutMs());
        applySecurity(props);
        return props;
    }

    private static void applySecurity(Properties props) {
        String protocol = securityProtocol();
        if (!isBlank(protocol)) {
            props.put("security.protocol", protocol);
        }
        String mechanism = env("KAFKA_SASL_MECHANISM", "");
        if (!isBlank(mechanism)) {
            props.put("sasl.mechanism", mechanism);
        }
        String jaas = env("KAFKA_SASL_JAAS_CONFIG", "");
        if (!isBlank(jaas)) {
            props.put("sasl.jaas.config", jaas);
        }
    }

    // ------------------------------------------------------------------
    // 共享客户端
    // ------------------------------------------------------------------

    /** 进程级共享 Producer（线程安全，懒加载）。 */
    public static KafkaProducer<String, String> producer() {
        KafkaProducer<String, String> current = producer;
        if (current == null) {
            synchronized (KafkaSupport.class) {
                current = producer;
                if (current == null) {
                    current = new KafkaProducer<>(producerProperties());
                    producer = current;
                }
            }
        }
        return current;
    }

    /** 进程级共享 AdminClient（线程安全，懒加载）。 */
    public static AdminClient admin() {
        AdminClient current = admin;
        if (current == null) {
            synchronized (KafkaSupport.class) {
                current = admin;
                if (current == null) {
                    current = AdminClient.create(adminProperties());
                    admin = current;
                }
            }
        }
        return current;
    }

    /** 新建独立 Consumer；KafkaConsumer 非线程安全，调用方负责 close()。 */
    public static KafkaConsumer<String, String> newConsumer(String groupId) {
        return new KafkaConsumer<>(consumerProperties(groupId));
    }

    // ------------------------------------------------------------------
    // 常用操作
    // ------------------------------------------------------------------

    /** 同步发送一条消息，返回 broker 确认的元数据（partition / offset）。 */
    public static RecordMetadata send(String topic, String key, String value) {
        requireTopic(topic);
        Objects.requireNonNull(value, "value 不能为 null");
        try {
            return producer().send(new ProducerRecord<>(topic, key, value))
                    .get(sendTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("发送 Kafka 消息被中断: topic=" + topic, e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("发送 Kafka 消息失败: topic=" + topic, e);
        }
    }

    /** 异步发送一条消息；回调失败会以该异常的 completedExceptionally 反映在返回的 future 中。 */
    public static CompletableFuture<RecordMetadata> sendAsync(String topic, String key, String value) {
        requireTopic(topic);
        Objects.requireNonNull(value, "value 不能为 null");
        CompletableFuture<RecordMetadata> future = new CompletableFuture<>();
        try {
            producer().send(new ProducerRecord<>(topic, key, value), (metadata, error) -> {
                if (error != null) {
                    future.completeExceptionally(error);
                } else {
                    future.complete(metadata);
                }
            });
        } catch (RuntimeException e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /**
     * 从指定 topic 拉取最多 {@code maxRecords} 条消息（内部创建并关闭 Consumer，不提交 offset）。
     * 若需要持续消费/手动提交/重新定位，请用 {@link #newConsumer(String)} 自行控制。
     */
    public static List<ConsumerRecord<String, String>> poll(
            String topic, String groupId, Duration timeout, int maxRecords) {
        requireTopic(topic);
        Objects.requireNonNull(timeout, "timeout 不能为 null");
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("timeout 必须 > 0");
        }
        if (maxRecords < 1) {
            throw new IllegalArgumentException("maxRecords 必须 >= 1");
        }
        List<ConsumerRecord<String, String>> collected = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = newConsumer(groupId)) {
            consumer.subscribe(List.of(topic));
            long deadline = System.nanoTime() + timeout.toNanos();
            while (collected.size() < maxRecords) {
                long remainingNanos = deadline - System.nanoTime();
                if (remainingNanos <= 0) {
                    break;
                }
                long pollMs = Math.max(1, Math.min(500, TimeUnit.NANOSECONDS.toMillis(remainingNanos)));
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(pollMs));
                for (ConsumerRecord<String, String> record : records) {
                    collected.add(record);
                    if (collected.size() >= maxRecords) {
                        break;
                    }
                }
                if (!records.isEmpty()) {
                    // 已拿到至少一条，再短暂等待后续记录即可；不拖满整个 timeout。
                    // 仅当尚未达到 maxRecords 时继续下一轮（由 deadline 控制总时长）。
                }
            }
        }
        return collected;
    }

    /** 列出集群 topic（不含内部 topic）。 */
    public static Set<String> listTopics() {
        try {
            return admin().listTopics().names().get(adminTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("查询 Kafka topic 被中断", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("查询 Kafka topic 失败", e);
        }
    }

    /** 若 topic 不存在则创建；已存在则直接返回（并发创建触发 TopicExistsException 视为成功）。 */
    public static void ensureTopic(String topic, int partitions, short replicationFactor) {
        requireTopic(topic);
        if (partitions < 1) {
            throw new IllegalArgumentException("partitions 必须 >= 1");
        }
        if (replicationFactor < 1) {
            throw new IllegalArgumentException("replicationFactor 必须 >= 1");
        }
        if (listTopics().contains(topic)) {
            return;
        }
        try {
            admin().createTopics(List.of(new NewTopic(topic, partitions, replicationFactor)))
                    .all().get(adminTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof TopicExistsException) {
                return;
            }
            throw new IllegalStateException("创建 Kafka topic 失败: " + topic, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("创建 Kafka topic 被中断: " + topic, e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("创建 Kafka topic 超时: " + topic, e);
        }
    }

    /** 删除 topic（用于清理测试/演示临时 topic）；删除不存在的 topic 会被忽略。 */
    public static void deleteTopic(String topic) {
        requireTopic(topic);
        try {
            admin().deleteTopics(List.of(topic)).all().get(adminTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof org.apache.kafka.common.errors.UnknownTopicOrPartitionException) {
                return;
            }
            throw new IllegalStateException("删除 Kafka topic 失败: " + topic, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("删除 Kafka topic 被中断: " + topic, e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("删除 Kafka topic 超时: " + topic, e);
        }
    }

    /** 连通性探测：能拿到集群节点信息返回 true。 */
    public static boolean ping() {
        try {
            return !admin().describeCluster().nodes().get(adminTimeoutMs(), TimeUnit.MILLISECONDS).isEmpty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            return false;
        }
    }

    /** 关闭共享 Producer 和 AdminClient；可重复调用，下次访问会重新创建。 */
    public static void shutdown() {
        synchronized (KafkaSupport.class) {
            KafkaProducer<String, String> p = producer;
            producer = null;
            if (p != null) {
                try {
                    p.close(Duration.ofSeconds(2));
                } catch (RuntimeException ignored) {
                    // 关闭阶段的异常不影响清理引用
                }
            }
            AdminClient a = admin;
            admin = null;
            if (a != null) {
                try {
                    a.close(Duration.ofSeconds(2));
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 环境变量
    // ------------------------------------------------------------------

    public static String bootstrapServers() {
        return env("KAFKA_BOOTSTRAP_SERVERS", DEFAULT_BOOTSTRAP_SERVERS);
    }

    public static String defaultGroupId() {
        return env("KAFKA_GROUP_ID", DEFAULT_GROUP_ID);
    }

    private static String clientId() {
        return env("KAFKA_CLIENT_ID", DEFAULT_CLIENT_ID);
    }

    private static String securityProtocol() {
        return env("KAFKA_SECURITY_PROTOCOL", DEFAULT_SECURITY_PROTOCOL);
    }

    private static int requestTimeoutMs() {
        return envInt("KAFKA_REQUEST_TIMEOUT_MS", 5_000);
    }

    private static int deliveryTimeoutMs() {
        return envInt("KAFKA_DELIVERY_TIMEOUT_MS", 15_000);
    }

    private static int sendTimeoutMs() {
        return envInt("KAFKA_SEND_TIMEOUT_MS", 15_000);
    }

    private static int adminTimeoutMs() {
        return envInt("KAFKA_ADMIN_TIMEOUT_MS", 5_000);
    }

    private static void requireTopic(String topic) {
        Objects.requireNonNull(topic, "topic 不能为 null");
        if (topic.isBlank()) {
            throw new IllegalArgumentException("topic 不能为空");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        if (value == null) {
            value = System.getProperty(name);
        }
        return isBlank(value) ? defaultValue : value;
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
