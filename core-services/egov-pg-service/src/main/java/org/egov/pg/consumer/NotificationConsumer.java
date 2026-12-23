package org.egov.pg.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.pg.service.NotificationService;
import org.egov.pg.web.models.TransactionRequest;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationConsumer {

    private final NotificationService notificationService;
    private final ObjectMapper mapper;

    /**
     * Consumes the transaction record and send notification
     *
     * @param message payload from Kafka
     * @param topic   received topic name
     */
    @KafkaListener(topics = { "${persister.save.pg.txns}" ,"${persister.update.pg.txns}"})
    public void listen(final Map<String, Object> message, @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        try {
            TransactionRequest transactionRequest = mapper.convertValue(message, TransactionRequest.class);

            notificationService.smsNotification(transactionRequest, topic);
        } catch (Exception ex) {
            String builder = "Error while listening to value: " + message + " on topic: " + topic;
            log.error(builder, ex);
        }
    }
}