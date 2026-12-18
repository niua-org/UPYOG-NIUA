package org.upyog.family.notification.channel;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.model.RenderedNotice;
import org.upyog.family.notification.payload.UserEvent;
import org.upyog.family.notification.payload.UserEventAction;
import org.upyog.family.notification.payload.UserEventActionItem;
import org.upyog.family.notification.payload.UserEventRecipient;
import org.upyog.family.notification.payload.UserEventRequest;
import org.upyog.family.notification.payload.UserEventSource;
import org.upyog.family.notification.spi.NotificationChannel;
import org.upyog.family.notification.support.KafkaNotificationPublisher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Publishes in-app user events. Statuses listed in
 * {@code egov.usr.events.view.application.triggers} get a view-application action,
 * the same trigger mechanism trade license uses for pay and view links.
 */
@Component
@Slf4j
public class UserEventNotificationChannel implements NotificationChannel {

    private final NotificationSettings settings;
    private final KafkaNotificationPublisher publisher;

    public UserEventNotificationChannel(NotificationSettings settings, KafkaNotificationPublisher publisher) {
        this.settings = settings;
        this.publisher = publisher;
    }

    @Override
    public NotificationChannelType type() {
        return NotificationChannelType.EVENT;
    }

    @Override
    public void dispatch(NotificationContext context, List<RenderedNotice> notices) {
        Map<String, RenderedNotice> noticeByUser = new LinkedHashMap<>();
        for (RenderedNotice notice : notices) {
            if (notice.getRecipient() == null || StringUtils.isBlank(notice.getRecipient().getUserUuid())) {
                continue;
            }
            noticeByUser.putIfAbsent(notice.getRecipient().getUserUuid(), notice);
        }
        if (noticeByUser.isEmpty()) {
            log.info("[FAMILY-NOTIFICATION] No user UUIDs for an in-app event on {}", context.getApplicationNumber());
            return;
        }

        boolean viewable = isViewTrigger(context.getApplicationStatus());
        List<UserEvent> events = new ArrayList<>();
        for (RenderedNotice notice : noticeByUser.values()) {
            NotificationRecipient recipient = notice.getRecipient();
            events.add(UserEvent.builder()
                    .tenantId(context.getTenantId())
                    .referenceId(context.getReferenceId())
                    .eventType(settings.getEventType())
                    .name(StringUtils.defaultIfBlank(context.getEventName(), settings.getEventName()))
                    .description(notice.getMessage())
                    .source(UserEventSource.WEBAPP)
                    .postedBy(StringUtils.defaultIfBlank(context.getEventPostedBy(), settings.getEventPostedBy()))
                    .recepient(UserEventRecipient.builder()
                            .toUsers(Collections.singletonList(recipient.getUserUuid()))
                            .build())
                    .actions(viewable ? viewAction(context, recipient) : null)
                    .build());
        }
        publisher.publish(settings.getUserEventTopic(), UserEventRequest.builder()
                .requestInfo(context.getRequestInfo())
                .events(events)
                .build());
        log.info("[FAMILY-NOTIFICATION] Queued {} user event(s) for application {}",
                events.size(), context.getApplicationNumber());
    }

    private boolean isViewTrigger(String status) {
        if (StringUtils.isBlank(status) || StringUtils.isBlank(settings.getViewApplicationTriggers())) {
            return false;
        }
        return Arrays.stream(settings.getViewApplicationTriggers().split(","))
                .map(value -> value.trim().toUpperCase(Locale.ROOT))
                .anyMatch(status.trim().toUpperCase(Locale.ROOT)::equals);
    }

    private UserEventAction viewAction(NotificationContext context, NotificationRecipient recipient) {
        String link = StringUtils.defaultString(settings.getViewApplicationLink());
        link = link.replace("$mobile", StringUtils.defaultString(recipient.getMobileNumber()))
                .replace("$applicationNo", StringUtils.defaultString(context.getApplicationNumber()))
                .replace("$tenantId", StringUtils.defaultString(context.getTenantId()))
                .replace("$businessService", StringUtils.defaultString(context.getBusinessService()));
        if (!link.startsWith("http")) {
            String host = StringUtils.defaultString(settings.getUiHost());
            if (StringUtils.isNotBlank(host) && !host.endsWith("/") && !link.startsWith("/")) {
                host = host + "/";
            }
            link = host + link;
        }
        return UserEventAction.builder()
                .actionUrls(Collections.singletonList(UserEventActionItem.builder()
                        .actionUrl(link)
                        .code(settings.getViewApplicationCode())
                        .build()))
                .build();
    }
}
