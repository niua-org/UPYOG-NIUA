package org.upyog.family.notification.support;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.upyog.family.util.KafkaProducer;

/**
 * Publishes notification payloads onto the core SMS, email, and user-event topics.
 */
@Component
@Slf4j
public class KafkaNotificationPublisher {

    private final KafkaProducer kafkaProducer;

    public KafkaNotificationPublisher(KafkaProducer kafkaProducer) {
        this.kafkaProducer = kafkaProducer;
    }

    /**
     * @param topic   destination topic
     * @param payload contract expected by egov-notification or egov-user-events
     */
    public void publish(String topic, Object payload) {
        if (StringUtils.isBlank(topic) || payload == null) {
            log.warn("[FAMILY-NOTIFICATION] Skipping publish; topic or payload is empty");
            return;
        }
        kafkaProducer.push(topic, payload);
        log.info("[FAMILY-NOTIFICATION] Published notification to {}", topic);
    }
}
