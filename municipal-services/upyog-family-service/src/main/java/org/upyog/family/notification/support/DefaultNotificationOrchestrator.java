package org.upyog.family.notification.support;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.model.RenderedNotice;
import org.upyog.family.notification.spi.ChannelPolicy;
import org.upyog.family.notification.spi.MessageRenderer;
import org.upyog.family.notification.spi.MessageTemplateSource;
import org.upyog.family.notification.spi.NotificationChannel;
import org.upyog.family.notification.spi.NotificationOrchestrator;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Generic notification sequence shared by any service that can build a {@link NotificationContext}.
 */
@Service
@Slf4j
public class DefaultNotificationOrchestrator implements NotificationOrchestrator {

    private final ChannelPolicy channelPolicy;
    private final MessageTemplateSource templateSource;
    private final MessageRenderer messageRenderer;
    private final Map<NotificationChannelType, NotificationChannel> channels;

    public DefaultNotificationOrchestrator(ChannelPolicy channelPolicy,
                                           MessageTemplateSource templateSource,
                                           MessageRenderer messageRenderer,
                                           List<NotificationChannel> channelImplementations) {
        this.channelPolicy = channelPolicy;
        this.templateSource = templateSource;
        this.messageRenderer = messageRenderer;
        this.channels = new EnumMap<>(NotificationChannelType.class);
        if (channelImplementations != null) {
            for (NotificationChannel channel : channelImplementations) {
                this.channels.put(channel.type(), channel);
            }
        }
    }

    @Override
    public void notify(NotificationContext context) {
        if (context == null || context.getRecipients().isEmpty()) {
            log.info("[FAMILY-NOTIFICATION] Nothing to send; context or recipients are empty");
            return;
        }
        Set<NotificationChannelType> allowed = channelPolicy.channelsFor(context);
        if (allowed == null || allowed.isEmpty()) {
            log.info("[FAMILY-NOTIFICATION] No channels enabled for {} / {} / {}",
                    context.getModuleCode(), context.getAction(), context.getApplicationStatus());
            return;
        }
        for (NotificationChannelType type : NotificationChannelType.values()) {
            if (!allowed.contains(type)) {
                continue;
            }
            NotificationChannel channel = channels.get(type);
            if (channel == null) {
                log.warn("[FAMILY-NOTIFICATION] No dispatcher registered for {}", type);
                continue;
            }
            try {
                String template = templateSource.template(context, type).orElse(null);
                if (StringUtils.isBlank(template)) {
                    log.info("[FAMILY-NOTIFICATION] No localization template for {} {}_{}",
                            type, context.getAction(), context.getApplicationStatus());
                    continue;
                }
                List<RenderedNotice> notices = render(context, template);
                if (notices.isEmpty()) {
                    continue;
                }
                channel.dispatch(context, notices);
            } catch (Exception ex) {
                log.error("[FAMILY-NOTIFICATION] {} failed for application {}: {}",
                        type, context.getApplicationNumber(), ex.getMessage(), ex);
            }
        }
    }

    private List<RenderedNotice> render(NotificationContext context, String template) {
        List<RenderedNotice> notices = new ArrayList<>();
        for (NotificationRecipient recipient : context.getRecipients()) {
            String message = messageRenderer.render(template, context, recipient);
            if (StringUtils.isNotBlank(message)) {
                notices.add(new RenderedNotice(recipient, message));
            }
        }
        return notices;
    }
}
