package org.egov.pg.service.gateways.payu;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class PayuGatewayTest {

    @Mock
    private RestTemplate restTemplate;

    private PayuGateway payuGateway;
    private ObjectMapper objectMapper;

    @Before
    public void setUp() {
        objectMapper = new ObjectMapper();
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.payuEnv());
        payuGateway = new PayuGateway(restTemplate, environment, objectMapper);
    }

    @Test
    public void metadataTest() {
        assertTrue(payuGateway.isActive());
        assertEquals("PAYU", payuGateway.gatewayName());
        assertEquals("txnid", payuGateway.transactionIdKeyInResponse());
    }

    @Test
    public void generateRedirectUriTest() throws Exception {
        URI redirect = new URI("https://test.payu.in/pay?token=1");
        when(restTemplate.postForLocation(anyString(), any())).thenReturn(redirect);
        URI uri = payuGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        assertEquals(redirect, uri);
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriNullLocationTest() {
        when(restTemplate.postForLocation(anyString(), any())).thenReturn(null);
        payuGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test(expected = ServiceCallException.class)
    public void generateRedirectUriRestErrorTest() {
        when(restTemplate.postForLocation(anyString(), any())).thenThrow(new RestClientException("error"));
        payuGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test
    public void fetchStatusViaVerifyPaymentWhenCallbackMissingTest() throws Exception {
        Transaction current = GatewayTestFixtures.sampleTransaction();
        String responseBody = "{\"transaction_details\":{\"PG_TXN_001\":{\"status\":\"success\",\"amt\":\"100.00\",\"mihpayid\":\"MID1\",\"unmappedstatus\":\"captured\",\"mode\":\"CC\"}}}";
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(responseBody));

        Transaction result = payuGateway.fetchStatus(current, Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
        assertEquals("MID1", result.getGatewayTxnId());
    }

    @Test
    public void fetchStatusPendingCallbackReturnsWithoutGatewayRoundTripTest() throws Exception {
        PayuResponse payuResponse = new PayuResponse();
        payuResponse.setTxnid("PG_TXN_001");
        payuResponse.setAmount("100.00");
        payuResponse.setProductinfo("Property Tax");
        payuResponse.setFirstname("Test User");
        payuResponse.setEmail("test@example.com");
        payuResponse.setStatus("pending");
        payuResponse.setUdf1("");
        payuResponse.setUdf2("");
        payuResponse.setUdf3("");
        payuResponse.setUdf4("");
        payuResponse.setUdf5("");

        String hashSequence = "eCwWELxi|pending||||||udf5|udf4|udf3|udf2|udf1|email|firstname|productinfo|amount|txnid|"
                .replace("pending", payuResponse.getStatus())
                .replace("udf5", payuResponse.getUdf5())
                .replace("udf4", payuResponse.getUdf4())
                .replace("udf3", payuResponse.getUdf3())
                .replace("udf2", payuResponse.getUdf2())
                .replace("udf1", payuResponse.getUdf1())
                .replace("email", payuResponse.getEmail())
                .replace("firstname", payuResponse.getFirstname())
                .replace("productinfo", payuResponse.getProductinfo())
                .replace("amount", payuResponse.getAmount())
                .replace("txnid", payuResponse.getTxnid())
                + "gtKFFx";
        payuResponse.setHash(sha512(hashSequence));

        Map<String, String> params = objectMapper.convertValue(payuResponse, Map.class);
        Transaction result = payuGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), params);
        assertEquals(Transaction.TxnStatusEnum.PENDING, result.getTxnStatus());
    }

    @Test
    public void fetchStatusFromCallbackWithValidHashTest() throws Exception {
        PayuResponse payuResponse = new PayuResponse();
        payuResponse.setTxnid("PG_TXN_001");
        payuResponse.setAmount("100.00");
        payuResponse.setProductinfo("Property Tax");
        payuResponse.setFirstname("Test User");
        payuResponse.setEmail("test@example.com");
        payuResponse.setStatus("failure");
        payuResponse.setUdf1("");
        payuResponse.setUdf2("");
        payuResponse.setUdf3("");
        payuResponse.setUdf4("");
        payuResponse.setUdf5("");
        payuResponse.setErrorCode("E001");
        payuResponse.setErrorMessage("failed");

        String hashSequence = "eCwWELxi|failure||||||udf5|udf4|udf3|udf2|udf1|email|firstname|productinfo|amount|txnid|"
                .replace("failure", payuResponse.getStatus())
                .replace("udf5", payuResponse.getUdf5())
                .replace("udf4", payuResponse.getUdf4())
                .replace("udf3", payuResponse.getUdf3())
                .replace("udf2", payuResponse.getUdf2())
                .replace("udf1", payuResponse.getUdf1())
                .replace("email", payuResponse.getEmail())
                .replace("firstname", payuResponse.getFirstname())
                .replace("productinfo", payuResponse.getProductinfo())
                .replace("amount", payuResponse.getAmount())
                .replace("txnid", payuResponse.getTxnid())
                + "gtKFFx";
        payuResponse.setHash(sha512(hashSequence));

        Map<String, String> params = objectMapper.convertValue(payuResponse, Map.class);
        Transaction result = payuGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), params);
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        assertNotNull(result.getGatewayStatusCode());
    }

    @Test
    public void fetchStatusSuccessCallbackWithValidHashCallsGatewayTest() throws Exception {
        PayuResponse payuResponse = new PayuResponse();
        payuResponse.setTxnid("PG_TXN_001");
        payuResponse.setAmount("100.00");
        payuResponse.setProductinfo("Property Tax");
        payuResponse.setFirstname("Test User");
        payuResponse.setEmail("test@example.com");
        payuResponse.setStatus("success");
        payuResponse.setUdf1("");
        payuResponse.setUdf2("");
        payuResponse.setUdf3("");
        payuResponse.setUdf4("");
        payuResponse.setUdf5("");
        payuResponse.setMode("CC");
        payuResponse.setMihpayid("MID2");
        payuResponse.setUnmappedstatus("captured");

        String hashSequence = "eCwWELxi|success||||||udf5|udf4|udf3|udf2|udf1|email|firstname|productinfo|amount|txnid|"
                .replace("success", payuResponse.getStatus())
                .replace("udf5", payuResponse.getUdf5())
                .replace("udf4", payuResponse.getUdf4())
                .replace("udf3", payuResponse.getUdf3())
                .replace("udf2", payuResponse.getUdf2())
                .replace("udf1", payuResponse.getUdf1())
                .replace("email", payuResponse.getEmail())
                .replace("firstname", payuResponse.getFirstname())
                .replace("productinfo", payuResponse.getProductinfo())
                .replace("amount", payuResponse.getAmount())
                .replace("txnid", payuResponse.getTxnid())
                + "gtKFFx";
        payuResponse.setHash(sha512(hashSequence));

        String responseBody = "{\"transaction_details\":{\"PG_TXN_001\":{\"status\":\"success\",\"amt\":\"100.00\",\"mihpayid\":\"MID2\",\"unmappedstatus\":\"captured\",\"mode\":\"CC\"}}}";
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(responseBody));

        Map<String, String> params = objectMapper.convertValue(payuResponse, Map.class);
        Transaction result = payuGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), params);
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
    }

    @Test
    public void fetchStatusInvalidHashUsesGatewayTest() throws Exception {
        Map<String, String> params = new HashMap<>();
        params.put("hash", "bad");
        params.put("status", "success");
        params.put("txnid", "PG_TXN_001");
        params.put("amount", "100.00");
        params.put("productinfo", "p");
        params.put("firstname", "n");
        params.put("email", "e");
        params.put("udf1", "");
        params.put("udf2", "");
        params.put("udf3", "");
        params.put("udf4", "");
        params.put("udf5", "");
        String responseBody = "{\"transaction_details\":{\"PG_TXN_001\":{\"status\":\"failure\",\"error_code\":\"E1\",\"error_Message\":\"fail\"}}}";
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(responseBody));
        Transaction result = payuGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), params);
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
    }

    @Test(expected = ServiceCallException.class)
    public void fetchStatusGatewayMissingTxnTest() throws Exception {
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("{\"transaction_details\":{}}"));
        payuGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusGatewayNullTxnNodeTest() throws Exception {
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("{\"transaction_details\":{\"PG_TXN_001\":null}}"));
        payuGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test
    public void fetchStatusFromGatewayFailurePayloadTest() throws Exception {
        String responseBody = "{\"transaction_details\":{\"PG_TXN_001\":{\"status\":\"failure\",\"amt\":\"100.00\",\"error_code\":\"E1\",\"error_Message\":\"failed\"}}}";
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(responseBody));
        Transaction result = payuGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
    }

    @Test
    public void fetchStatusCallbackMissingOneMandatoryFieldUsesGatewayTest() throws Exception {
        String responseBody = "{\"transaction_details\":{\"PG_TXN_001\":{\"status\":\"success\",\"amt\":\"100.00\",\"mihpayid\":\"MID1\",\"unmappedstatus\":\"captured\",\"mode\":\"CC\"}}}";
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(responseBody));

        String[] keys = {"hash", "status", "txnid", "amount", "productinfo", "firstname"};
        for (String missing : keys) {
            PayuResponse payuResponse = new PayuResponse();
            payuResponse.setTxnid("PG_TXN_001");
            payuResponse.setAmount("100.00");
            payuResponse.setProductinfo("Property Tax");
            payuResponse.setFirstname("Test User");
            payuResponse.setEmail("test@example.com");
            payuResponse.setStatus("failure");
            payuResponse.setHash("bad");
            payuResponse.setUdf1("");
            payuResponse.setUdf2("");
            payuResponse.setUdf3("");
            payuResponse.setUdf4("");
            payuResponse.setUdf5("");
            switch (missing) {
                case "hash" -> payuResponse.setHash(null);
                case "status" -> payuResponse.setStatus(null);
                case "txnid" -> payuResponse.setTxnid(null);
                case "amount" -> payuResponse.setAmount(null);
                case "productinfo" -> payuResponse.setProductinfo(null);
                case "firstname" -> payuResponse.setFirstname(null);
                default -> {
                    // unused switch label for parameterized missing-field cases
                }
            }
            Map<String, String> params = objectMapper.convertValue(payuResponse, Map.class);
            Transaction result = payuGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), params);
            assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
        }
    }

    @Test
    public void fetchStatusSkipsCallbackWhenMandatoryFieldsMissingTest() {
        Map<String, String> params = new HashMap<>();
        params.put("txnid", "PG_TXN_001");
        String responseBody = "{\"transaction_details\":{\"PG_TXN_001\":{\"status\":\"success\",\"amt\":\"100.00\",\"mihpayid\":\"MID1\",\"unmappedstatus\":\"captured\",\"mode\":\"CC\"}}}";
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(responseBody));
        Transaction result = payuGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), params);
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
    }

    @Test(expected = CustomException.class)
    public void hashCalFailsWhenSha512UnavailableTest() {
        try (MockedStatic<MessageDigest> mocked = mockStatic(MessageDigest.class)) {
            mocked.when(() -> MessageDigest.getInstance("SHA-512")).thenThrow(new NoSuchAlgorithmException("none"));
            payuGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test
    public void generateRedirectFormDataIsNullTest() {
        assertEquals(null, payuGateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction()));
    }

    private static String sha512(String input) throws Exception {
    java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-512");
        byte[] hash = digest.digest(input.getBytes());
        StringBuilder hexString = new StringBuilder();
        for (byte b : hash) {
            String hex = Integer.toHexString(0xFF & b);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
    }

    @Test
    public void refundStubsReturnNullTest() {
        assertEquals(null, payuGateway.initiateRefund(org.egov.pg.models.Refund.builder().build()));
        assertEquals(null, payuGateway.fetchRefundStatus(org.egov.pg.models.Refund.builder().build()));
    }
}