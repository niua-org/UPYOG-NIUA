package org.upyog.family.notification.spi;

import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;

import java.util.Set;

/**
 * Decides which channels are allowed for a workflow transition.
 */
public interface ChannelPolicy {

    /**
     * @param context transition being announced
     * @return channels that should be attempted, never {@code null}
     */
    Set<NotificationChannelType> channelsFor(NotificationContext context);
}
