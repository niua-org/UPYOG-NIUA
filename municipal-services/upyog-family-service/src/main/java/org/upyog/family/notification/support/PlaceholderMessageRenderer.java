package org.upyog.family.notification.support;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.model.NotificationRecipientAudience;
import org.upyog.family.notification.spi.MessageRenderer;

import java.util.Map;

/**
 * Replaces {@code {TOKEN}} placeholders. Shared tokens come from the context.
 * Recipient tokens ({@code {RECIPIENT_NAME}}, legacy {@code {APPLICANT_NAME}}, {@code {1}},
 * {@code {MOBILE_NUMBER}}, {@code {EMAIL}}) are applied per person.
 */
@Component
public class PlaceholderMessageRenderer implements MessageRenderer {

    @Override
    public String render(String template, NotificationContext context, NotificationRecipient recipient) {
        return render(template, context, recipient, false);
    }

    @Override
    public String render(String template, NotificationContext context, NotificationRecipient recipient,
                         boolean escapePlaceholderValues) {
        if (StringUtils.isBlank(template)) {
            return "";
        }
        String message = template;
        if (context != null) {
            for (Map.Entry<String, String> entry : context.getPlaceholders().entrySet()) {
                message = replace(message, entry.getKey(), entry.getValue(), escapePlaceholderValues);
            }
        }
        if (recipient != null) {
            String name = NotificationRecipientNames.displayName(recipient);
            message = replace(message, "RECIPIENT_NAME", name, escapePlaceholderValues);
            message = replace(message, "APPLICANT_NAME", name, escapePlaceholderValues);
            message = replace(message, "1", name, escapePlaceholderValues);
            message = replace(message, "OWNER_NAME", name, escapePlaceholderValues);
            if (recipient.getAudience() == NotificationRecipientAudience.EMPLOYEE) {
                message = replace(message, "EMPLOYEE_NAME", name, escapePlaceholderValues);
            }
            message = replace(message, "MOBILE_NUMBER", recipient.getMobileNumber(), escapePlaceholderValues);
            message = replace(message, "EMAIL", recipient.getEmailId(), escapePlaceholderValues);
            message = replace(message, "USER_UUID", recipient.getUserUuid(), escapePlaceholderValues);
        }
        return message;
    }

    private static String replace(String message, String token, String value, boolean escape) {
        if (message == null || token == null || !message.contains("{" + token + "}")) {
            return message;
        }
        String substituted = resolvePlaceholderValue(value, escape);
        return message.replace("{" + token + "}", substituted);
    }

    private static String resolvePlaceholderValue(String value, boolean escape) {
        if (value == null) {
            return "";
        }
        return escape ? HtmlUtils.htmlEscape(value) : value;
    }
}