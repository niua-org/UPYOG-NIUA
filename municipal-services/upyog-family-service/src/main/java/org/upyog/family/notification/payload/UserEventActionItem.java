package org.upyog.family.notification.payload;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Click-through action attached to an in-app user event.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserEventActionItem {

    private String actionUrl;
    private String code;
}
