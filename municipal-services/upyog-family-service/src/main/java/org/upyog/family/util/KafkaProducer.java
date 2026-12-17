package org.upyog.family.util;

import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Event producer publishing family lifecycle events to Kafka topics for asynchronous consumption in UPYOG.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Slf4j
public class KafkaProducer {

    private final CustomKafkaTemplate<String, Object> kafkaTemplate;

    /**
     * Constructs a KafkaProducer instance with the UPYOG {@link CustomKafkaTemplate}.
     *
     * @param kafkaTemplate tracer Kafka template used for publishing event messages
     */
    @Autowired
    public KafkaProducer(CustomKafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * Publishes an event payload to a specified Kafka topic for asynchronous processing in UPYOG
     * and awaits broker acknowledgment so publish failures propagate rather than being swallowed.
     *
     * @param topic destination Kafka topic name
     * @param value serializable event payload object
     * @throws CustomException if publishing to Kafka fails
     */
    public void push(String topic, Object value) {
        log.info("[UPYOG-KAFKA-PRODUCER] Publishing event to topic: {}", topic);
        try {
            kafkaTemplate.send(topic, value);
        } catch (Exception e) {
            log.error("[UPYOG-KAFKA-PRODUCER] Failed to publish event to topic {}: {}", topic, e.getMessage(), e);
            throw new CustomException("KAFKA_PUBLISH_FAILED", "Failed to publish event to topic " + topic + ": " + e.getMessage());
        }
    }
}