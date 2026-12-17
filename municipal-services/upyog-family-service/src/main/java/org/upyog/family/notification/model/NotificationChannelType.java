package org.upyog.family.notification.model;

import org.apache.commons.lang3.StringUtils;

import java.util.Locale;
import java.util.Optional;

/**
 * Outbound notification channels resolved from MDMS {@code Channel.channelList}.
 */
public enum NotificationChannelType {

    SMS,
    EMAIL,
    EVENT;

    /**
     * @param name MDMS channel name such as {@code SMS}, {@code EMAIL}, {@code EVENT}, or {@code USEREVENT}
     * @return matching type when recognized
     */
    public static Optional<NotificationChannelType> fromName(String name) {
        if (StringUtils.isBlank(name)) {
            return Optional.empty();
        }
        String normalized = name.trim().toUpperCase(Locale.ROOT);
        if ("USEREVENT".equals(normalized) || "USER_EVENT".equals(normalized)) {
            return Optional.of(EVENT);
        }
        try {
            return Optional.of(valueOf(normalized));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}