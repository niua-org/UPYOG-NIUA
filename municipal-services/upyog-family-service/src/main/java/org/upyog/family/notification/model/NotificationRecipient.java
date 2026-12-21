package org.upyog.family.notification.model;

import lombok.Builder;
import lombok.Getter;

/**
 * Person who should receive a notification. Any field may be absent; each channel
 * sends only when the address it needs is present.
 */
@Getter
@Builder
public class NotificationRecipient {

    private final String userUuid;
    private final String name;
    private final String mobileNumber;
    private final String emailId;

    /**
     * Distinguishes citizens (family members) from employees (workflow assignees and similar).
     */
    @Builder.Default
    private final NotificationRecipientAudience audience = NotificationRecipientAudience.CITIZEN;
}