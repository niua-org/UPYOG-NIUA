package org.upyog.family.notification.config;

import org.apache.commons.lang3.StringUtils;

/**
 * Controls which family members receive workflow notifications.
 */
public enum NotificationRecipientScope {

    /** Every active member with a reachable channel address. */
    ALL_MEMBERS,

    /** Only the head of family ({@code isHead} or {@code headUserUuid}). */
    HOF,

    /** Head of family plus the workflow actor from {@code RequestInfo.userInfo.uuid}. */
    HOF_AND_APPLICANT;

    /**
     * Parses a property value, defaulting to {@link #ALL_MEMBERS} when blank or unknown.
     *
     * @param value raw property string
     * @return resolved scope
     */
    public static NotificationRecipientScope fromProperty(String value) {
        if (StringUtils.isBlank(value)) {
            return ALL_MEMBERS;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return ALL_MEMBERS;
        }
    }
}