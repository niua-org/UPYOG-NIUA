package org.upyog.family.notification.payload;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * One in-app event. {@code recepient} keeps the user-events contract spelling.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserEvent {

    private String tenantId;
    private String referenceId;
    private String eventType;
    private String name;
    private String description;
    private UserEventSource source;
    private String postedBy;
    private UserEventRecipient recepient;
    private UserEventAction actions;
}
