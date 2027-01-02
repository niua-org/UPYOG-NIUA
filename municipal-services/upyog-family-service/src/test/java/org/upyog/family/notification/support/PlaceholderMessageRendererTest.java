package org.upyog.family.notification.support;

import org.junit.jupiter.api.Test;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.model.NotificationRecipientAudience;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PlaceholderMessageRendererTest {

    private final PlaceholderMessageRenderer renderer = new PlaceholderMessageRenderer();

    @Test
    void replacesApplicationAndRecipientTokens() {
        NotificationContext context = NotificationContext.builder()
                .placeholders(Map.of(
                        "APPLICATION_NUMBER", "FAM-APP-1",
                        "FAMILY_ID", "FAM-1",
                        "STATUS", "APPROVED"))
                .build();
        NotificationRecipient recipient = NotificationRecipient.builder()
                .name("Asha")
                .mobileNumber("9999999999")
                .emailId("asha@example.com")
                .build();

        String rendered = renderer.render(
                "Dear {APPLICANT_NAME}, application {APPLICATION_NUMBER} for {FAMILY_ID} is {STATUS}. Call {MOBILE_NUMBER}.",
                context,
                recipient);

        assertEquals("Dear Asha, application FAM-APP-1 for FAM-1 is APPROVED. Call 9999999999.", rendered);
    }

    @Test
    void blankTemplateStaysBlank() {
        assertEquals("", renderer.render("  ", null, null));
    }

    @Test
    void employeeRecipientWithoutNameDefaultsToUserNotCitizen() {
        String rendered = renderer.render(
                "Hello {APPLICANT_NAME}, action for {EMPLOYEE_NAME}",
                null,
                NotificationRecipient.builder().audience(NotificationRecipientAudience.EMPLOYEE).build());
        assertEquals("Hello User, action for User", rendered);
    }

    @Test
    void escapesPlaceholderValuesWhenRequested() {
        String rendered = renderer.render(
                "<p>Dear {APPLICANT_NAME}</p>",
                null,
                NotificationRecipient.builder().name("<script>alert(1)</script>").build(),
                true);
        assertEquals("<p>Dear &lt;script&gt;alert(1)&lt;/script&gt;</p>", rendered);
        assertFalse(rendered.contains("<script>"));
    }

    @Test
    void nullPlaceholderValuesRenderAsEmpty() {
        String rendered = renderer.render(
                "Call {MOBILE_NUMBER} email {EMAIL}",
                null,
                NotificationRecipient.builder().name("Asha").build());
        assertEquals("Call  email ", rendered);
    }
}