package org.upyog.family.notification.channel;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.RenderedNotice;
import org.upyog.family.notification.payload.EmailMessage;
import org.upyog.family.notification.payload.EmailNotice;
import org.upyog.family.notification.spi.MessageRenderer;
import org.upyog.family.notification.spi.NotificationChannel;
import org.upyog.family.notification.support.KafkaNotificationPublisher;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Publishes one email per distinct address. Templates may wrap the subject in {@code <h2>}.
 */
@Component
@Slf4j
public class EmailNotificationChannel implements NotificationChannel {

    private final NotificationSettings settings;
    private final KafkaNotificationPublisher publisher;
    private final MessageRenderer messageRenderer;

    /**
     * @param settings        notification configuration
     * @param publisher       Kafka publisher for email payloads
     * @param messageRenderer placeholder renderer for the fallback subject line
     */
    public EmailNotificationChannel(NotificationSettings settings,
                                    KafkaNotificationPublisher publisher,
                                    MessageRenderer messageRenderer) {
        this.settings = settings;
        this.publisher = publisher;
        this.messageRenderer = messageRenderer;
    }

    @Override
    public NotificationChannelType type() {
        return NotificationChannelType.EMAIL;
    }

    @Override
    public void dispatch(NotificationContext context, List<RenderedNotice> notices) {
        Map<String, RenderedNotice> noticeByEmail = new LinkedHashMap<>();
        for (RenderedNotice notice : notices) {
            if (notice.getRecipient() == null || StringUtils.isBlank(notice.getRecipient().getEmailId())) {
                continue;
            }
            noticeByEmail.putIfAbsent(notice.getRecipient().getEmailId(), notice);
        }
        String fallbackSubject = messageRenderer.render(settings.getDefaultEmailSubject(), context, null);
        for (RenderedNotice notice : noticeByEmail.values()) {
            EmailContent content = splitSubject(notice.getMessage(), fallbackSubject);
            publisher.publish(settings.getEmailTopic(), EmailNotice.builder()
                    .requestInfo(context.getRequestInfo())
                    .email(EmailMessage.builder()
                            .emailTo(Collections.singleton(notice.getRecipient().getEmailId()))
                            .subject(content.subject())
                            .body(content.body())
                            .html(content.html())
                            .build())
                    .build());
        }
        log.info("{} Queued {} email(s) for application {}",
                settings.resolvedLogTag(), noticeByEmail.size(), context.getApplicationNumber());
    }

    /**
     * Splits a localization email template into subject and body when the subject is wrapped in {@code <h2>}.
     *
     * @param message         rendered template
     * @param fallbackSubject subject when no heading is present
     * @return parsed subject, body, and whether the body is HTML
     */
    static EmailContent splitSubject(String message, String fallbackSubject) {
        if (message == null) {
            return new EmailContent(fallbackSubject, "", false);
        }
        int open = message.indexOf("<h2>");
        int close = message.indexOf("</h2>");
        if (open >= 0 && close > open) {
            String subject = message.substring(open + 4, close).trim();
            String body = message.substring(close + 5).trim();
            return new EmailContent(subject, body, true);
        }
        return new EmailContent(StringUtils.defaultIfBlank(fallbackSubject, "Application update"), message, false);
    }

    record EmailContent(String subject, String body, boolean html) {
    }
}