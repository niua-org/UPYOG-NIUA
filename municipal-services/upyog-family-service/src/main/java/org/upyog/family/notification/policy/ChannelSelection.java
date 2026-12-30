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
        this.channels = copyChannels(channels);
    }

    private static Set<NotificationChannelType> copyChannels(Set<NotificationChannelType> channels) {
        if (channels == null || channels.isEmpty()) {
            return EnumSet.noneOf(NotificationChannelType.class);
        }
        if (channels instanceof EnumSet<?>) {
            @SuppressWarnings("unchecked")
            EnumSet<NotificationChannelType> enumChannels = (EnumSet<NotificationChannelType>) channels;
            return EnumSet.copyOf(enumChannels);
        }
        return EnumSet.copyOf(channels);
    }

    /**
     * MDMS could not be read, so the caller may fall back to configuration flags.
     *
     * @return selection indicating master unavailability
     */
    public static ChannelSelection unavailable() {
        return new ChannelSelection(false, false, EnumSet.noneOf(NotificationChannelType.class));
    }

    /**
     * The master exists but has no rows for this module.
     *
     * @return selection indicating an unknown module
     */
    public static ChannelSelection moduleAbsent() {
        return new ChannelSelection(true, false, EnumSet.noneOf(NotificationChannelType.class));
    }

    /**
     * The module is present. {@code channels} may be empty when this action is not listed.
     *
     * @param channels MDMS channel names resolved for the action
     * @return selection with the allowed channels for the action
     */
    public static ChannelSelection selected(Set<NotificationChannelType> channels) {
        return new ChannelSelection(true, true, channels);
    }

    /**
     * @return {@code true} when MDMS returned the channel master (possibly empty for the action)
     */
    public boolean isMasterAvailable() {
        return masterAvailable;
    }

    /**
     * @return {@code true} when at least one row exists for the requested module
     */
    public boolean isModuleConfigured() {
        return moduleConfigured;
    }

    /**
     * @return immutable channel set for the matched action (may be empty)
     */
    public Set<NotificationChannelType> getChannels() {
        return Collections.unmodifiableSet(channels);
    }
}