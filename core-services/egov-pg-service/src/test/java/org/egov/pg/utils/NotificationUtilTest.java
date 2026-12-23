package org.egov.pg.utils;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.config.AppProperties;
import org.egov.pg.producer.Producer;
import org.egov.pg.repository.ServiceCallRepository;
import org.egov.pg.web.models.SMSRequest;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class NotificationUtilTest {

    @Mock
    private ServiceCallRepository serviceCallRepository;
    @Mock
    private AppProperties appProperties;
    @Mock
    private Producer producer;
    @Mock
    private com.fasterxml.jackson.databind.ObjectMapper mapper;
    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private NotificationUtil notificationUtil;

    private RequestInfo requestInfo;

    @Before
    public void setUp() {
        requestInfo = new RequestInfo();
        requestInfo.setMsgId("1|en_IN");
        when(appProperties.getIsLocalizationStateLevel()).thenReturn(false);
        when(appProperties.getLocalizationHost()).thenReturn("http://localhost/");
        when(appProperties.getLocalizationContextPath()).thenReturn("localization");
        when(appProperties.getLocalizationSearchEndpoint()).thenReturn("/messages");
    }

    @Test
    public void getUriBuildsLocalizationUrlTest() {
        String uri = notificationUtil.getUri("pb.amritsar", requestInfo, "egov-pg");
        assertTrue(uri.contains("tenantId=pb.amritsar"));
        assertTrue(uri.contains("locale=en_IN"));
        assertTrue(uri.contains("module=egov-pg"));
    }

    @Test
    public void getUriUsesStateLevelTenantWhenConfiguredTest() {
        when(appProperties.getIsLocalizationStateLevel()).thenReturn(true);
        String uri = notificationUtil.getUri("pb.amritsar", requestInfo, "egov-pg");
        assertTrue(uri.contains("tenantId=pb"));
    }

    @Test
    public void getCustomizedMsgReadsFromLocalizationJsonTest() {
        String localization = "{\"messages\":[{\"code\":\"PG_NOTIFICATION_SUCCESS\",\"message\":\"Payment done\"}]}";
        String message = notificationUtil.getCustomizedMsg("SUCCESS", localization);
        assertEquals("Payment done", message);
    }

    @Test
    public void getCustomizedMsgReturnsNullWhenCodeMissingTest() {
        assertNull(notificationUtil.getCustomizedMsg("UNKNOWN", "{}"));
    }

    @Test
    public void sendSMSSkipsWhenDisabledTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(false);
        notificationUtil.sendSMS(List.of(SMSRequest.builder().message("m").build()));
        verify(producer, never()).push(anyString(), any());
    }

    @Test
    public void sendSMSPushesWhenEnabledTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        when(appProperties.getSmsNotifTopic()).thenReturn("sms-topic");
        SMSRequest sms = SMSRequest.builder().message("hello").build();
        notificationUtil.sendSMS(Collections.singletonList(sms));
        verify(producer).push(eq("sms-topic"), eq(sms));
    }

    @Test
    public void getShortnerURLReturnsOriginalWhenEmptyResponseTest() {
        when(appProperties.getUrlShortnerHost()).thenReturn("http://short/");
        when(appProperties.getUrlShortnerEndpoint()).thenReturn("shorten");
        when(restTemplate.postForObject(anyString(), any(), eq(String.class))).thenReturn("");
        assertEquals("https://long.url", notificationUtil.getShortnerURL("https://long.url"));
    }

    @Test
    public void getShortnerURLReturnsShortUrlTest() {
        when(appProperties.getUrlShortnerHost()).thenReturn("http://short/");
        when(appProperties.getUrlShortnerEndpoint()).thenReturn("shorten");
        when(restTemplate.postForObject(anyString(), any(), eq(String.class))).thenReturn("https://s.url");
        assertEquals("https://s.url", notificationUtil.getShortnerURL("https://long.url"));
    }

    @Test
    public void getLocalizationMessagesTest() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("messages", Collections.emptyList());
        when(serviceCallRepository.fetchResult(anyString(), eq(requestInfo))).thenReturn(Optional.of(response));
        when(mapper.convertValue(response, LinkedHashMap.class)).thenReturn(new LinkedHashMap<>(response));
        assertTrue(notificationUtil.getLocalizationMessages("pb", requestInfo, "egov-pg").contains("messages"));
    }

    @Test
    public void getLocalizationMessagesEmptyResponseTest() {
        when(serviceCallRepository.fetchResult(anyString(), eq(requestInfo))).thenReturn(Optional.empty());
        assertEquals("{}", notificationUtil.getLocalizationMessages("pb", requestInfo, "egov-pg"));
    }

    @Test
    public void sendSMSSkipsEmptyListWhenEnabledTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        notificationUtil.sendSMS(Collections.emptyList());
        verify(producer, never()).push(anyString(), any());
    }

    @Test
    public void getCustomizedMsgJsonPathExceptionReturnsNullTest() {
        assertNull(notificationUtil.getCustomizedMsg("SUCCESS", "not-json"));
    }

    @Test
    public void getUriUsesDefaultLocaleWhenMsgIdMissingPipeTest() {
        requestInfo.setMsgId("only-id");
        String uri = notificationUtil.getUri("pb.amritsar", requestInfo, "egov-pg");
        assertTrue(uri.contains("locale=en_IN"));
    }

    @Test
    public void getBusinessServiceExtractsServiceTest() {
        when(appProperties.getBillingServiceHost()).thenReturn("http://bill/");
        when(appProperties.getBillingServiceSearchEndpoint()).thenReturn("bill/_search");
        Map<String, Object> bill = new LinkedHashMap<>();
        bill.put("businessService", "PT");
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("Bill", List.of(bill));
        when(serviceCallRepository.fetchResult(anyString(), any())).thenReturn(Optional.of(response));
        when(mapper.convertValue(response, LinkedHashMap.class)).thenReturn(new LinkedHashMap<>(response));

        org.egov.pg.web.models.TransactionRequest request = org.egov.pg.web.models.TransactionRequest.builder()
                .requestInfo(requestInfo)
                .transaction(org.egov.pg.models.Transaction.builder().tenantId("pb").billId("B1").build())
                .build();
        assertEquals("PT", notificationUtil.getBusinessService(request));
    }

    @Test
    public void getBusinessServiceJsonPathExceptionReturnsNullTest() {
        when(appProperties.getBillingServiceHost()).thenReturn("http://bill/");
        when(appProperties.getBillingServiceSearchEndpoint()).thenReturn("bill/_search");
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("Bill", "not-an-array");
        when(serviceCallRepository.fetchResult(anyString(), any())).thenReturn(Optional.of(response));
        when(mapper.convertValue(response, LinkedHashMap.class)).thenReturn(new LinkedHashMap<>(response));

        org.egov.pg.web.models.TransactionRequest request = org.egov.pg.web.models.TransactionRequest.builder()
                .requestInfo(requestInfo)
                .transaction(org.egov.pg.models.Transaction.builder().tenantId("pb").billId("B1").build())
                .build();
        assertNull(notificationUtil.getBusinessService(request));
    }

    @Test
    public void getBusinessServiceReturnsNullWhenMissingTest() {
        when(appProperties.getBillingServiceHost()).thenReturn("http://bill/");
        when(appProperties.getBillingServiceSearchEndpoint()).thenReturn("bill/_search");
        when(serviceCallRepository.fetchResult(anyString(), any())).thenReturn(Optional.empty());

        org.egov.pg.web.models.TransactionRequest request = org.egov.pg.web.models.TransactionRequest.builder()
                .requestInfo(requestInfo)
                .transaction(org.egov.pg.models.Transaction.builder().tenantId("pb").billId("B1").build())
                .build();
        assertNull(notificationUtil.getBusinessService(request));
    }

    @Test
    public void getBusinessServiceReturnsServiceFromBillTest() {
        when(appProperties.getBillingServiceHost()).thenReturn("http://bill/");
        when(appProperties.getBillingServiceSearchEndpoint()).thenReturn("bill/_search");
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("Bill", Collections.singletonList(Collections.singletonMap("businessService", "PT")));
        when(serviceCallRepository.fetchResult(anyString(), any())).thenReturn(Optional.of(response));
        when(mapper.convertValue(response, LinkedHashMap.class)).thenReturn(new LinkedHashMap<>(response));

        org.egov.pg.web.models.TransactionRequest request = org.egov.pg.web.models.TransactionRequest.builder()
                .requestInfo(requestInfo)
                .transaction(org.egov.pg.models.Transaction.builder().tenantId("pb").billId("B1").build())
                .build();
        assertEquals("PT", notificationUtil.getBusinessService(request));
    }

    @Test
    public void getCustomizedMsgHandlesInvalidJsonTest() {
        assertNull(notificationUtil.getCustomizedMsg("SUCCESS", "not-json"));
    }

    @Test
    public void getUriUsesDefaultLocaleWhenMsgIdShortTest() {
        requestInfo.setMsgId("1");
        String uri = notificationUtil.getUri("pb", requestInfo, "egov-pg");
        assertTrue(uri.contains("locale=en_IN"));
    }

    @Test
    public void getUriUsesDefaultLocaleWhenMsgIdBlankTest() {
        requestInfo.setMsgId(" ");
        String uri = notificationUtil.getUri("pb", requestInfo, "egov-pg");
        assertTrue(uri.contains("locale=en_IN"));
    }

    @Test
    public void getCustomizedMsgEmptyMatchListReturnsNullTest() {
        String localization = "{\"messages\":[]}";
        assertNull(notificationUtil.getCustomizedMsg("SUCCESS", localization));
    }

    @Test
    public void getCustomizedMsgClassCastHitsCatchBlockTest() {
        String localization = "{\"messages\":[{\"code\":\"PG_NOTIFICATION_SUCCESS\",\"message\":123}]}";
        assertNull(notificationUtil.getCustomizedMsg("SUCCESS", localization));
    }

    @Test
    public void getCustomizedMsgPathNotFoundReturnsNullTest() {
        String localization = "{\"messages\":[{\"code\":\"OTHER\",\"message\":\"x\"}]}";
        assertNull(notificationUtil.getCustomizedMsg("SUCCESS", localization));
    }

    @Test
    public void getBusinessServiceClassCastHitsCatchBlockTest() {
        when(appProperties.getBillingServiceHost()).thenReturn("http://bill/");
        when(appProperties.getBillingServiceSearchEndpoint()).thenReturn("bill/_search");
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("Bill", Collections.singletonList(Collections.singletonMap("businessService", 99)));
        when(serviceCallRepository.fetchResult(anyString(), any())).thenReturn(Optional.of(response));
        when(mapper.convertValue(response, LinkedHashMap.class)).thenReturn(new LinkedHashMap<>(response));

        org.egov.pg.web.models.TransactionRequest request = org.egov.pg.web.models.TransactionRequest.builder()
                .requestInfo(requestInfo)
                .transaction(org.egov.pg.models.Transaction.builder().tenantId("pb").billId("B1").build())
                .build();
        assertNull(notificationUtil.getBusinessService(request));
    }

    @Test
    public void getCustomizedMsgByNotificationTypeTest() {
        String localization = "{\"messages\":[{\"code\":\"PG_REFUND_NOTIFICATION_SUCCESS\",\"message\":\"Refund ok\"}]}";
        assertEquals("Refund ok",
                notificationUtil.getCustomizedMsgByNotificationType("PG_REFUND_NOTIFICATION", "SUCCESS", localization));
    }

    @Test
    public void getCustomizedMsgByNotificationTypeInvalidJsonTest() {
        assertNull(notificationUtil.getCustomizedMsgByNotificationType("PG_REFUND_NOTIFICATION", "SUCCESS", "bad"));
    }

    @Test
    public void getCustomizedMsgByNotificationTypeEmptyMatchTest() {
        assertNull(notificationUtil.getCustomizedMsgByNotificationType(
                "PG_REFUND_NOTIFICATION", "SUCCESS", "{\"messages\":[]}"));
    }

    @Test
    public void getCustomizedMsgByNotificationTypeMissingMessageFieldTest() {
        String localization = "{\"messages\":[{\"code\":\"PG_REFUND_NOTIFICATION_SUCCESS\"}]}";
        assertNull(notificationUtil.getCustomizedMsgByNotificationType(
                "PG_REFUND_NOTIFICATION", "SUCCESS", localization));
    }

    @Test
    public void getCustomizedMsgByNotificationTypeNullMessageValueTest() {
        String localization = "{\"messages\":[{\"code\":\"PG_REFUND_NOTIFICATION_SUCCESS\",\"message\":null}]}";
        assertNull(notificationUtil.getCustomizedMsgByNotificationType(
                "PG_REFUND_NOTIFICATION", "SUCCESS", localization));
    }

    @Test
    public void getCustomizedMsgByNotificationTypeNoMatchingCodeTest() {
        String localization = "{\"messages\":[{\"code\":\"PG_OTHER\",\"message\":\"Other\"}]}";
        assertNull(notificationUtil.getCustomizedMsgByNotificationType(
                "PG_REFUND_NOTIFICATION", "SUCCESS", localization));
    }

    @Test
    public void getCustomizedMsgByNotificationTypeNonStringMessageTest() {
        String localization = "{\"messages\":[{\"code\":\"PG_REFUND_NOTIFICATION_SUCCESS\",\"message\":99}]}";
        assertNull(notificationUtil.getCustomizedMsgByNotificationType(
                "PG_REFUND_NOTIFICATION", "SUCCESS", localization));
    }

    @Test
    public void getBusinessServiceReturnsNullWhenJsonPathFailsTest() {
        when(appProperties.getBillingServiceHost()).thenReturn("http://bill/");
        when(appProperties.getBillingServiceSearchEndpoint()).thenReturn("bill/_search");
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("unexpected", "shape");
        when(serviceCallRepository.fetchResult(anyString(), any())).thenReturn(Optional.of(response));
        when(mapper.convertValue(response, LinkedHashMap.class)).thenReturn(new LinkedHashMap<>(response));

        org.egov.pg.web.models.TransactionRequest request = org.egov.pg.web.models.TransactionRequest.builder()
                .requestInfo(requestInfo)
                .transaction(org.egov.pg.models.Transaction.builder().tenantId("pb").billId("B1").build())
                .build();
        assertNull(notificationUtil.getBusinessService(request));
    }
}