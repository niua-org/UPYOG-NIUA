package org.upyog.family.notification.policy;

import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.spi.ChannelPolicy;

import java.util.EnumSet;
import java.util.Set;

/**
 * Master switches from application configuration. A channel that is off here is never sent,
 * even when MDMS lists it.
 */
@Component
public class ConfigFlagChannelPolicy implements ChannelPolicy {

    private final NotificationSettings settings;

    /**
     * @param settings master notification switches from configuration
     */
    public ConfigFlagChannelPolicy(NotificationSettings settings) {
        this.settings = settings;
    }

    @Override
    public Set<NotificationChannelType> channelsFor(NotificationContext context) {
        EnumSet<NotificationChannelType> channels = EnumSet.noneOf(NotificationChannelType.class);
        if (settings == null || !settings.isEnabled()) {
            return channels;
        }
        if (settings.isSmsEnabled()) {
            channels.add(NotificationChannelType.SMS);
        }
        if (settings.isEmailEnabled()) {
            channels.add(NotificationChannelType.EMAIL);
        }
        if (settings.isUserEventEnabled()) {
            channels.add(NotificationChannelType.EVENT);
        }
        return channels;
    }
}
