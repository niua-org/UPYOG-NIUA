package org.upyog.family.notification.policy;

import org.upyog.family.notification.model.NotificationChannelType;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Result of reading {@code Channel.channelList} for one module and action.
 */
public final class ChannelSelection {

    private final boolean masterAvailable;
    private final boolean moduleConfigured;
    private final Set<NotificationChannelType> channels;

    private ChannelSelection(boolean masterAvailable, boolean moduleConfigured, Set<NotificationChannelType> channels) {
        this.masterAvailable = masterAvailable;
        this.moduleConfigured = moduleConfigured;
        this.channels = channels == null ? EnumSet.noneOf(NotificationChannelType.class) : EnumSet.copyOf(channels);
    }

    /**
     * MDMS could not be read, so the caller may fall back to configuration flags.
     */
    public static ChannelSelection unavailable() {
        return new ChannelSelection(false, false, EnumSet.noneOf(NotificationChannelType.class));
    }

    /**
     * The master exists but has no rows for this module.
     */
    public static ChannelSelection moduleAbsent() {
        return new ChannelSelection(true, false, EnumSet.noneOf(NotificationChannelType.class));
    }

    /**
     * The module is present. {@code channels} may be empty when this action is not listed.
     */
    public static ChannelSelection selected(Set<NotificationChannelType> channels) {
        return new ChannelSelection(true, true, channels);
    }

    public boolean isMasterAvailable() {
        return masterAvailable;
    }

    public boolean isModuleConfigured() {
        return moduleConfigured;
    }

    public Set<NotificationChannelType> getChannels() {
        return Collections.unmodifiableSet(channels);
    }
}
