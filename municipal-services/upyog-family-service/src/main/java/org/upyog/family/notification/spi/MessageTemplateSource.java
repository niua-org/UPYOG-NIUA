package org.upyog.family.notification.spi;

import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;

import java.util.Optional;

/**
 * Loads the unrendered message template for a channel.
 */
public interface MessageTemplateSource {

    /**
     * @param context transition being announced
     * @param channel channel the template is for
     * @return template text, or empty when localization has no code for this transition
     */
    Optional<String> template(NotificationContext context, NotificationChannelType channel);
}
