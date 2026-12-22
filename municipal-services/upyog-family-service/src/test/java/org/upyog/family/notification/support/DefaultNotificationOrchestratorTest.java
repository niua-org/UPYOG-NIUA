package org.upyog.family.notification.support;

import org.junit.jupiter.api.Test;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.model.RenderedNotice;
import org.upyog.family.notification.spi.ChannelPolicy;
import org.upyog.family.notification.spi.MessageTemplateSource;
import org.upyog.family.notification.spi.NotificationChannel;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DefaultNotificationOrchestratorTest {

    @Test
    void dispatchesOnlyChannelsThatHaveATemplate() {
        ChannelPolicy policy = context -> EnumSet.of(NotificationChannelType.SMS, NotificationChannelType.EMAIL);
        MessageTemplateSource templates = mock(MessageTemplateSource.class);
        when(templates.template(any(), eq(NotificationChannelType.SMS))).thenReturn(Optional.of("Hello {APPLICANT_NAME}"));
        when(templates.template(any(), eq(NotificationChannelType.EMAIL))).thenReturn(Optional.empty());

        AtomicInteger smsSent = new AtomicInteger();
        NotificationChannel sms = new NotificationChannel() {
            @Override
            public NotificationChannelType type() {
                return NotificationChannelType.SMS;
            }

            @Override
            public void dispatch(NotificationContext context, List<RenderedNotice> notices) {
                smsSent.incrementAndGet();
                assertEquals("Hello Asha", notices.get(0).getMessage());
            }
        };

        NotificationSettings settings = new NotificationSettings();
        DefaultNotificationOrchestrator orchestrator = new DefaultNotificationOrchestrator(
                policy, templates, new PlaceholderMessageRenderer(), List.of(sms), settings);

        orchestrator.notify(NotificationContext.builder()
                .action("APPLY")
                .applicationStatus("PENDING_FOR_APPROVAL")
                .applicationNumber("FAM-APP-1")
                .recipients(List.of(NotificationRecipient.builder().name("Asha").mobileNumber("9999999999").build()))
                .build());

        assertEquals(1, smsSent.get());
    }
}