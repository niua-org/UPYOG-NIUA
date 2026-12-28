package org.upyog.family.notification.payload;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Recipient block for egov-user-events. The field name {@code recepient} is the
 * spelling the user-events service persists.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserEventRecipient {

    private List<String> toRoles;
    private List<String> toUsers;
}
