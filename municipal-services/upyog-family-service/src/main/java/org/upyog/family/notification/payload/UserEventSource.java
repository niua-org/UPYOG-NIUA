package org.upyog.family.notification.payload;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Source values accepted by egov-user-events.
 */
public enum UserEventSource {
    WEBAPP,
    MOBILEAPP;

    @Override
    @JsonValue
    public String toString() {
        return name();
    }

    @JsonCreator
    public static UserEventSource fromValue(String value) {
        if (value == null) {
            return null;
        }
        for (UserEventSource source : values()) {
            if (source.name().equalsIgnoreCase(value)) {
                return source;
            }
        }
        return null;
    }
}
