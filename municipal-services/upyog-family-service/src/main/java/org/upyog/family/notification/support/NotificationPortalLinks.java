package org.upyog.family.notification.support;

import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationContext;

/**
 * Resolves the citizen portal link placeholder from the same property as in-app user-event view links.
 */
public final class NotificationPortalLinks {

    private NotificationPortalLinks() {
    }

    /**
     * Builds {@link org.upyog.family.notification.NotificationPlaceholderKeys#PORTAL_LINK} using
     * {@link NotificationSettings#getViewApplicationLink()} and the family identifiers on {@code context}.
     *
     * @param settings notification configuration including UI host and view link template
     * @param context  transition with reference id, application number, and tenant
     * @return absolute or root-relative portal URL
     */
    public static String portalLink(NotificationSettings settings, NotificationContext context) {
        return NotificationUiLinks.resolveViewLink(settings, settings.getViewApplicationLink(), context);
    }
}