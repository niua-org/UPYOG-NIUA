package org.upyog.family.notification.support;

import org.apache.commons.lang3.StringUtils;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.model.NotificationRecipientAudience;

/**
 * Resolves display names for localization placeholders without mislabeling employees as citizens.
 */
public final class NotificationRecipientNames {

    private NotificationRecipientNames() {
    }

    /**
     * @param recipient notified party
     * @return profile name when present, otherwise a short audience-appropriate default
     */
    public static String displayName(NotificationRecipient recipient) {
        if (recipient == null) {
            return "";
        }
        if (StringUtils.isNotBlank(recipient.getName())) {
            return recipient.getName();
        }
        if (recipient.getAudience() == NotificationRecipientAudience.EMPLOYEE) {
            return "User";
        }
        return "Citizen";
    }
}