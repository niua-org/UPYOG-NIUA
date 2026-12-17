package org.upyog.family.notification.spi;

import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;

/**
 * Substitutes application and recipient tokens inside a localization template.
 */
public interface MessageRenderer {

    /**
     * @param template localization template, possibly containing {@code {TOKEN}} placeholders
     * @param context  shared application values
     * @param recipient recipient-specific values such as name and mobile
     * @return rendered message; empty when {@code template} is blank
     */
    String render(String template, NotificationContext context, NotificationRecipient recipient);

    /**
     * @param template localization template, possibly containing {@code {TOKEN}} placeholders
     * @param context  shared application values
     * @param recipient recipient-specific values such as name and mobile
     * @param escapePlaceholderValues when {@code true}, HTML-escape substituted values (not the template markup)
     * @return rendered message; empty when {@code template} is blank
     */
    default String render(String template, NotificationContext context, NotificationRecipient recipient,
                          boolean escapePlaceholderValues) {
        return render(template, context, recipient);
    }
}