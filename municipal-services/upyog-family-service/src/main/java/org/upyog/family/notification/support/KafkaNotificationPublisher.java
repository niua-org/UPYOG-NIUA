package org.upyog.family.notification.support;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.util.KafkaProducer;

/**
 * Publishes notification payloads onto the core SMS, email, and user-event topics.
 */
@Component
@Slf4j
public class KafkaNotificationPublisher {

    private final KafkaProducer kafkaProducer;
    private final NotificationSettings settings;

    /**
     * @param kafkaProducer family-service Kafka producer
     * @param settings      notification configuration (log tag)
     */
    public KafkaNotificationPublisher(KafkaProducer kafkaProducer, NotificationSettings settings) {
        this.kafkaProducer = kafkaProducer;
        this.settings = settings;
    }

    /**
     * @param topic   destination topic
     * @param payload contract expected by egov-notification or egov-user-events
     */
    public void publish(String topic, Object payload) {
        if (StringUtils.isBlank(topic) || payload == null) {
            log.warn("{} Skipping publish; topic or payload is empty", settings.resolvedLogTag());
            return;
        }
        kafkaProducer.push(topic, payload);
        log.info("{} Published notification to {}", settings.resolvedLogTag(), topic);
    }
}