package org.egov.pg.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.CollectionPayment;
import org.egov.pg.models.CollectionPaymentRequest;
import org.egov.pg.models.Refund;
import org.egov.pg.models.RefundRequest;
import org.egov.pg.models.Transaction;
import org.egov.pg.utils.NotificationUtil;
import org.egov.pg.web.models.SMSRequest;
import org.egov.pg.web.models.TransactionRequest;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.lang.reflect.Method;
import java.util.List;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class NotificationServiceTest {

    @Mock
    private AppProperties appProperties;
    @Mock
    private NotificationUtil notificationUtil;

    private NotificationService notificationService;

    @Before
    public void setUp() {
        notificationService = new NotificationService(appProperties, notificationUtil);
    }

    @Test
    public void smsNotificationSkipsWhenUserInfoNullTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        TransactionRequest request = sampleRequest();
        request.getRequestInfo().setUserInfo(null);
        notificationService.smsNotification(request, "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void smsNotificationSkipsWhenUserNotSystemTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        TransactionRequest request = sampleRequest();
        request.getRequestInfo().getUserInfo().setType("CITIZEN");
        notificationService.smsNotification(request, "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void smsNotificationSkipsWhenDisabledTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(false);
        notificationService.smsNotification(sampleRequest(), "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void smsNotificationSkipsSendWhenMessageListEmptyTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsg(anyString(), anyString())).thenReturn(null);
        notificationService.smsNotification(sampleRequest(), "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void smsNotificationSendsWhenSystemUserTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsg(anyString(), anyString())).thenReturn("Paid {amount}");

        notificationService.smsNotification(sampleRequest(), "pg-success");

        ArgumentCaptor<List> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationUtil).sendSMS(captor.capture());
        assertEquals(1, captor.getValue().size());
    }

    @Test
    public void getSmsRequestSkipsBlankMessageTest() {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsg(anyString(), anyString())).thenReturn("   ");
        assertTrue(notificationService.getSmsRequest(sampleRequest(), "topic").isEmpty());
    }

    @Test
    public void getSmsRequestBuildsMessageTest() {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsg(anyString(), anyString())).thenReturn("ok");

        List<SMSRequest> requests = notificationService.getSmsRequest(sampleRequest(), "topic");
        assertEquals(1, requests.size());
        assertEquals("9999999999", requests.get(0).getMobileNumber());
    }

    @Test
    public void getFinalMessageWithoutPlaceholdersTest() throws Exception {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsg(anyString(), anyString())).thenReturn("plain text");
        assertEquals("plain text", invokeGetFinalMessage(sampleRequest(), "FAILURE", "topic"));
    }

    @Test
    public void getFinalMessageReturnsNullWhenTemplateMissingTest() throws Exception {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsg(anyString(), anyString())).thenReturn(null);
        assertEquals(null, invokeGetFinalMessage(sampleRequest(), "FAILURE", "missing-topic"));
    }

    @Test
    public void getFinalMessageReplacesAllPlaceholdersTest() throws Exception {
        when(appProperties.getNotificationHost()).thenReturn("http://notify/");
        when(appProperties.getApplicationPayLink()).thenReturn("pay/$consumerCode/$tenantId/$businessService");
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getBusinessService(any())).thenReturn("PT");
        when(notificationUtil.getShortnerURL(anyString())).thenReturn("http://short/url");

        String template = "Amt {amount} code {consumerCode} id {txnId} reason {Payment failure reason} link {payment link}";
        when(notificationUtil.getCustomizedMsg(anyString(), anyString())).thenReturn(template);

        String result = invokeGetFinalMessage(sampleRequest(), "SUCCESS", "topic");
        assertTrue(result.contains("100"));
        assertTrue(result.contains("CC001"));
        assertTrue(result.contains("TXN1"));
        assertTrue(result.contains("failed-msg"));
        assertTrue(result.contains("http://short/url"));
    }

    private String invokeGetFinalMessage(TransactionRequest request, String status, String topic) throws Exception {
        Method method = NotificationService.class.getDeclaredMethod("getFinalMessage", TransactionRequest.class, String.class, String.class);
        method.setAccessible(true);
        return (String) method.invoke(notificationService, request, status, topic);
    }

    @Test
    public void refundInitiateSmsNotificationSkipsWhenSmsNullOrDisabledTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(null);
        notificationService.refundInitiateSmsNotification(sampleRefundRequest(), "topic");
        when(appProperties.getIsSMSEnable()).thenReturn(false);
        notificationService.refundInitiateSmsNotification(sampleRefundRequest(), "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void refundInitiateSmsNotificationSkipsWhenMessageMissingTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn(null);
        notificationService.refundInitiateSmsNotification(sampleRefundRequest(), "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void refundSuccessSmsNotificationSkipsWhenSmsNullUserOrMessageTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(null);
        notificationService.refundSuccessSmsNotification(samplePaymentRequest(), "topic");

        when(appProperties.getIsSMSEnable()).thenReturn(true);
        CollectionPaymentRequest request = samplePaymentRequest();
        request.getRequestInfo().getUserInfo().setType("CITIZEN");
        notificationService.refundSuccessSmsNotification(request, "topic");

        request.getRequestInfo().getUserInfo().setType("SYSTEM");
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn(null);
        notificationService.refundSuccessSmsNotification(request, "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void refundInitiateSmsNotificationSkipsWhenUserInfoNullTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        RefundRequest request = sampleRefundRequest();
        request.getRequestInfo().setUserInfo(null);
        notificationService.refundInitiateSmsNotification(request, "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void refundInitiateSmsNotificationSkipsWhenRequestInfoNullTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        RefundRequest request = new RefundRequest();
        request.setRefund(Refund.builder().build());
        notificationService.refundInitiateSmsNotification(request, "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void refundSuccessSmsNotificationSkipsWhenUserInfoNullTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        CollectionPaymentRequest request = samplePaymentRequest();
        request.getRequestInfo().setUserInfo(null);
        notificationService.refundSuccessSmsNotification(request, "payment-refund");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void refundSuccessSmsNotificationSkipsWhenUserTypeNullTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        CollectionPaymentRequest request = samplePaymentRequest();
        request.getRequestInfo().getUserInfo().setType(null);
        notificationService.refundSuccessSmsNotification(request, "payment-refund");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void refundSuccessSmsNotificationSkipsWhenRequestInfoNullTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        CollectionPaymentRequest request = CollectionPaymentRequest.builder()
                .payment(CollectionPayment.builder().mobileNumber("9").build())
                .build();
        notificationService.refundSuccessSmsNotification(request, "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void getRefundSuccessSmsRequestBlankMessageTest() {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("");
        assertTrue(notificationService.getRefundSuccessSmsRequest(samplePaymentRequest(), "topic").isEmpty());
    }

    @Test
    public void getRefundSuccessSmsRequestBlankMobileNumberTest() {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("Refund ok");
        CollectionPaymentRequest request = samplePaymentRequest();
        request.getPayment().setMobileNumber("");
        assertTrue(notificationService.getRefundSuccessSmsRequest(request, "topic").isEmpty());
    }

    @Test
    public void refundSuccessSmsNotificationSkipsWhenMobileBlankTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("Refund ok");
        CollectionPaymentRequest request = samplePaymentRequest();
        request.getPayment().setMobileNumber(null);
        notificationService.refundSuccessSmsNotification(request, "payment-refund");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void getRefundFinalMessageReplacesFailureReasonTest() throws Exception {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("failed {Refund failure reason}");
        RefundRequest request = sampleRefundRequest();
        request.getRefund().setGatewayStatusMsg("gateway-msg");
        java.lang.reflect.Method method = NotificationService.class.getDeclaredMethod(
                "getRefundFinalMessage", RefundRequest.class, String.class, String.class);
        method.setAccessible(true);
        String msg = (String) method.invoke(notificationService, request, "FAILURE", "topic");
        assertTrue(msg.contains("gateway-msg"));
    }

    @Test
    public void refundInitiateSmsNotificationSkipsCitizenUserTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        RefundRequest refundRequest = sampleRefundRequest();
        refundRequest.getRequestInfo().getUserInfo().setType("CITIZEN");
        notificationService.refundInitiateSmsNotification(refundRequest, "topic");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void refundInitiateSmsNotificationSendsWhenSystemUserTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("Refund {amount} for {txnId}");

        RefundRequest refundRequest = sampleRefundRequest();
        notificationService.refundInitiateSmsNotification(refundRequest, "update-refund");
        verify(notificationUtil).sendSMS(any());
    }

    @Test
    public void refundSuccessSmsNotificationSendsWhenSystemUserTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(true);
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("Refund done {amount} {txnId}");
        notificationService.refundSuccessSmsNotification(samplePaymentRequest(), "payment-refund");
        verify(notificationUtil).sendSMS(any());
    }

    @Test
    public void getPaymentRefundFinalMessageMissingTemplateTest() throws Exception {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn(null);
        java.lang.reflect.Method method = NotificationService.class.getDeclaredMethod(
                "getPaymentRefundFinalMessage", CollectionPaymentRequest.class, String.class);
        method.setAccessible(true);
        assertEquals(null, method.invoke(notificationService, samplePaymentRequest(), "topic"));
    }

    @Test
    public void refundSuccessSmsNotificationSkipsWhenDisabledTest() {
        when(appProperties.getIsSMSEnable()).thenReturn(false);
        notificationService.refundSuccessSmsNotification(samplePaymentRequest(), "payment-refund");
        verify(notificationUtil, never()).sendSMS(any());
    }

    @Test
    public void getRefundFinalMessageSkipsFailureReasonWhenNullTest() throws Exception {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("msg {Refund failure reason}");
        RefundRequest request = sampleRefundRequest();
        request.getRefund().setGatewayStatusMsg(null);
        java.lang.reflect.Method method = NotificationService.class.getDeclaredMethod(
                "getRefundFinalMessage", RefundRequest.class, String.class, String.class);
        method.setAccessible(true);
        String msg = (String) method.invoke(notificationService, request, "SUCCESS", "topic");
        assertTrue(msg.contains("{Refund failure reason}"));
    }

    @Test
    public void getRefundInitiateSmsRequestBlankMobileTest() {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("msg");
        RefundRequest request = sampleRefundRequest();
        request.getRequestInfo().getUserInfo().setMobileNumber(null);
        assertTrue(notificationService.getRefundInitiateSmsRequest(request, "topic").isEmpty());
    }

    @Test
    public void getRefundInitiateSmsRequestTest() {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("Refund {amount} {txnId} {Refund failure reason}");
        List<SMSRequest> requests = notificationService.getRefundInitiateSmsRequest(sampleRefundRequest(), "topic");
        assertEquals(1, requests.size());
    }

    @Test
    public void getRefundSuccessSmsRequestTest() {
        when(notificationUtil.getLocalizationMessages(anyString(), any(), anyString())).thenReturn("{}");
        when(notificationUtil.getCustomizedMsgByNotificationType(anyString(), anyString(), anyString()))
                .thenReturn("Paid {amount} txn {txnId}");
        List<SMSRequest> requests = notificationService.getRefundSuccessSmsRequest(samplePaymentRequest(), "topic");
        assertEquals(1, requests.size());
    }

    private RefundRequest sampleRefundRequest() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(User.builder().type("SYSTEM").mobileNumber("9999999999").build());
        Refund refund = Refund.builder()
                .tenantId("pb")
                .refundId("RF-1")
                .status(Refund.RefundStatusEnum.SUCCESS)
                .refundAmount(new java.math.BigDecimal("10"))
                .gatewayStatusMsg("reason")
                .build();
        return new RefundRequest(requestInfo, refund);
    }

    private CollectionPaymentRequest samplePaymentRequest() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(User.builder().type("SYSTEM").build());
        CollectionPayment payment = CollectionPayment.builder()
                .tenantId("pb")
                .mobileNumber("9999999999")
                .totalAmountPaid(new java.math.BigDecimal("100"))
                .transactionNumber("TXN-1")
                .build();
        return CollectionPaymentRequest.builder().requestInfo(requestInfo).payment(payment).build();
    }

    private TransactionRequest sampleRequest() {
        org.egov.pg.web.models.User user = org.egov.pg.web.models.User.builder()
                .name("Citizen").mobileNumber("9999999999").tenantId("pb.amritsar").build();
        Transaction transaction = Transaction.builder()
                .txnId("TXN1")
                .txnAmount("100")
                .consumerCode("CC001")
                .txnStatus(Transaction.TxnStatusEnum.FAILURE)
                .txnStatusMsg("failed-msg")
                .tenantId("pb.amritsar")
                .user(user)
                .billId("BILL1")
                .build();
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(User.builder().type("SYSTEM").build());
        return TransactionRequest.builder().requestInfo(requestInfo).transaction(transaction).build();
    }
}