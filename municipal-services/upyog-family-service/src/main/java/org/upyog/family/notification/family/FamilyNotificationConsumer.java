package org.upyog.family.notification.family;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.spi.NotificationOrchestrator;
import org.upyog.family.web.contract.FamilyRequest;

/**
 * Listens to the family create and update topics and forwards workflow transitions to the notification orchestrator.
 */
@Component
@Slf4j
public class FamilyNotificationConsumer {

    private final ObjectMapper objectMapper;
    private final FamilyNotificationMapper mapper;
    private final NotificationOrchestrator orchestrator;
    private final NotificationSettings settings;

    /**
     * @param objectMapper JSON deserializer
     * @param mapper       builds {@link org.upyog.family.notification.model.NotificationContext} from family events
     * @param orchestrator generic notification pipeline
     * @param settings     notification configuration (log tag)
     */
    public FamilyNotificationConsumer(ObjectMapper objectMapper,
                                      FamilyNotificationMapper mapper,
                                      NotificationOrchestrator orchestrator,
                                      NotificationSettings settings) {
        this.objectMapper = objectMapper;
        this.mapper = mapper;
        this.orchestrator = orchestrator;
        this.settings = settings;
    }

    /**
     * Kafka listener entry point for family create and update topics.
     *
     * @param payload serialized {@link FamilyRequest} JSON
     */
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
            mapper.map(request).ifPresent(orchestrator::notify);
        } catch (Exception ex) {
            log.error("{} Failed to process family event ({}): {}",
                    settings.resolvedLogTag(), referenceHint(payload), ex.getMessage(), ex);
        }
    }

    private String referenceHint(String payload) {
        try {
            JsonNode root = objectMapper.readTree(payload);
            JsonNode family = root.path("Family");
            if (family.isMissingNode()) {
                family = root.path("family");
            }
            String familyId = textValue(family, "familyId");
            if (StringUtils.isNotBlank(familyId)) {
                return "familyId=" + familyId;
            }
            String applicationNo = textValue(family, "applicationNo");
            if (StringUtils.isNotBlank(applicationNo)) {
                return "applicationNo=" + applicationNo;
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "reference=unknown";
    }

    private static String textValue(JsonNode node, String field) {
        if (node == null || node.isMissingNode()) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return StringUtils.isBlank(text) ? null : text;
    }
}