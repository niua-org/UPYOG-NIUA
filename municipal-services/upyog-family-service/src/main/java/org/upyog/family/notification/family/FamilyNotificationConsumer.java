package org.upyog.family.notification.family;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.spi.NotificationOrchestrator;
import org.upyog.family.web.contract.FamilyRequest;

/**
 * Listens to the family create and update topics, the same point at which trade license
 * turns a persisted application into SMS, email, and user-event notifications.
 */
@Component
@Slf4j
public class FamilyNotificationConsumer {

    private final ObjectMapper objectMapper;
    private final FamilyNotificationMapper mapper;
    private final NotificationOrchestrator orchestrator;

    public FamilyNotificationConsumer(ObjectMapper objectMapper,
                                      FamilyNotificationMapper mapper,
                                      NotificationOrchestrator orchestrator) {
        this.objectMapper = objectMapper;
        this.mapper = mapper;
        this.orchestrator = orchestrator;
    }

    @KafkaListener(topics = {"${family.kafka.create.topic}", "${family.kafka.update.topic}"},
            groupId = "${family.notification.consumer.group}")
    public void listen(String payload) {
        onMessage(payload);
    }

    /**
     * @param payload JSON family request produced by {@code KafkaProducer}
     */
    public void onMessage(String payload) {
        if (StringUtils.isBlank(payload)) {
            return;
        }
        try {
            FamilyRequest request = objectMapper.readValue(payload, FamilyRequest.class);
            mapper.from(request).ifPresent(orchestrator::notify);
        } catch (Exception ex) {
            log.error("[FAMILY-NOTIFICATION] Failed to process family event: {}", ex.getMessage(), ex);
        }
    }
}
