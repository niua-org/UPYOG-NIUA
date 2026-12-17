package org.egov.garbageservice.kafka;

import lombok.RequiredArgsConstructor;
import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Kafka producer used for persister and SMS writes.
 * Uses the tracer template so each message keeps the request correlation id.
 */
@Component
@RequiredArgsConstructor
public class Producer {

    private final CustomKafkaTemplate<String, Object> kafkaTemplate;

    /**
     * Sends one message to a Kafka topic.
     *
     * @param topic destination topic
     * @param value message body
     */
    public void push(String topic, Object value) {
        kafkaTemplate.send(topic, value);
    }
}