package org.upyog.family.notification.support;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.spi.MessageRenderer;

import java.util.Map;

/**
 * Replaces {@code {TOKEN}} placeholders. Shared tokens come from the context.
 * Recipient tokens ({@code {APPLICANT_NAME}}, {@code {1}}, {@code {MOBILE_NUMBER}}, {@code {EMAIL}})
 * are applied per person, matching the trade-license owner substitution.
 */
@Component
public class PlaceholderMessageRenderer implements MessageRenderer {

    @Override
    public String render(String template, NotificationContext context, NotificationRecipient recipient) {
        if (StringUtils.isBlank(template)) {
            return "";
        }
        String message = template;
        if (context != null) {
            for (Map.Entry<String, String> entry : context.getPlaceholders().entrySet()) {
                message = replace(message, entry.getKey(), entry.getValue());
            }
        }
        if (recipient != null) {
            String name = StringUtils.defaultIfBlank(recipient.getName(), "Citizen");
            message = replace(message, "APPLICANT_NAME", name);
            message = replace(message, "1", name);
            message = replace(message, "OWNER_NAME", name);
            message = replace(message, "MOBILE_NUMBER", recipient.getMobileNumber());
            message = replace(message, "EMAIL", recipient.getEmailId());
            message = replace(message, "USER_UUID", recipient.getUserUuid());
        }
        return message;
    }

    private static String replace(String message, String token, String value) {
        if (message == null || token == null || !message.contains("{" + token + "}")) {
            return message;
        }
        return message.replace("{" + token + "}", value == null ? "" : value);
    }
}
