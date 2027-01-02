package org.egov.pg.service.gateways.axis;

import org.egov.pg.models.Transaction;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.egov.tracer.model.ServiceCallException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class AxisGatewayTest {

    @Mock
    private RestTemplate restTemplate;

    private AxisGateway axisGateway;
    private String secureSecret;

    @Before
    public void setUp() {
        Map<String, String> env = GatewayTestFixtures.axisEnv();
        secureSecret = env.get("axis.merchant.secret.key");
        Environment environment = GatewayTestFixtures.environmentWith(env);
        axisGateway = new AxisGateway(restTemplate, environment);
    }

    @Test
    public void metadataAndRedirectUriTest() {
        assertTrue(axisGateway.isActive());
        assertEquals("AXIS", axisGateway.gatewayName());
        assertEquals("vpc_MerchTxnRef", axisGateway.transactionIdKeyInResponse());

        URI uri = axisGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        assertNotNull(uri);
        assertTrue(uri.toString().contains("vpc_SecureHash="));
        assertTrue(uri.toString().contains("vpc_MerchTxnRef=PG_TXN_001"));
    }

    @Test
    public void fetchStatusPendingCallbackReturnsEarlyTest() {
        Transaction current = GatewayTestFixtures.sampleTransaction();
        Map<String, String> params = new HashMap<>();
        params.put("vpc_TxnResponseCode", "P");
        params.put("vpc_Amount", "10000");
        params.put("vpc_TransactionNo", "AXIS_TXN_1");
        params.put("vpc_MerchTxnRef", "PG_TXN_001");
        String hash = AxisUtils.shaHashAllFields(params, secureSecret);
        params.put("vpc_SecureHash", hash);
        params.put("vpc_SecureHashType", "SHA256");

        Transaction result = axisGateway.fetchStatus(current, params);
        assertEquals(Transaction.TxnStatusEnum.PENDING, result.getTxnStatus());
    }

    @Test
    public void fetchStatusFromCallbackWhenFailureAndChecksumValidTest() {
        Transaction current = GatewayTestFixtures.sampleTransaction();
        Map<String, String> params = new HashMap<>();
        params.put("vpc_TxnResponseCode", "1");
        params.put("vpc_Amount", "10000");
        params.put("vpc_TransactionNo", "AXIS_TXN_1");
        params.put("vpc_MerchTxnRef", "PG_TXN_001");
        String hash = AxisUtils.shaHashAllFields(params, secureSecret);
        params.put("vpc_SecureHash", hash);
        params.put("vpc_SecureHashType", "SHA256");

        Transaction result = axisGateway.fetchStatus(current, params);
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        assertEquals("1", result.getGatewayStatusCode());
    }

    @Test
    public void fetchStatusFromGatewaySuccessTest() {
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok("vpc_TxnResponseCode=0&vpc_Amount=10000&vpc_TransactionNo=AXIS1&vpc_Card=VISA"));

        Transaction result = axisGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
    }

    @Test(expected = ServiceCallException.class)
    public void fetchStatusGatewayRestErrorTest() {
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenThrow(new RestClientException("down"));
        axisGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
    }

    @Test
    public void fetchStatusValidChecksumSuccessCodeCallsGatewayTest() {
        Transaction current = GatewayTestFixtures.sampleTransaction();
        Map<String, String> params = new HashMap<>();
        params.put("vpc_TxnResponseCode", "0");
        params.put("vpc_Amount", "10000");
        params.put("vpc_TransactionNo", "AXIS_TXN_1");
        params.put("vpc_MerchTxnRef", "PG_TXN_001");
        params.put("vpc_Card", "VISA");
        String hash = AxisUtils.shaHashAllFields(params, secureSecret);
        params.put("vpc_SecureHash", hash);
        params.put("vpc_SecureHashType", "SHA256");
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok("vpc_TxnResponseCode=0&vpc_Amount=10000&vpc_TransactionNo=AXIS1&vpc_Card=VISA"));
        Transaction result = axisGateway.fetchStatus(current, params);
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
    }

    @Test
    public void fetchStatusInvalidChecksumFallsBackToGatewayTest() {
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok("vpc_TxnResponseCode=2&vpc_Amount=10000&vpc_TransactionNo=AXIS1"));
        Transaction result = axisGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        assertEquals("2", result.getGatewayStatusCode());
    }

    @Test
    public void fetchStatusFromGatewayWithoutModuleUsesTxnIdOnlyTest() {
        Transaction current = GatewayTestFixtures.sampleTransaction();
        current.setModule(null);
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok("vpc_TxnResponseCode=1&vpc_Amount=10000&vpc_TransactionNo=AXIS1"));
        Transaction result = axisGateway.fetchStatus(current, new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
    }

    @Test
    public void fetchStatusInvalidChecksumTextFallsThroughToGatewayTest() {
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok("vpc_TxnResponseCode=1&vpc_Amount=10000&vpc_TransactionNo=AXIS1"));
        Map<String, String> params = new HashMap<>();
        params.put("vpc_SecureHash", "0000000000000000000000000000000000000000000000000000000000000000");
        params.put("vpc_TxnResponseCode", "1");
        params.put("vpc_Amount", "10000");
        params.put("vpc_TransactionNo", "AXIS1");
        params.put("vpc_MerchTxnRef", "PG_TXN_001");
        Transaction result = axisGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), params);
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
    }

    @Test
    public void transformRawResponseEmptyResponseCodeListTest() throws Exception {
        java.lang.reflect.Method method = AxisGateway.class.getDeclaredMethod("transformRawResponse", Map.class,
                Transaction.class);
        method.setAccessible(true);
        Map<String, java.util.List<String>> resp = new HashMap<>();
        resp.put("vpc_TxnResponseCode", new java.util.ArrayList<>());
        Transaction current = GatewayTestFixtures.sampleTransaction();
        Transaction result = (Transaction) method.invoke(axisGateway, resp, current);
        assertEquals(current.getTxnId(), result.getTxnId());
    }

    @Test
    public void fetchStatusSkipsCallbackWhenChecksumBlankTest() {
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok("vpc_TxnResponseCode=0&vpc_Amount=10000&vpc_TransactionNo=AXIS1&vpc_Card=VISA"));
        Map<String, String> params = new HashMap<>();
        params.put("vpc_SecureHash", "");
        params.put("vpc_TxnResponseCode", "0");
        Transaction result = axisGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), params);
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
    }

    @Test
    public void fetchStatusFromGatewayWithModulePrefixTest() {
        Transaction current = GatewayTestFixtures.sampleTransaction();
        current.setModule("PT");
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok("vpc_TxnResponseCode=1&vpc_Amount=10000&vpc_TransactionNo=AXIS1"));
        Transaction result = axisGateway.fetchStatus(current, new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
    }

    @Test
    public void fetchStatusMissingResponseCodeReturnsCurrentStatusTest() {
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok("vpc_Amount=10000"));
        Transaction current = GatewayTestFixtures.sampleTransaction();
        Transaction result = axisGateway.fetchStatus(current, new HashMap<>());
        assertEquals(current.getTxnId(), result.getTxnId());
    }

    @Test
    public void generateRedirectFormDataIsNullTest() {
        assertEquals(null, axisGateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction()));
    }

    @Test
    public void refundStubsReturnNullTest() {
        assertEquals(null, axisGateway.initiateRefund(
                org.egov.pg.models.Refund.builder().gateway("AXIS").build()));
        assertEquals(null, axisGateway.fetchRefundStatus(
                org.egov.pg.models.Refund.builder().gateway("AXIS").build()));
    }

}