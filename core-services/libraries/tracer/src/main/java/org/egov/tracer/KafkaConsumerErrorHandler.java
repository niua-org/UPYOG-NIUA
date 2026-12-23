package org.egov.tracer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;

import java.util.List;

@Component
@Slf4j
public class KafkaConsumerErrorHandler extends DefaultErrorHandler {

    private final ExceptionAdvise exceptionAdvise;

    @Value("${tracer.errorsPublish}")
    private boolean sendErrorsToKafka;

    /**
     * @param exceptionAdvise tracer error handler used to publish consumer failures when configured
     */
    public KafkaConsumerErrorHandler(ExceptionAdvise exceptionAdvise) {
        this.exceptionAdvise = exceptionAdvise;
    }

    @Override
    public void handleRemaining (Exception thrownException, List<ConsumerRecord<?, ?>> records,
                                 Consumer<?, ?> consumer, MessageListenerContainer container) {
        if (sendErrorsToKafka) {
            records.forEach(consumerRecord -> {
                log.error("Error while processing1: " + ObjectUtils.nullSafeToString(consumerRecord), thrownException);
                ObjectMapper objectMapper = new ObjectMapper();
                String body = null;
                try {
                    body = objectMapper.writeValueAsString(consumerRecord.value());
                } catch (Exception ex) {
                    log.error("KafkaConsumerErrorHandller Kafka consumer can not parse json data " + ex.getMessage());
                }
                exceptionAdvise.sendErrorMessage(body, thrownException, consumerRecord.topic(), false);
            });
        }
    }
}
