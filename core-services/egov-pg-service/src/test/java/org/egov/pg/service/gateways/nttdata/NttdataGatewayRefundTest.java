package org.egov.pg.service.gateways.nttdata;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.pg.models.Refund;
import org.egov.pg.service.EnrichmentService;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static junit.framework.TestCase.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class NttdataGatewayRefundTest {

    private static final String DECRYPT_KEY = "75AEF0FA1B94B3C10D4F5B268F757F11";

    @Mock
    private EnrichmentService enrichmentService;

    private NttdataGateway gateway;
    private ObjectMapper objectMapper;

    @Before
    public void setUp() {
        objectMapper = new ObjectMapper();
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.nttdataEnv());
        gateway = new NttdataGateway(mock(org.springframework.web.client.RestTemplate.class), objectMapper,
                environment, enrichmentService);
    }

    @Test
    public void initiateRefundSuccessTest() throws Exception {
        Refund request = Refund.builder()
                .refundId("RF-1")
                .originalTxnId("TXN-1")
                .refundAmount(new BigDecimal("100"))
                .build();
        when(enrichmentService.enrichRefundTransaction(any(), anyString()))
                .thenReturn(new RefundTransaction());

        String json = successRefundJson("OTS0000", 100.0);
        String enc = AuthEncryption.getAuthEncrypted(json, DECRYPT_KEY);
        String serverResp = "encData=" + enc + "&merchId=317156";

        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.processRefund(anyString(), anyString(), anyString()))
                    .thenReturn(serverResp);
            Refund result = gateway.initiateRefund(request);
            assertEquals(Refund.RefundStatusEnum.SUCCESS, result.getStatus());
        }
    }

    @Test
    public void initiateRefundPendingAndFailureTest() throws Exception {
        Refund request = Refund.builder().refundId("RF-2").originalTxnId("TXN-2").refundAmount(new BigDecimal("50")).build();
        when(enrichmentService.enrichRefundTransaction(any(), anyString())).thenReturn(new RefundTransaction());

        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            String pendingJson = successRefundJson("OTS0551", 50.0);
            String encPending = AuthEncryption.getAuthEncrypted(pendingJson, DECRYPT_KEY);
            mocked.when(() -> AipayService.processRefund(anyString(), anyString(), anyString()))
                    .thenReturn("encData=" + encPending + "&merchId=317156");
            Refund pending = gateway.initiateRefund(request);
            assertEquals(Refund.RefundStatusEnum.PENDING, pending.getStatus());

            String failJson = successRefundJson("OTS9999", 50.0);
            String encFail = AuthEncryption.getAuthEncrypted(failJson, DECRYPT_KEY);
            mocked.when(() -> AipayService.processRefund(anyString(), anyString(), anyString()))
                    .thenReturn("encData=" + encFail + "&merchId=317156");
            Refund failed = gateway.initiateRefund(request);
            assertEquals(Refund.RefundStatusEnum.FAILURE, failed.getStatus());
        }
    }

    @Test
    public void initiateRefundOts0001SuccessTest() throws Exception {
        Refund request = Refund.builder().refundId("RF-OTS1").originalTxnId("TXN").refundAmount(new BigDecimal("1")).build();
        when(enrichmentService.enrichRefundTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        String json = successRefundJson("OTS0001", 1.0);
        String serverResp = "encData=" + AuthEncryption.getAuthEncrypted(json, DECRYPT_KEY) + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.processRefund(anyString(), anyString(), anyString())).thenReturn(serverResp);
            assertEquals(Refund.RefundStatusEnum.SUCCESS, gateway.initiateRefund(request).getStatus());
        }
    }

    @Test(expected = CustomException.class)
    public void initiateRefundProcessingExceptionTest() {
        Refund request = Refund.builder().refundId("RF-ERR").build();
        when(enrichmentService.enrichRefundTransaction(any(), anyString())).thenThrow(new RuntimeException("boom"));
        gateway.initiateRefund(request);
    }

    @Test
    public void fetchRefundStatusPendingAndFailureTest() throws Exception {
        Refund current = Refund.builder().refundId("RF-ST").originalTxnId("TXN-ST").refundAmount(new BigDecimal("10")).build();
        when(enrichmentService.enrichRefundStatusTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            String pendingJson = statusRefundJson("OTS0551", "10");
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn("encData=" + AuthEncryption.getAuthEncrypted(pendingJson, DECRYPT_KEY) + "&merchId=317156");
            assertEquals(Refund.RefundStatusEnum.PENDING, gateway.fetchRefundStatus(current).getStatus());

            String failJson = statusRefundJson("OTS9999", "10");
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn("encData=" + AuthEncryption.getAuthEncrypted(failJson, DECRYPT_KEY) + "&merchId=317156");
            assertEquals(Refund.RefundStatusEnum.FAILURE, gateway.fetchRefundStatus(current).getStatus());
        }
    }

    @Test(expected = CustomException.class)
    public void initiateRefundNullServerResponseTest() {
        Refund request = Refund.builder().refundId("RF-NULLR").build();
        when(enrichmentService.enrichRefundTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.processRefund(anyString(), anyString(), anyString())).thenReturn(null);
            gateway.initiateRefund(request);
        }
    }

    @Test(expected = CustomException.class)
    public void initiateRefundInvalidEncDataPrefixTest() {
        Refund request = Refund.builder().refundId("RF-PFX").originalTxnId("TXN").build();
        when(enrichmentService.enrichRefundTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.processRefund(anyString(), anyString(), anyString()))
                    .thenReturn("merchId=317156&encData=abc");
            gateway.initiateRefund(request);
        }
    }

    @Test
    public void transformRefundStatusResponseLowercasePendingStatusTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue(
                "{\"payInstrument\":{\"responseDetails\":{\"statusCode\":\"ots0551\",\"message\":\"P\"}}}",
                RefundResponseParser.class);
        Refund result = (Refund) method.invoke(gateway, parser, Refund.builder().build());
        assertEquals(Refund.RefundStatusEnum.PENDING, result.getStatus());
    }

    @Test
    public void transformRawRefundResponseOts0001SuccessTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawRefundResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue(successRefundJson("OTS0001", 7.0), RefundResponseParser.class);
        Refund request = Refund.builder().refundId("RF-1").originalTxnId("TXN").build();
        Refund result = (Refund) method.invoke(gateway, parser, request);
        assertEquals(Refund.RefundStatusEnum.SUCCESS, result.getStatus());
    }

    @Test
    public void transformRawRefundResponsePendingViaReflectionTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawRefundResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        String json = successRefundJson("OTS0551", 3.0);
        RefundResponseParser parser = objectMapper.readValue(json, RefundResponseParser.class);
        Refund request = Refund.builder().refundId("RF-PEND").originalTxnId("TXN").refundAmount(new BigDecimal("3")).build();
        Refund result = (Refund) method.invoke(gateway, parser, request);
        assertEquals(Refund.RefundStatusEnum.PENDING, result.getStatus());
    }

    @Test
    public void fetchRefundStatusWithEmptyRefundStatusListTest() throws Exception {
        Refund current = Refund.builder().refundId("RF-EMPTY-ST").refundAmount(new BigDecimal("2")).build();
        when(enrichmentService.enrichRefundStatusTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS0000\", \"message\": \"OK\"},\n"
                + "  \"payDetails\": {\"atomTxnId\": \"88\"},\n"
                + "  \"refundStatusDetails\": {\"refundDetails\": [{\"refundStatus\": []}]}\n"
                + " }\n"
                + "}";
        String serverResp = "encData=" + AuthEncryption.getAuthEncrypted(json, DECRYPT_KEY) + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(serverResp);
            assertEquals(Refund.RefundStatusEnum.SUCCESS, gateway.fetchRefundStatus(current).getStatus());
        }
    }

    @Test(expected = CustomException.class)
    public void initiateRefundInvalidServerResponseTest() {
        Refund request = Refund.builder().refundId("RF-3").originalTxnId("TXN-3").build();
        when(enrichmentService.enrichRefundTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.processRefund(anyString(), anyString(), anyString()))
                    .thenReturn("bad-response");
            gateway.initiateRefund(request);
        }
    }

    @Test
    public void fetchRefundStatusSuccessTest() throws Exception {
        Refund current = Refund.builder()
                .id("id-1")
                .refundId("RF-4")
                .originalTxnId("TXN-4")
                .tenantId("pb")
                .refundAmount(new BigDecimal("75"))
                .build();
        when(enrichmentService.enrichRefundStatusTransaction(any(), anyString()))
                .thenReturn(new RefundTransaction());

        String json = statusRefundJson("OTS0000", "75");
        String enc = AuthEncryption.getAuthEncrypted(json, DECRYPT_KEY);
        String serverResp = "encData=" + enc + "&merchId=317156";

        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(serverResp);
            Refund result = gateway.fetchRefundStatus(current);
            assertEquals(Refund.RefundStatusEnum.SUCCESS, result.getStatus());
        }
    }

    @Test
    public void initiateRefundFailureWithoutPayDetailsAmountTest() throws Exception {
        Refund request = Refund.builder().refundId("RF-NOAMT").originalTxnId("TXN").refundAmount(new BigDecimal("5")).build();
        when(enrichmentService.enrichRefundTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS9999\", \"description\": \"fail\"},\n"
                + "  \"payDetails\": {}\n"
                + " }\n"
                + "}";
        String serverResp = "encData=" + AuthEncryption.getAuthEncrypted(json, DECRYPT_KEY) + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.processRefund(anyString(), anyString(), anyString())).thenReturn(serverResp);
            Refund result = gateway.initiateRefund(request);
            assertEquals(Refund.RefundStatusEnum.FAILURE, result.getStatus());
            assertEquals(new BigDecimal("5"), result.getRefundAmount());
        }
    }

    @Test
    public void fetchRefundStatusWithoutNestedRefundDetailsTest() throws Exception {
        Refund current = Refund.builder().refundId("RF-BARE").originalTxnId("TXN").refundAmount(new BigDecimal("1")).build();
        when(enrichmentService.enrichRefundStatusTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS0000\", \"message\": \"OK\"},\n"
                + "  \"payDetails\": {\"atomTxnId\": \"9\"}\n"
                + " }\n"
                + "}";
        String serverResp = "encData=" + AuthEncryption.getAuthEncrypted(json, DECRYPT_KEY) + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(serverResp);
            assertEquals(Refund.RefundStatusEnum.SUCCESS, gateway.fetchRefundStatus(current).getStatus());
        }
    }

    @Test(expected = CustomException.class)
    public void initiateRefundNullParserResponseTest() throws Exception {
        Refund request = Refund.builder().refundId("RF-NULL").originalTxnId("TXN").build();
        when(enrichmentService.enrichRefundTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        String json = "{}";
        String serverResp = "encData=" + AuthEncryption.getAuthEncrypted(json, DECRYPT_KEY) + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.processRefund(anyString(), anyString(), anyString())).thenReturn(serverResp);
            gateway.initiateRefund(request);
        }
    }

    @Test(expected = CustomException.class)
    public void fetchRefundStatusNullPayInstrumentTest() throws Exception {
        Refund current = Refund.builder().refundId("RF-NULLPI").build();
        when(enrichmentService.enrichRefundStatusTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        String json = "{}";
        String serverResp = "encData=" + AuthEncryption.getAuthEncrypted(json, DECRYPT_KEY) + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(serverResp);
            gateway.fetchRefundStatus(current);
        }
    }

    @Test
    public void fetchRefundStatusParsesNestedDetailsAndHandlesMissingPayDetailsTest() throws Exception {
        Refund current = Refund.builder()
                .id("id-pd")
                .refundId("RF-PD")
                .originalTxnId("TXN-PD")
                .refundAmount(new BigDecimal("12"))
                .build();
        when(enrichmentService.enrichRefundStatusTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS0000\", \"message\": \"OK\"},\n"
                + "  \"refundStatusDetails\": {\"refundDetails\": [{\"refundStatus\": [{\"refundAmt\": \"12\"}]}]}\n"
                + " }\n"
                + "}";
        String serverResp = "encData=" + AuthEncryption.getAuthEncrypted(json, DECRYPT_KEY) + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(serverResp);
            Refund result = gateway.fetchRefundStatus(current);
            assertEquals(Refund.RefundStatusEnum.SUCCESS, result.getStatus());
            assertEquals(new BigDecimal("12"), result.getRefundAmount());
        }
    }

    @Test
    public void transformRawRefundResponseFailureWithPayDetailsNoAmountTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawRefundResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS9999\", \"description\": \"fail\"},\n"
                + "  \"payDetails\": {\"atomTxnId\": \"9\"}\n"
                + " }\n"
                + "}";
        RefundResponseParser parser = objectMapper.readValue(json, RefundResponseParser.class);
        Refund request = Refund.builder().refundAmount(new BigDecimal("2")).build();
        Refund result = (Refund) method.invoke(gateway, parser, request);
        assertEquals(0, result.getRefundAmount().compareTo(new BigDecimal("2")));
    }

    @Test
    public void transformRawRefundResponseFailureWithoutPayDetailsNodeTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawRefundResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS9999\", \"description\": \"fail\"}\n"
                + " }\n"
                + "}";
        RefundResponseParser parser = objectMapper.readValue(json, RefundResponseParser.class);
        Refund request = Refund.builder().refundId("RF-NPD").refundAmount(new BigDecimal("4")).build();
        Refund result = (Refund) method.invoke(gateway, parser, request);
        assertEquals(Refund.RefundStatusEnum.FAILURE, result.getStatus());
        assertEquals(0, result.getRefundAmount().compareTo(new BigDecimal("4")));
    }

    @Test
    public void transformRawRefundResponseFailureUsesRequestAmountTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawRefundResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS9999\", \"description\": \"fail\"},\n"
                + "  \"payDetails\": {}\n"
                + " }\n"
                + "}";
        RefundResponseParser parser = objectMapper.readValue(json, RefundResponseParser.class);
        Refund request = Refund.builder().refundId("RF-F").originalTxnId("TXN").refundAmount(new BigDecimal("9")).build();
        Refund result = (Refund) method.invoke(gateway, parser, request);
        assertEquals(Refund.RefundStatusEnum.FAILURE, result.getStatus());
        assertEquals(new BigDecimal("9"), result.getRefundAmount());
    }

    @Test
    public void transformRefundStatusResponseFailureViaReflectionTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue(statusRefundJson("OTS9999", "1"), RefundResponseParser.class);
        Refund current = Refund.builder().refundId("RF-F2").refundAmount(new BigDecimal("1")).build();
        Refund result = (Refund) method.invoke(gateway, parser, current);
        assertEquals(Refund.RefundStatusEnum.FAILURE, result.getStatus());
    }

    @Test(expected = CustomException.class)
    public void transformRefundStatusResponseNullPayInstrumentTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue("{\"payInstrument\":null}", RefundResponseParser.class);
        try {
            method.invoke(gateway, parser, Refund.builder().build());
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    @Test(expected = CustomException.class)
    public void transformRefundStatusResponseNullParserTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        try {
            method.invoke(gateway, null, Refund.builder().build());
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    @Test
    public void transformRefundStatusResponseSuccessSetsGatewayTxnIdTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue(statusRefundJson("OTS0000", "42"), RefundResponseParser.class);
        Refund current = Refund.builder().refundId("RF-GW").refundAmount(new BigDecimal("1")).build();
        Refund result = (Refund) method.invoke(gateway, parser, current);
        assertEquals("123", result.getGatewayTxnId());
        assertEquals(new BigDecimal("42"), result.getRefundAmount());
    }

    @Test
    public void transformRefundStatusResponsePendingViaReflectionTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue(statusRefundJson("OTS0551", "5"), RefundResponseParser.class);
        Refund current = Refund.builder().refundId("RF-R").refundAmount(new BigDecimal("5")).build();
        Refund result = (Refund) method.invoke(gateway, parser, current);
        assertEquals(Refund.RefundStatusEnum.PENDING, result.getStatus());
    }

    @Test(expected = CustomException.class)
    public void fetchRefundStatusNullServerResponseTest() {
        Refund current = Refund.builder().refundId("RF-NULLSRV").build();
        when(enrichmentService.enrichRefundStatusTransaction(any(), anyString())).thenReturn(new RefundTransaction());
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(null);
            gateway.fetchRefundStatus(current);
        }
    }

    @Test
    public void transformRefundStatusResponseNullRefundStatusArrayTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue(
                "{\"payInstrument\":{\"responseDetails\":{\"statusCode\":\"OTS0000\",\"message\":\"OK\"},"
                        + "\"payDetails\":{\"atomTxnId\":\"3\"},"
                        + "\"refundStatusDetails\":{\"refundDetails\":[{\"refundStatus\":null}]}}}",
                RefundResponseParser.class);
        Refund result = (Refund) method.invoke(gateway, parser, Refund.builder().refundAmount(new BigDecimal("8")).build());
        assertEquals(Refund.RefundStatusEnum.SUCCESS, result.getStatus());
    }

    @Test
    public void transformRefundStatusResponseEmptyRefundDetailsListTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue(
                "{\"payInstrument\":{\"responseDetails\":{\"statusCode\":\"OTS0551\",\"message\":\"P\"},"
                        + "\"refundStatusDetails\":{\"refundDetails\":[]}}}",
                RefundResponseParser.class);
        Refund result = (Refund) method.invoke(gateway, parser, Refund.builder().refundAmount(new BigDecimal("2")).build());
        assertEquals(Refund.RefundStatusEnum.PENDING, result.getStatus());
    }

    @Test
    public void transformRefundStatusResponseExplicitNullRefundStatusDetailsTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue(
                "{\"payInstrument\":{\"responseDetails\":{\"statusCode\":\"OTS0000\",\"message\":\"OK\"},"
                        + "\"payDetails\":{\"atomTxnId\":\"1\"},\"refundStatusDetails\":null}}",
                RefundResponseParser.class);
        Refund current = Refund.builder().refundAmount(new BigDecimal("3")).build();
        Refund result = (Refund) method.invoke(gateway, parser, current);
        assertEquals(new BigDecimal("3"), result.getRefundAmount());
    }

    @Test
    public void transformRawRefundResponseFailureWithEmptyPayDetailsTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawRefundResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS9999\", \"description\": \"fail\"},\n"
                + "  \"payDetails\": {}\n"
                + " }\n"
                + "}";
        RefundResponseParser parser = objectMapper.readValue(json, RefundResponseParser.class);
        Refund request = Refund.builder().refundAmount(new BigDecimal("6")).build();
        Refund result = (Refund) method.invoke(gateway, parser, request);
        assertEquals(0, result.getRefundAmount().compareTo(new BigDecimal("6")));
    }

    @Test
    public void transformRefundStatusResponseWithoutRefundStatusDetailsTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS0000\", \"message\": \"OK\"},\n"
                + "  \"payDetails\": {\"atomTxnId\": \"1\"}\n"
                + " }\n"
                + "}";
        RefundResponseParser parser = objectMapper.readValue(json, RefundResponseParser.class);
        Refund current = Refund.builder().refundAmount(new BigDecimal("5")).build();
        Refund result = (Refund) method.invoke(gateway, parser, current);
        assertEquals(new BigDecimal("5"), result.getRefundAmount());
    }

    @Test
    public void transformRefundStatusResponseNullRefundAmtUsesCurrentTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        String json = "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"OTS0000\", \"message\": \"OK\"},\n"
                + "  \"payDetails\": {\"atomTxnId\": \"7\"},\n"
                + "  \"refundStatusDetails\": {\"refundDetails\": [{\"refundStatus\": [{\"refundAmt\": null}]}]}\n"
                + " }\n"
                + "}";
        RefundResponseParser parser = objectMapper.readValue(json, RefundResponseParser.class);
        Refund current = Refund.builder().refundAmount(new BigDecimal("11")).build();
        Refund result = (Refund) method.invoke(gateway, parser, current);
        assertEquals(new BigDecimal("11"), result.getRefundAmount());
    }

    @Test(expected = CustomException.class)
    public void transformRawRefundResponseNullParserTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawRefundResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        try {
            method.invoke(gateway, null, Refund.builder().build());
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    @Test
    public void transformRefundStatusResponseNullRefundDetailsListTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRefundStatusResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = objectMapper.readValue(
                "{\"payInstrument\":{\"responseDetails\":{\"statusCode\":\"OTS0000\",\"message\":\"OK\"},"
                        + "\"payDetails\":{\"atomTxnId\":\"9\"},"
                        + "\"refundStatusDetails\":{\"refundDetails\":null}}}",
                RefundResponseParser.class);
        Refund result = (Refund) method.invoke(gateway, parser, Refund.builder().refundAmount(new BigDecimal("4")).build());
        assertEquals(new BigDecimal("4"), result.getRefundAmount());
    }

    @Test(expected = CustomException.class)
    public void transformRawRefundResponseNullInstrumentTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawRefundResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        RefundResponseParser parser = new RefundResponseParser();
        try {
            method.invoke(gateway, parser, Refund.builder().build());
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    @Test
    public void transformRawRefundResponseFailureWithExplicitRefundAmountTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawRefundResponse", RefundResponseParser.class, Refund.class);
        method.setAccessible(true);
        String json = successRefundJson("OTS9999", 15.0);
        RefundResponseParser parser = objectMapper.readValue(json, RefundResponseParser.class);
        Refund request = Refund.builder().refundId("RF-EXP").refundAmount(new BigDecimal("15")).build();
        Refund result = (Refund) method.invoke(gateway, parser, request);
        assertEquals(0, result.getRefundAmount().compareTo(new BigDecimal("15")));
    }

    @Test(expected = CustomException.class)
    public void fetchRefundStatusInvalidResponseTest() {
        Refund current = Refund.builder().refundId("RF-5").build();
        when(enrichmentService.enrichRefundStatusTransaction(any(), anyString()))
                .thenReturn(new RefundTransaction());
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn("invalid");
            gateway.fetchRefundStatus(current);
        }
    }

  @Test
    public void processRefundHttpEndpointTest() throws Exception {
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            byte[] body = "encData=abc&merchId=317156".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
            String result = AipayService.processRefund("317156", "enc", url);
            assertEquals("encData=abc&merchId=317156", result);
        } finally {
            server.stop(0);
        }
    }

    private String successRefundJson(String statusCode, double amount) {
        return "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"" + statusCode + "\", \"message\": \"OK\", \"description\": \"desc\"},\n"
                + "  \"payDetails\": {\"atomTxnId\": \"123\", \"totalRefundAmount\": " + amount + "}\n"
                + " }\n"
                + "}";
    }

    private String statusRefundJson(String statusCode, String amount) {
        return "{\n"
                + " \"payInstrument\": {\n"
                + "  \"responseDetails\": {\"statusCode\": \"" + statusCode + "\", \"message\": \"OK\"},\n"
                + "  \"payDetails\": {\"atomTxnId\": \"123\"},\n"
                + "  \"refundStatusDetails\": {\"refundDetails\": [{\"refundStatus\": [{\"refundAmt\": \"" + amount + "\"}]}]}\n"
                + " }\n"
                + "}";
    }
}