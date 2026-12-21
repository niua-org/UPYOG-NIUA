package org.upyog.family.notification.template;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.persistence.repository.ServiceRequestRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LocalizationMessageTemplateSourceTest {

    @Test
    void resolvesSmsAndEmailCodesFromLocalization() {
        ServiceRequestRepository repository = mock(ServiceRequestRepository.class);
        when(repository.fetchResult(anyString(), any())).thenReturn(Map.of(
                "messages", List.of(
                        Map.of("code", "FAMILY_NOTIFICATION.apply.pending_for_approval", "message", "sms text"),
                        Map.of("code", "FAMILY_NOTIFICATION.apply.pending_for_approval.email", "message", "<h2>subject</h2>email"))));

        NotificationSettings settings = new NotificationSettings();
        settings.setLocalizationHost("http://localhost:8085");
        settings.setLocalizationContextPath("/localization/messages/v1");
        settings.setLocalizationSearchEndpoint("/_search");
        settings.setLocalizationStateLevel(true);
        settings.setLocalizationModule("rainmaker-family");
        settings.setLocalizationLocale("en_IN");
        settings.setLocalizationCodePrefix("FAMILY_NOTIFICATION");
        settings.setLocalizationCacheTtlMillis(60000);

        LocalizationMessageTemplateSource source = new LocalizationMessageTemplateSource(
                repository, settings, new ObjectMapper());
        NotificationContext context = NotificationContext.builder()
                .tenantId("pg.citya")
                .action("APPLY")
                .applicationStatus("PENDING_FOR_APPROVAL")
                .requestInfo(RequestInfo.builder().msgId("20170310130900|en_IN").build())
                .build();

        Optional<String> sms = source.template(context, NotificationChannelType.SMS);
        Optional<String> email = source.template(context, NotificationChannelType.EMAIL);
        Optional<String> event = source.template(context, NotificationChannelType.EVENT);

        assertEquals("sms text", sms.orElseThrow());
        assertEquals("<h2>subject</h2>email", email.orElseThrow());
        assertEquals("sms text", event.orElseThrow());
        assertTrue(source.codeFor(context, NotificationChannelType.EMAIL)
                .endsWith("apply.pending_for_approval.email"));
    }

    @Test
    void rejectsUnsafeLocalizationCodesWithoutJsonPathInjection() {
        ServiceRequestRepository repository = mock(ServiceRequestRepository.class);
        NotificationSettings settings = new NotificationSettings();
        settings.setLocalizationCodePrefix("FAMILY_NOTIFICATION");
        LocalizationMessageTemplateSource source = new LocalizationMessageTemplateSource(
                repository, settings, new ObjectMapper());
        NotificationContext context = NotificationContext.builder()
                .action("APPLY\"")
                .applicationStatus("PENDING")
                .build();
        assertTrue(source.template(context, NotificationChannelType.SMS).isEmpty());
    }
}