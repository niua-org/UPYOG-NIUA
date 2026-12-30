package org.upyog.family.notification.channel;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.RenderedNotice;
import org.upyog.family.notification.payload.SmsNotice;
import org.upyog.family.notification.spi.NotificationChannel;
import org.upyog.family.notification.support.KafkaNotificationPublisher;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Publishes one SMS per distinct mobile number.
 */
@Component
@Slf4j
public class SmsNotificationChannel implements NotificationChannel {

    private final NotificationSettings settings;
    private final KafkaNotificationPublisher publisher;

    /**
     * @param settings  notification configuration
     * @param publisher Kafka publisher for SMS payloads
     */
    public SmsNotificationChannel(NotificationSettings settings, KafkaNotificationPublisher publisher) {
        this.settings = settings;
        this.publisher = publisher;
    }

    @Override
    public NotificationChannelType type() {
        return NotificationChannelType.SMS;
    }

    @Override
    public void dispatch(NotificationContext context, List<RenderedNotice> notices) {
        Map<String, String> messageByMobile = new LinkedHashMap<>();
        for (RenderedNotice notice : notices) {
            if (notice.getRecipient() == null || StringUtils.isBlank(notice.getRecipient().getMobileNumber())) {
                continue;
            }
            messageByMobile.putIfAbsent(notice.getRecipient().getMobileNumber(), notice.getMessage());
        }
        for (Map.Entry<String, String> entry : messageByMobile.entrySet()) {
            publisher.publish(settings.getSmsTopic(), SmsNotice.builder()
                    .mobileNumber(entry.getKey())
                    .message(entry.getValue())
                    .build());
        }
        log.info("{} Queued {} SMS message(s) for application {}",
                settings.resolvedLogTag(), messageByMobile.size(), context.getApplicationNumber());
    }
}