package org.egov.pg.service.gateways.paygov;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Transaction;
import org.egov.pg.repository.PgDetailRepository;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.Mockito;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class PayGovGatewayTest {

    @Mock
    private RestTemplate restTemplate;
    @Mock
    private PgDetailRepository pgDetailRepository;

    private PayGovGateway payGovGateway;
    private String secretKey;

    @Before
    public void setUp() {
        Map<String, String> envMap = GatewayTestFixtures.paygovEnv();
        secretKey = envMap.get("paygov.merchant.secret.key");
        Environment environment = GatewayTestFixtures.environmentWith(envMap);
        payGovGateway = new PayGovGateway(restTemplate, environment, new ObjectMapper(), pgDetailRepository);
    }

    @Test
    public void generateRedirectUriWithNullUserUsesPlaceholderTest() {
        Transaction txn = org.mockito.Mockito.mock(Transaction.class);
        org.mockito.Mockito.when(txn.getTxnId()).thenReturn("PG_TXN_001");
        org.mockito.Mockito.when(txn.getTxnAmount()).thenReturn("100");
        org.mockito.Mockito.when(txn.getCallbackUrl()).thenReturn("https://upyog.niua.org/citizen/pay/return");
        org.mockito.Mockito.when(txn.getUser()).thenReturn(null);
        org.mockito.Mockito.when(txn.getModule()).thenReturn("PT");
        org.mockito.Mockito.when(txn.getConsumerCode()).thenReturn("CC001");
        assertNotNull(payGovGateway.generateRedirectURI(txn));
    }

    @Test
    public void generateRedirectUriUsesPlaceholderWhenMobileBlankTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.getUser().setMobileNumber("");
        assertNotNull(payGovGateway.generateRedirectURI(txn));
    }

    @Test
    public void generateRedirectFormDataWithNullUserTest() {
        Transaction txn = org.mockito.Mockito.mock(Transaction.class);
        org.mockito.Mockito.when(txn.getTxnId()).thenReturn("PG_TXN_001");
        org.mockito.Mockito.when(txn.getTxnAmount()).thenReturn("100");
        org.mockito.Mockito.when(txn.getCallbackUrl()).thenReturn("https://upyog.example.org/citizen/return");
        org.mockito.Mockito.when(txn.getUser()).thenReturn(null);
        org.mockito.Mockito.when(txn.getModule()).thenReturn("PT");
        org.mockito.Mockito.when(txn.getConsumerCode()).thenReturn("CC001");
        assertNotNull(payGovGateway.generateRedirectFormData(txn));
    }

    @Test
    public void generateRedirectFormDataWithBlankMobileTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setCallbackUrl("https://upyog.example.org/citizen/return");
        txn.getUser().setMobileNumber(" ");
        assertNotNull(payGovGateway.generateRedirectFormData(txn));
    }

    @Test
    public void metadataAndRedirectUriTest() {
        assertTrue(payGovGateway.isActive());
        assertEquals("paygov", payGovGateway.gatewayName());
        assertEquals("vpc_MerchTxnRef", payGovGateway.transactionIdKeyInResponse());

        URI uri = payGovGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        assertNotNull(uri);
        assertTrue(uri.toString().contains("checksum="));
        assertTrue(uri.toString().contains("orderId=PG_TXN_001"));
    }

    @Test
    public void generateRedirectFormDataTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setCallbackUrl("https://upyog.niua.org/citizen/return?x=1");
        String formData = payGovGateway.generateRedirectFormData(txn);
        assertNotNull(formData);
        assertTrue(formData.contains("orderId"));
    }

    @Test
    public void fetchStatusSuccessResponseTest() {
        String body = buildSignedSuccessResponse();
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));

        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
        assertEquals(PgConstants.TXN_SUCCESS, result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatus404ReturnsFailureTest() {
        String errorJson = "{\"errorCode\":\"404\",\"errorMessage\":\"not found\"}";
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "404", null,
                        errorJson.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        assertEquals("404", result.getGatewayStatusCode());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusRestClientErrorTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(new RestClientException("down"));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test
    public void fetchStatusFailureResponseTest() {
        String message = String.join("|",
                "F",
                "UATMERCHANT",
                "PG_TXN_001",
                "PT001",
                "UPI",
                "pay_REF",
                "400",
                "PAYMENT_DECLINED_A",
                "Payment failed",
                "2020-07-22 17:06:06.366");
        String checksum = PayGovUtils.generateCRC32Checksum(message, secretKey);
        String body = message + "|" + checksum;
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));

        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        assertEquals("Transaction Failed At Aggregator", result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatus408ReturnsFailureTest() {
        String errorJson = "{\"errorCode\":\"408\",\"errorMessage\":\"timeout\"}";
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.REQUEST_TIMEOUT, "408", null,
                        errorJson.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        assertEquals("408", result.getGatewayStatusCode());
    }

    @Test
    public void generateRedirectUriModuleMappingTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setModule("SW");
        URI uri = payGovGateway.generateRedirectURI(txn);
        assertTrue(uri.toString().contains("serviceId=SW001"));
    }

    @Test
    public void generateRedirectUriUsesPlaceholderMobileWhenMissingTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.getUser().setMobileNumber(null);
        URI uri = payGovGateway.generateRedirectURI(txn);
        assertNotNull(uri);
    }

    @Test
    public void generateRedirectUriAllModuleMappingsTest() {
        assertModule("SW", "SW001");
        assertModule("WS", "WS001");
        assertModule("WS001", "WS001");
        assertModule("FSM", "FSM001");
        assertModule("TL", "TL001");
        assertModule("BPA", "BPA001");
        assertModule("PT", "PT001");
        assertModule("XX", "MCS001");
    }

    @Test
    public void generateRedirectFormDataShortAndLongModuleTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setCallbackUrl("https://upyog.niua.org/citizen/return/path");
        txn.setModule("PT");
        assertNotNull(payGovGateway.generateRedirectFormData(txn));
        txn.setModule("ABCDEF");
        assertNotNull(payGovGateway.generateRedirectFormData(txn));
    }

    @Test
    public void fetchStatusInitiatedResponseTest() {
        String message = String.join("|", "I", "UATMERCHANT", "PG_TXN_001", "PT001", "", "ORDER_INITIATED",
                "2020-07-22 10:27:28.312");
        String body = message + "|" + PayGovUtils.generateCRC32Checksum(message, secretKey);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.PENDING, result.getTxnStatus());
    }

    @Test
    public void fetchStatusDeclinedDDefaultMessageTest() {
        String message = String.join("|", "D", "UATMERCHANT", "PG_TXN_001", "PT001", "", "OTHER_CODE",
                "2020-07-22 09:55:56.236");
        String body = message + "|" + PayGovUtils.generateCRC32Checksum(message, secretKey);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(PgConstants.TXN_FAILURE_GATEWAY, result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatusDeclinedDFlagTest() {
        String message = String.join("|", "D", "UATMERCHANT", "PG_TXN_001", "PT001", "", "PAYMENT_DECLINED_M",
                "2020-07-22 09:55:56.236");
        String body = message + "|" + PayGovUtils.generateCRC32Checksum(message, secretKey);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        assertEquals("Transaction Failed At Merchant ", result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatusFailureUsesDefaultStatusMessageTest() {
        String message = String.join("|", "F", "UATMERCHANT", "PG_TXN_001", "PT001", "UPI", "pay_REF", "400",
                "OTHER_DECLINE", "Payment failed", "2020-07-22 17:06:06.366");
        String body = message + "|" + PayGovUtils.generateCRC32Checksum(message, secretKey);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(PgConstants.TXN_FAILURE_GATEWAY, result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatusFailureDeclinedSurepayTest() {
        String message = String.join("|", "F", "UATMERCHANT", "PG_TXN_001", "PT001", "UPI", "pay_REF", "400",
                "PAYMENT_DECLINED_S", "Payment failed", "2020-07-22 17:06:06.366");
        String body = message + "|" + PayGovUtils.generateCRC32Checksum(message, secretKey);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals("Transaction Failed At Surepay", result.getTxnStatusMsg());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusUnknownFlagTest() {
        String message = "Z|UATMERCHANT|PG_TXN_001";
        String body = message + "|" + PayGovUtils.generateCRC32Checksum(message, secretKey);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusNonOkHttpTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>("err", HttpStatus.INTERNAL_SERVER_ERROR));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test(expected = CustomException.class)
    public void fetchStatus404InvalidJsonTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "404", null,
                        "not-json".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test
    public void generateRedirectFormDataLongModuleAndHttpsCallbackTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setCallbackUrl("https://upyog.example.org/citizen/return/my/path");
        txn.setModule("ABCDEF");
        txn.getUser().setMobileNumber("8888888888");
        String json = payGovGateway.generateRedirectFormData(txn);
        assertNotNull(json);
        assertTrue(json.contains("ABCDEF"));
    }

    @Test
    public void generateRedirectFormDataUsesPlaceholderWhenMobileMissingTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setCallbackUrl("https://upyog.example.org/citizen/return");
        txn.getUser().setMobileNumber(null);
        assertNotNull(payGovGateway.generateRedirectFormData(txn));
    }

    @Test(expected = CustomException.class)
    public void generateRedirectFormDataJsonFailureTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setCallbackUrl("https://upyog.example.org/citizen/return");
        try (MockedConstruction<ObjectMapper> ignored = Mockito.mockConstruction(ObjectMapper.class, (mock, context) -> {
            Mockito.when(mock.writeValueAsString(Mockito.any())).thenThrow(new JsonProcessingException("fail") {
            });
        })) {
            payGovGateway.generateRedirectFormData(txn);
        }
    }

    @Test
    public void fetchStatusFailureDeclinedMerchantTest() {
        String message = String.join("|", "F", "UATMERCHANT", "PG_TXN_001", "PT001", "UPI", "pay_REF", "400",
                "PAYMENT_DECLINED_M", "Payment failed", "2020-07-22 17:06:06.366");
        String body = message + "|" + PayGovUtils.generateCRC32Checksum(message, secretKey);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals("Transaction Failed At Merchant ", result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatusDeclinedDAggregatorAndSurepayTest() {
        String dAgg = String.join("|", "D", "UATMERCHANT", "PG_TXN_001", "PT001", "", "PAYMENT_DECLINED_A",
                "2020-07-22 09:55:56.236");
        String dBody = dAgg + "|" + PayGovUtils.generateCRC32Checksum(dAgg, secretKey);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(dBody, HttpStatus.OK));
        assertEquals("Transaction Failed At Aggregator",
                payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap()).getTxnStatusMsg());

        String dSure = String.join("|", "D", "UATMERCHANT", "PG_TXN_001", "PT001", "", "PAYMENT_DECLINED_S",
                "2020-07-22 09:55:56.236");
        String sBody = dSure + "|" + PayGovUtils.generateCRC32Checksum(dSure, secretKey);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(sBody, HttpStatus.OK));
        assertEquals("Transaction Failed At Surepay",
                payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap()).getTxnStatusMsg());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusHttpErrorWithNon404CodeTest() {
        String errorJson = "{\"errorCode\":\"500\",\"errorMessage\":\"server\"}";
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "400", null,
                        errorJson.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test
    public void generateRedirectFormDataDefaultModuleCodeTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setCallbackUrl("https://upyog.example.org/citizen/return");
        txn.setModule(null);
        assertNotNull(payGovGateway.generateRedirectFormData(txn));
    }

    @Test(expected = CustomException.class)
    public void fetchStatusUnexpectedExceptionTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(new RuntimeException("unexpected"));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusInvalidChecksumTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>("S|bad|payload|99999999", HttpStatus.OK));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusNullBodyTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(null, HttpStatus.OK));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    private void assertModule(String module, String expectedServiceId) {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setModule(module);
        URI uri = payGovGateway.generateRedirectURI(txn);
        assertTrue(uri.toString().contains("serviceId=" + expectedServiceId));
    }

    private String buildSignedSuccessResponse() {
        String message = String.join("|",
                "S",
                "0100",
                "UATMERCHANT",
                "PT001",
                "PG_TXN_001",
                "user-uuid-1",
                "100.00",
                "INR",
                "UPI",
                "20-07-2020",
                "13557",
                "pay_REF",
                "A",
                "111111",
                "111111",
                "111111",
                "CC001",
                "PT001",
                "",
                "");
        String checksum = PayGovUtils.generateCRC32Checksum(message, secretKey);
        return message + "|" + checksum;
    }

    @Test
    public void refundStubsReturnNullTest() {
        assertEquals(null, payGovGateway.initiateRefund(org.egov.pg.models.Refund.builder().build()));
        assertEquals(null, payGovGateway.fetchRefundStatus(org.egov.pg.models.Refund.builder().build()));
    }
}