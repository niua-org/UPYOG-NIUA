package org.upyog.family.notification.channel;

import org.junit.jupiter.api.Test;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.model.RenderedNotice;
import org.upyog.family.notification.payload.EmailNotice;
import org.upyog.family.notification.support.KafkaNotificationPublisher;
import org.upyog.family.notification.support.PlaceholderMessageRenderer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EmailNotificationChannelTest {

    @Test
    void splitsHtmlSubjectTheWayTradeLicenseTemplatesDo() {
        EmailNotificationChannel.EmailContent content = EmailNotificationChannel.splitSubject(
                "<h2>Family application FAM-APP-1</h2><p>Approved</p>", "fallback");
        assertEquals("Family application FAM-APP-1", content.subject());
        assertEquals("<p>Approved</p>", content.body());
        assertTrue(content.html());
    }

    @Test
    void usesFallbackSubjectWhenTemplateHasNoHeading() {
        EmailNotificationChannel.EmailContent content = EmailNotificationChannel.splitSubject(
                "Plain text body", "Family application FAM-APP-1");
        assertEquals("Family application FAM-APP-1", content.subject());
        assertEquals("Plain text body", content.body());
        assertFalse(content.html());
    }

    @Test
    void htmlEscapeIsAppliedByOrchestratorForEmailChannel() {
        PlaceholderMessageRenderer renderer = new PlaceholderMessageRenderer();
        String rendered = renderer.render(
                "<h2>Hi {APPLICANT_NAME}</h2><p>Body</p>",
                null,
                org.upyog.family.notification.model.NotificationRecipient.builder()
                        .name("<script>x</script>")
                        .build(),
                true);
        EmailNotificationChannel.EmailContent content = EmailNotificationChannel.splitSubject(rendered, "fallback");
        assertEquals("Hi &lt;script&gt;x&lt;/script&gt;", content.subject());
    }

    @Test
    void publishesOneEmailPerAddress() {
        NotificationSettings settings = new NotificationSettings();
        settings.setEmailTopic("egov.core.notification.email");
        settings.setDefaultEmailSubject("Family application {APPLICATION_NUMBER}");
        KafkaNotificationPublisher publisher = mock(KafkaNotificationPublisher.class);
        EmailNotificationChannel channel = new EmailNotificationChannel(
                settings, publisher, new PlaceholderMessageRenderer());

        channel.dispatch(NotificationContext.builder()
                        .applicationNumber("FAM-APP-1")
                        .placeholders(java.util.Map.of("APPLICATION_NUMBER", "FAM-APP-1"))
                        .build(),
                List.of(new RenderedNotice(
                        NotificationRecipient.builder().emailId("asha@example.com").build(),
                        "Plain body")));

        verify(publisher).publish(org.mockito.ArgumentMatchers.eq("egov.core.notification.email"),
                org.mockito.ArgumentMatchers.argThat(payload -> {
                    EmailNotice notice = (EmailNotice) payload;
                    return "asha@example.com".equals(notice.getEmail().getEmailTo().iterator().next())
                            && "Family application FAM-APP-1".equals(notice.getEmail().getSubject())
                            && "Plain body".equals(notice.getEmail().getBody());
                }));
    }
}
