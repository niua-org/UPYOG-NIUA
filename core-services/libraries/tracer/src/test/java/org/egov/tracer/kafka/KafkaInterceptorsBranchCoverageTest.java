package org.egov.tracer.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertSame;

class KafkaInterceptorsBranchCoverageTest {

    @Test
    void consumerRequestInfoNotMap() {
        KafkaTemplateLoggingInterceptors<String, Object> interceptor = new KafkaTemplateLoggingInterceptors<>();
        ConsumerRecord<String, Object> consumerRecord =
                new ConsumerRecord<>("topic", 0, 0L, "k", Map.of("RequestInfo", "string-value"));
        ConsumerRecords<String, Object> batch =
                new ConsumerRecords<>(Map.of(new TopicPartition("topic", 0), List.of(consumerRecord)));
        assertSame(batch, interceptor.onConsume(batch));
    }
}