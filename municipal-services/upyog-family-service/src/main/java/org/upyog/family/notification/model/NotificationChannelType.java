package org.upyog.family.notification.model;

import java.util.Locale;
import java.util.Optional;

/**
 * Outbound channels used by the trade-license notification flow.
 */
public enum NotificationChannelType {
    SMS,
    EMAIL,
    EVENT;

    /**
     * Parses an MDMS channel name. {@code USEREVENT} and {@code INAPP} map to {@link #EVENT}.
     *
     * @param raw channel name from MDMS or configuration
     * @return matching channel, or empty when the name is unknown
     */
    public static Optional<NotificationChannelType> fromName(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if ("USEREVENT".equals(normalized) || "USER_EVENT".equals(normalized) || "INAPP".equals(normalized)) {
            return Optional.of(EVENT);
        }
        try {
            return Optional.of(valueOf(normalized));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
