package org.upyog.family.notification.support;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.upyog.family.notification.config.NotificationSettings;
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
    private final NotificationSettings settings;

    /**
     * @param channelPolicy          resolves enabled channels for a transition
     * @param templateSource         loads localization templates
     * @param messageRenderer        substitutes placeholders
     * @param channelImplementations registered outbound channels
     * @param settings               notification configuration (log tag)
     */
    public DefaultNotificationOrchestrator(ChannelPolicy channelPolicy,
                                           MessageTemplateSource templateSource,
                                           MessageRenderer messageRenderer,
                                           List<NotificationChannel> channelImplementations,
                                           NotificationSettings settings) {
        this.channelPolicy = channelPolicy;
        this.templateSource = templateSource;
        this.messageRenderer = messageRenderer;
        this.settings = settings;
        this.channels = new EnumMap<>(NotificationChannelType.class);
        if (channelImplementations != null) {
            for (NotificationChannel channel : channelImplementations) {
                this.channels.put(channel.type(), channel);
            }
        }
    }

    @Override
    public void notify(NotificationContext context) {
        String tag = settings.resolvedLogTag();
        if (context == null || context.getRecipients().isEmpty()) {
            log.info("{} Nothing to send; context or recipients are empty", tag);
            return;
        }
        Set<NotificationChannelType> allowed = channelPolicy.channelsFor(context);
        if (allowed == null || allowed.isEmpty()) {
            log.info("{} No channels enabled for {} / {} / {}",
                    tag, context.getModuleCode(), context.getAction(), context.getApplicationStatus());
            return;
        }
        for (NotificationChannelType type : NotificationChannelType.values()) {
            dispatchIfAllowed(context, allowed, type, tag);
        }
    }

    private void dispatchIfAllowed(NotificationContext context, Set<NotificationChannelType> allowed,
                                   NotificationChannelType type, String tag) {
        if (!allowed.contains(type)) {
            return;
        }
        NotificationChannel channel = channels.get(type);
        if (channel == null) {
            log.warn("{} No dispatcher registered for {}", tag, type);
            return;
        }
        try {
            String template = templateSource.template(context, type).orElse(null);
            if (StringUtils.isBlank(template)) {
                log.info("{} No localization template for {} {}_{}",
                        tag, type, context.getAction(), context.getApplicationStatus());
                return;
            }
            List<RenderedNotice> notices = render(context, template, type == NotificationChannelType.EMAIL);
            if (!notices.isEmpty()) {
                channel.dispatch(context, notices);
            }
        } catch (Exception ex) {
            log.error("{} {} failed for application {}: {}",
                    tag, type, context.getApplicationNumber(), ex.getMessage(), ex);
        }
    }

    private List<RenderedNotice> render(NotificationContext context, String template, boolean escapeValues) {
        List<RenderedNotice> notices = new ArrayList<>();
        for (NotificationRecipient recipient : context.getRecipients()) {
            String message = messageRenderer.render(template, context, recipient, escapeValues);
            if (StringUtils.isNotBlank(message)) {
                notices.add(new RenderedNotice(recipient, message));
            }
        }
        return notices;
    }
}