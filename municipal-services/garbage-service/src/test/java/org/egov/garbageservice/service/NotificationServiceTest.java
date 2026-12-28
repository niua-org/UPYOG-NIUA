package org.egov.garbageservice.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.kafka.Producer;
import org.egov.garbageservice.util.GrbgConstants;
import org.egov.garbageservice.util.NotificationUtil;
import org.egov.garbageservice.web.models.garbage.ApplicantDetail;
import org.egov.garbageservice.web.models.garbage.GarbageApplication;
import org.egov.garbageservice.web.models.garbage.GarbageRequest;
import org.egov.garbageservice.web.models.garbage.GarbageSpecification;
import org.egov.garbageservice.web.models.notification.SMSRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private Producer producer;

    @Mock
    private GarbageServiceConfig config;

    @Mock
    private NotificationUtil notificationUtil;

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(producer, config, notificationUtil);
        lenient().when(config.getNotificationSmsTopic()).thenReturn("egov.core.notification.sms");
    }

    @Test
    void processApplyNotification_whenTemplatePresent_pushesLocalizedSms() {
        RequestInfo requestInfo = RequestInfo.builder().msgId("1|hi_IN").build();
        GarbageApplication app = ownerApp("GC-AP-1", "9876543210", "Nikhil");
        GarbageRequest request = new GarbageRequest(requestInfo, List.of(app));

        when(notificationUtil.getLocalizationMessages("pg.citya", requestInfo)).thenReturn("{\"messages\":[]}");
        when(notificationUtil.getMessageTemplate(eq(GrbgConstants.NOTIF_APPLY_OWNER), anyString()))
                .thenReturn("Dear {OWNER_NAME}, app {APP_NO}");
        when(notificationUtil.replacePlaceholders(anyString(), anyMap()))
                .thenReturn("Dear Nikhil, app GC-AP-1");

        notificationService.processApplyNotification(request);

        ArgumentCaptor<SMSRequest> smsCaptor = ArgumentCaptor.forClass(SMSRequest.class);
        verify(producer).push(eq("egov.core.notification.sms"), smsCaptor.capture());
        assertThat(smsCaptor.getValue().getMobileNumber()).isEqualTo("9876543210");
        assertThat(smsCaptor.getValue().getMessage()).isEqualTo("Dear Nikhil, app GC-AP-1");
        assertThat(smsCaptor.getValue().getCategory()).isEqualTo(GrbgConstants.NOTIFICATION_CATEGORY_TRANSACTION);
    }

    @Test
    void processApplyNotification_whenTemplateMissing_skipsSms() {
        RequestInfo requestInfo = RequestInfo.builder().msgId("1|en_IN").build();
        GarbageApplication app = ownerApp("GC-AP-1", "9876543210", "Nikhil");
        GarbageRequest request = new GarbageRequest(requestInfo, List.of(app));

        when(notificationUtil.getLocalizationMessages("pg.citya", requestInfo)).thenReturn("{\"messages\":[]}");
        when(notificationUtil.getMessageTemplate(anyString(), anyString())).thenReturn(null);

        notificationService.processApplyNotification(request);

        verify(producer, never()).push(anyString(), any());
    }

    @Test
    void processApprovalNotification_whenTemplatePresent_pushesSms() {
        RequestInfo requestInfo = RequestInfo.builder().msgId("1|en_IN").build();
        GarbageApplication app = ownerApp("GC-AP-2", "9876543210", "Nikhil");

        when(notificationUtil.getLocalizationMessages("pg.citya", requestInfo)).thenReturn("{\"messages\":[]}");
        when(notificationUtil.getMessageTemplate(eq(GrbgConstants.NOTIF_APPROVE), anyString()))
                .thenReturn("Approved {APP_NO}");
        when(notificationUtil.replacePlaceholders(anyString(), anyMap())).thenReturn("Approved GC-AP-2");

        notificationService.processApprovalNotification(app, requestInfo);

        verify(producer).push(eq("egov.core.notification.sms"), any(SMSRequest.class));
    }

    @Test
    void processDisconnectNotification_whenNoMobile_skipsSms() {
        GarbageApplication app = ownerApp("GC-AP-3", null, "Nikhil");

        notificationService.processDisconnectNotification(app, LocalDate.of(2026, 12, 18),
                RequestInfo.builder().msgId("1|en_IN").build());

        verify(producer, never()).push(anyString(), any());
    }

    @Test
    void processReconnectNotification_whenTemplatePresent_pushesSms() {
        RequestInfo requestInfo = RequestInfo.builder().msgId("1|hi_IN").build();
        GarbageApplication app = ownerApp("GC-AP-4", "9876543210", "Nikhil");

        when(notificationUtil.getLocalizationMessages("pg.citya", requestInfo)).thenReturn("{\"messages\":[]}");
        when(notificationUtil.getMessageTemplate(eq(GrbgConstants.NOTIF_RECONNECT), anyString()))
                .thenReturn("Reconnected {PROPERTY_ID}");
        when(notificationUtil.replacePlaceholders(anyString(), anyMap())).thenReturn("Reconnected PG-PT-1");

        notificationService.processReconnectNotification(app, requestInfo);

        verify(producer).push(eq("egov.core.notification.sms"), any(SMSRequest.class));
    }

    @Test
    void processBillGeneratedNotification_whenTemplatePresent_pushesSms() {
        RequestInfo requestInfo = RequestInfo.builder().msgId("1|en_IN").build();
        GarbageApplication app = ownerApp("GC-AP-5", "9876543210", "Nikhil");

        when(notificationUtil.getLocalizationMessages("pg.citya", requestInfo)).thenReturn("{\"messages\":[]}");
        when(notificationUtil.getMessageTemplate(eq(GrbgConstants.NOTIF_BILL), anyString()))
                .thenReturn("Bill {AMOUNT}");
        when(notificationUtil.replacePlaceholders(anyString(), anyMap())).thenReturn("Bill 100.00");

        notificationService.processBillGeneratedNotification(app, new BigDecimal("100.00"), "DECEMBER", requestInfo);

        verify(producer).push(eq("egov.core.notification.sms"), any(SMSRequest.class));
    }

    private GarbageApplication ownerApp(String applicationNo, String mobile, String name) {
        ApplicantDetail applicant = ApplicantDetail.builder()
                .applicantName(name)
                .mobileNumber(mobile)
                .build();
        return GarbageApplication.builder()
                .applicationNo(applicationNo)
                .tenantId("pg.citya")
                .propertyId("PG-PT-1")
                .applicantDetails(Collections.singletonList(applicant))
                .garbageSpecification(GarbageSpecification.builder().propertyType("OWNER").build())
                .build();
    }
}
