package org.egov.tracer.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_MDC;
import static org.junit.jupiter.api.Assertions.*;

class KafkaTemplateLoggingInterceptorsTest {

    private final KafkaTemplateLoggingInterceptors<String, Map<String, Object>> interceptor =
            new KafkaTemplateLoggingInterceptors<>();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void consumerOnConsumeInfoLevel() {
        Map<String, Object> payload = Map.of(
                "RequestInfo", Map.of("correlationId", "from-body"));
        ConsumerRecord<String, Map<String, Object>> record =
                new ConsumerRecord<>("topic", 0, 0L, "key", payload);
        ConsumerRecords<String, Map<String, Object>> records =
                new ConsumerRecords<>(Map.of(new TopicPartition("topic", 0), List.of(record)));

        ConsumerRecords<String, Map<String, Object>> out = interceptor.onConsume(records);
        assertSame(records, out);
        assertEquals("from-body", MDC.get(CORRELATION_ID_MDC));
    }

    @Test
    void consumerOnConsumeDebugLevelAndBadPayload() {
        LoggingSystem.get(ClassLoader.getSystemClassLoader())
                .setLogLevel("org.egov.tracer.kafka.KafkaTemplateLoggingInterceptors", LogLevel.DEBUG);

        ConsumerRecord<String, Map<String, Object>> record =
                new ConsumerRecord<>("topic", 0, 0L, "key", Map.of("k", "v"));
        interceptor.onConsume(new ConsumerRecords<>(Map.of(
                new TopicPartition("topic", 0), List.of(record))));

        ConsumerRecord<String, Object> unmapped = new ConsumerRecord<>("t", 0, 0L, "k", new Object());
        @SuppressWarnings("unchecked")
        KafkaTemplateLoggingInterceptors<String, Object> raw =
                (KafkaTemplateLoggingInterceptors<String, Object>) (KafkaTemplateLoggingInterceptors<?, ?>) interceptor;
        raw.onConsume(new ConsumerRecords<>(Map.of(new TopicPartition("t", 0), List.of(unmapped))));

        LoggingSystem.get(ClassLoader.getSystemClassLoader())
                .setLogLevel("org.egov.tracer.kafka.KafkaTemplateLoggingInterceptors", LogLevel.INFO);
    }

    @Test
    void producerOnSendDebugLogging() {
        LoggingSystem.get(ClassLoader.getSystemClassLoader())
                .setLogLevel("org.egov.tracer.kafka.KafkaTemplateLoggingInterceptors", LogLevel.DEBUG);
        ProducerRecord<String, Map<String, Object>> record =
                new ProducerRecord<>("topic", 0, "key", Map.of("a", 1));
        interceptor.onSend(record);
        LoggingSystem.get(ClassLoader.getSystemClassLoader())
                .setLogLevel("org.egov.tracer.kafka.KafkaTemplateLoggingInterceptors", LogLevel.INFO);
    }

    @Test
    void producerInterceptorPaths() {
        ProducerRecord<String, Map<String, Object>> record =
                new ProducerRecord<>("topic", 0, "key", Map.of("a", 1));
        assertSame(record, interceptor.onSend(record));

        RecordMetadata metadata = new RecordMetadata(new TopicPartition("topic", 0), 0, 0, 0, 0L, 0, 0);
        interceptor.onAcknowledgement(metadata, new RuntimeException("fail"));
        interceptor.onAcknowledgement(metadata, null);

        interceptor.onCommit(Map.of());
        interceptor.configure(Map.of());
        interceptor.close();
    }
}