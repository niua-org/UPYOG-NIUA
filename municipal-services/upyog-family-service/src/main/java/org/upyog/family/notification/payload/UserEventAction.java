package org.upyog.family.notification.payload;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Action list on an in-app user event.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserEventAction {

    private List<UserEventActionItem> actionUrls;
}
