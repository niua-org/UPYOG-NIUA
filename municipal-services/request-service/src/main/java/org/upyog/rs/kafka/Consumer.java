package org.upyog.rs.kafka;

import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Placeholder Kafka consumer component for generic topic consumption.
 */
@Component
public class Consumer {

    /*
    * Uncomment the below line to start consuming record from kafka.topics.consumer
    * Value of the variable kafka.topics.consumer should be overwritten in application.properties
    */
    //@KafkaListener(topics = {"kafka.topics.consumer"})
    /**
     * Handles incoming Kafka records when the listener annotation is enabled.
     *
     * @param consumerRecord deserialized Kafka message payload
     */
    public void listen(final Map<String, Object> consumerRecord) {
        // Intentionally empty: enable the @KafkaListener annotation above to start consuming records.
    }
}
