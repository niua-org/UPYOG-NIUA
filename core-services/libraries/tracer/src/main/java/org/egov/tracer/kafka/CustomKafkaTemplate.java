package org.egov.tracer.kafka;

import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.model.CustomException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutionException;


@Component("customKafkaTemplate")
@Slf4j
public class CustomKafkaTemplate<K, V> {

    private static final String KAFKA_SEND_ERROR_CODE = "EVENT_BUS_FAILURE";
    private static final String KAFKA_SEND_ERROR_MSG = "Failed to push event onto the event bus";
    private static final String KAFKA_ERROR_LOG = "Failed to push data to kafka queue";

    private final KafkaTemplate<K, V> kafkaTemplate;

    public CustomKafkaTemplate(KafkaTemplate<K, V> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public SendResult<K, V> send(String topic, V value) {
        try {
            return kafkaTemplate.send(topic, value).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error(KAFKA_ERROR_LOG, e);
            throw new CustomException(KAFKA_SEND_ERROR_CODE, KAFKA_SEND_ERROR_MSG);
        } catch (ExecutionException e) {
            log.error(KAFKA_ERROR_LOG, e);
            throw new CustomException(KAFKA_SEND_ERROR_CODE, KAFKA_SEND_ERROR_MSG);
        }
    }

    public SendResult<K, V> send(String topic, K key, V value) {
        try {
            return kafkaTemplate.send(topic, key, value).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error(KAFKA_ERROR_LOG, e);
            throw new CustomException(KAFKA_SEND_ERROR_CODE, KAFKA_SEND_ERROR_MSG);
        } catch (ExecutionException e) {
            log.error(KAFKA_ERROR_LOG, e);
            throw new CustomException(KAFKA_SEND_ERROR_CODE, KAFKA_SEND_ERROR_MSG);
        }
    }

    public SendResult<K, V> send(String topic, K key, int partition, V value) {
        try {
            return kafkaTemplate.send(topic, partition, key, value).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error(KAFKA_ERROR_LOG, e);
            throw new CustomException(KAFKA_SEND_ERROR_CODE, KAFKA_SEND_ERROR_MSG);
        } catch (ExecutionException e) {
            log.error(KAFKA_ERROR_LOG, e);
            throw new CustomException(KAFKA_SEND_ERROR_CODE, KAFKA_SEND_ERROR_MSG);
        }
    }
}