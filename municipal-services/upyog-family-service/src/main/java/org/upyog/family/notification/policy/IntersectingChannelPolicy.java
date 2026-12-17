package org.upyog.family.notification.policy;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.spi.ChannelPolicy;

import java.util.Set;

/**
 * Sends a channel only when configuration enables it and MDMS lists it for the action.
 * If the Channel master or this module is missing, configuration is used when
 * {@code notification.mdms.fallback.to.config} is true.
 */
@Component
@Primary
public class IntersectingChannelPolicy implements ChannelPolicy {

    private final ConfigFlagChannelPolicy configFlagChannelPolicy;
    private final MdmsChannelCatalog mdmsChannelCatalog;
    private final NotificationSettings settings;

    /**
     * @param configFlagChannelPolicy configuration channel switches
     * @param mdmsChannelCatalog      MDMS {@code Channel.channelList} reader
     * @param settings                notification configuration (MDMS fallback flag)
     */
    public IntersectingChannelPolicy(ConfigFlagChannelPolicy configFlagChannelPolicy,
                                     MdmsChannelCatalog mdmsChannelCatalog,
                                     NotificationSettings settings) {
        this.configFlagChannelPolicy = configFlagChannelPolicy;
        this.mdmsChannelCatalog = mdmsChannelCatalog;
        this.settings = settings;
    }

    @Override
    public Set<NotificationChannelType> channelsFor(NotificationContext context) {
        Set<NotificationChannelType> configured = configFlagChannelPolicy.channelsFor(context);
        ChannelSelection selection = mdmsChannelCatalog.select(context);
        boolean fallback = settings != null && settings.isMdmsFallbackToConfig();
        return MdmsChannelCatalog.combine(configured, selection, fallback);
    }
}
