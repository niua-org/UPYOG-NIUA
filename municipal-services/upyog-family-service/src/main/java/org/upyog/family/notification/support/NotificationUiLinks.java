package org.upyog.family.notification.support;

import org.apache.commons.lang3.StringUtils;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationContext;

/**
 * Builds portal and in-app navigation URLs from configured templates without embedding PII.
 */
public final class NotificationUiLinks {

    private NotificationUiLinks() {
    }

    /**
     * Substitutes supported tokens and prefixes a relative path with {@link NotificationSettings#joinUiPath(String)}.
     *
     * @param settings      notification configuration
     * @param linkTemplate  path or URL template from configuration
     * @param context       transition supplying reference and application identifiers
     * @return absolute URL when a UI host is configured, otherwise a root-relative path
     */
    public static String resolveViewLink(NotificationSettings settings, String linkTemplate, NotificationContext context) {
        String template = StringUtils.defaultString(linkTemplate);
        String link = template
                .replace("$familyId", StringUtils.defaultString(context.getReferenceId()))
                .replace("$applicationNo", StringUtils.defaultString(context.getApplicationNumber()))
                .replace("$tenantId", StringUtils.defaultString(context.getTenantId()))
                .replace("$businessService", StringUtils.defaultString(context.getBusinessService()));
        if (link.startsWith("http://") || link.startsWith("https://")) {
            return link;
        }
        return settings.joinUiPath(link);
    }
}