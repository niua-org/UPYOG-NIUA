package upyog.notification.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import upyog.notification.service.NotificationProcessor;
import upyog.service.EstateEncryptionService;
import upyog.service.UserIdentityResolutionService;
import upyog.web.models.User;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Async notification entry point. Listens to domain persister topics — same pattern as CHB.
 * Adding a new notification = MDMS config entry only (trigger, channels, messages, variables).
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "upyog.notification.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationConsumer {

    private final NotificationProcessor notificationProcessor;
    private final UserIdentityResolutionService userIdentityResolutionService;
    private final EstateEncryptionService encryptionService;
    private final ObjectMapper objectMapper;

    /**
     * Consumes allotment create/update Kafka events, hydrates and decrypts recipient PII
     * in memory, and delegates to {@link NotificationProcessor}.
     *
     * @param message the Kafka event payload
     * @param topic   the Kafka topic name
     */
    @KafkaListener(topics = {
            "${save-estate-management-allotment-topic}",
            "${update-estate-management-allotment-topic}"
    })
    public void onAllotmentEvent(final HashMap<String, Object> message,
                                 @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        log.info("Notification consumer received event on topic={}", topic);
        try {
            hydrateAndDecryptAllotments(message);
            notificationProcessor.process(topic, message);
        } catch (Exception e) {
            log.error("Notification processing failed for topic={}: {}", topic, e.getMessage(), e);
        }
    }

    /**
     * Hydrates {@code alloteeName}/{@code mobileNo} from {@code egov-user} and decrypts
     * {@code emailId}/{@code alternateMobileNo} in-memory before notification template evaluation.
     */
    @SuppressWarnings("unchecked")
    private void hydrateAndDecryptAllotments(Map<String, Object> message) {
        if (message == null || !(message.get("Allotments") instanceof List<?> rawList) || rawList.isEmpty()) {
            return;
        }
        RequestInfo requestInfo = message.get("RequestInfo") != null
                ? objectMapper.convertValue(message.get("RequestInfo"), RequestInfo.class)
                : new RequestInfo();

        for (Object item : rawList) {
            if (!(item instanceof Map<?, ?> rawMap)) {
                continue;
            }
            Map<String, Object> allotment = (Map<String, Object>) rawMap;
            String userUuid = asString(allotment.get("userUuid"));
            if (StringUtils.hasText(userUuid)
                    && (!StringUtils.hasText(asString(allotment.get("alloteeName")))
                        || !StringUtils.hasText(asString(allotment.get("mobileNo"))))) {
                try {
                    User user = userIdentityResolutionService.fetchUserByUuid(requestInfo, userUuid);
                    if (user != null) {
                        if (!StringUtils.hasText(asString(allotment.get("alloteeName"))) && StringUtils.hasText(user.getName())) {
                            allotment.put("alloteeName", user.getName());
                        }
                        if (!StringUtils.hasText(asString(allotment.get("mobileNo"))) && StringUtils.hasText(user.getMobileNumber())) {
                            allotment.put("mobileNo", user.getMobileNumber());
                        }
                    }
                } catch (Exception e) {
                    log.warn("Notification user hydration failed for userUuid={}: {}", userUuid, e.getMessage());
                }
            }
            decryptFieldIfCiphertext(allotment, "emailId");
            decryptFieldIfCiphertext(allotment, "alternateMobileNo");
        }
    }

    /**
     * Decrypts a single ciphertext field in-place if it matches the {@code <keyId>|<ciphertext>} format.
     */
    private void decryptFieldIfCiphertext(Map<String, Object> allotment, String key) {
        String value = asString(allotment.get(key));
        if (!StringUtils.hasText(value) || value.indexOf('|') <= 0) {
            return;
        }
        try {
            List<String> decrypted = encryptionService.decryptBatch(Collections.singletonList(value));
            if (!CollectionUtils.isEmpty(decrypted) && StringUtils.hasText(decrypted.get(0))) {
                allotment.put(key, decrypted.get(0));
            }
        } catch (Exception e) {
            log.warn("Notification decryption failed for field={}: {}", key, e.getMessage());
        }
    }

    /**
     * Safely converts an arbitrary map value to {@link String}, returning {@code null} when absent.
     */
    private String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }
}
