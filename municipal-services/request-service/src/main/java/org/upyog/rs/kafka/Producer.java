package org.upyog.rs.kafka;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.springframework.stereotype.Service;

// NOTE: If tracer is disabled change CustomKafkaTemplate to KafkaTemplate in autowiring

/**
 * Kafka producer wrapper for publishing Request Service events and persistence payloads.
 */
@Service("rsProducer")
@Slf4j
@RequiredArgsConstructor
public class Producer {

    private final CustomKafkaTemplate<String, Object> kafkaTemplate;

    /**
     * Publishes a payload to the specified Kafka topic.
     *
     * @param topic target Kafka topic name
     * @param value message payload to serialize and send
     */
    public void push(String topic, Object value) {
        kafkaTemplate.send(topic, value);
    }
}
