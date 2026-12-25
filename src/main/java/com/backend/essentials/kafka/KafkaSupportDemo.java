package com.backend.essentials.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;

import java.time.Duration;
import java.util.List;

/**
 * Kafka 工具类冒烟 Demo：只验证连接、建 topic、发送与拉取，不附带任何限流算法。
 *
 * <p>默认使用一次性 topic（运行结束删除）；传入自己的 topic 名则保留 topic：</p>
 * <pre>
 * mvn -q -DskipTests test-compile
 * java -cp target/classes com.backend.essentials.kafka.KafkaSupportDemo
 * java -cp target/classes com.backend.essentials.kafka.KafkaSupportDemo my-topic
 * </pre>
 * <p>可用环境变量覆盖：{@code KAFKA_BOOTSTRAP_SERVERS}、{@code KAFKA_CLIENT_ID}、
 * {@code KAFKA_GROUP_ID}、{@code KAFKA_SECURITY_PROTOCOL} 等（见 {@link KafkaSupport}）。</p>
 */
public final class KafkaSupportDemo {

    private KafkaSupportDemo() {
    }

    public static void main(String[] args) {
        String topic = args.length > 0
                ? args[0]
                : "backend-handwrite-kafka-demo-" + System.currentTimeMillis();
        boolean temporary = args.length == 0;

        System.out.println("Kafka target  : " + KafkaSupport.configSummary());
        System.out.println("ping          : " + KafkaSupport.ping());
        System.out.println("topics        : " + KafkaSupport.listTopics());
        try {
            KafkaSupport.ensureTopic(topic, 1, (short) 1);
            System.out.println("topic ready   : " + topic);

            RecordMetadata metadata = KafkaSupport.send(topic, "demo-key", "hello from KafkaSupportDemo");
            System.out.println("sent          : partition=" + metadata.partition() + ", offset=" + metadata.offset());

            String group = KafkaSupport.defaultGroupId() + "-demo-" + System.currentTimeMillis();
            List<ConsumerRecord<String, String>> records =
                    KafkaSupport.poll(topic, group, Duration.ofSeconds(5), 1);
            System.out.println("received count: " + records.size());
            for (ConsumerRecord<String, String> record : records) {
                System.out.println("received      : key=" + record.key()
                        + ", value=" + record.value()
                        + ", partition=" + record.partition()
                        + ", offset=" + record.offset());
            }
        } finally {
            if (temporary) {
                try {
                    KafkaSupport.deleteTopic(topic);
                    System.out.println("topic deleted : " + topic);
                } catch (RuntimeException e) {
                    System.out.println("topic delete failed: " + e.getMessage());
                }
            }
            KafkaSupport.shutdown();
        }
    }
}
