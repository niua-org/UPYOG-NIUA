package org.upyog.tp.kafka;

import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.springframework.stereotype.Service;

// NOTE: If tracer is disabled change CustomKafkaTemplate to KafkaTemplate in autowiring

/**
 * Kafka producer service for publishing Tree Pruning booking and notification events.
 *
 * Wraps {@link CustomKafkaTemplate} to send messages asynchronously to configured Kafka topics.
 */
@Service("tpProducer")
@Slf4j
public class Producer {

    private final CustomKafkaTemplate<String, Object> kafkaTemplate;

    /**
     * Constructs a {@link Producer} with the given Kafka template.
     *
     * @param kafkaTemplate the custom Kafka template used for message publishing
     */
    public Producer(CustomKafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * Publishes a payload to the specified Kafka topic.
     *
     * @param topic the target Kafka topic name
     * @param value the message payload to serialize and send
     */
    public void push(String topic, Object value) {
        kafkaTemplate.send(topic, value);
    }
}
