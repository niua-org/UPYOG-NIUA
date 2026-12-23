package org.egov.pg.service.gateways.icici;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.pg.models.Refund;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ICICIGatewayTest {

    @Mock
    private RestTemplate restTemplate;

    private ICICIGateway gateway;

    @Before
    public void setUp() {
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.iciciEnv());
        gateway = new ICICIGateway(environment, new ObjectMapper(), restTemplate);
    }

    @Test
    public void metadataTest() {
        assertTrue(gateway.isActive());
        assertEquals("ICICI", gateway.gatewayName());
        assertEquals("merchantTxnNo", gateway.transactionIdKeyInResponse());
        assertNull(gateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction()));
    }

    @Test(expected = RuntimeException.class)
    public void generateRedirectUriMissingTranCtxOnlyTest() {
        when(restTemplate.exchange(
                eq("https://example.org/icici/initiate"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(
                        "{\"responseCode\":\"R1000\",\"redirectURI\":\"https://icici/pay\"}".getBytes(StandardCharsets.UTF_8)));
        gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test
    public void generateRedirectUriSuccessTest() {
        String body = "{\"responseCode\":\"R1000\",\"redirectURI\":\"https://icici/pay\",\"tranCtx\":\"CTX1\"}";
        when(restTemplate.exchange(
                eq("https://example.org/icici/initiate"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(body.getBytes(StandardCharsets.UTF_8)));

        URI uri = gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        assertNotNull(uri);
        assertTrue(uri.toString().contains("tranCtx=CTX1"));
    }

    @Test(expected = RuntimeException.class)
    public void generateRedirectUriMissingRedirectFieldsTest() {
        when(restTemplate.exchange(
                eq("https://example.org/icici/initiate"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok("{\"responseCode\":\"R1000\"}".getBytes(StandardCharsets.UTF_8)));
        gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test(expected = RuntimeException.class)
    public void generateRedirectUriFailureResponseCodeTest() {
        when(restTemplate.exchange(
                eq("https://example.org/icici/initiate"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok("{\"responseCode\":\"R9999\"}".getBytes(StandardCharsets.UTF_8)));
        gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test(expected = RuntimeException.class)
    public void generateRedirectUriInvalidJsonTest() {
        when(restTemplate.exchange(
                eq("https://example.org/icici/initiate"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok("not-json".getBytes(StandardCharsets.UTF_8)));
        gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test(expected = RuntimeException.class)
    public void generateRedirectUriEmptyBodyTest() {
        when(restTemplate.exchange(
                eq("https://example.org/icici/initiate"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(new byte[0]));
        gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test(expected = RuntimeException.class)
    public void generateRedirectUriNullBodyTest() {
        when(restTemplate.exchange(
                eq("https://example.org/icici/initiate"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(null));
        gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test
    public void fetchStatusSuccessTest() {
        String body = "{\"txnID\":\"GW1\",\"txnResponseCode\":\"0\",\"txnRespDescription\":\"OK\",\"amount\":\"100\",\"txnStatus\":\"SUC\"}";
        when(restTemplate.exchange(
                eq("https://example.org/icici/status"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(body.getBytes(StandardCharsets.UTF_8)));

        Transaction current = GatewayTestFixtures.sampleTransaction();
        Transaction result = gateway.fetchStatus(current, new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
        assertEquals("GW1", result.getGatewayTxnId());
    }

    @Test
    public void fetchStatusFailureAndPendingTest() {
        String failBody = "{\"txnID\":\"GW2\",\"txnResponseCode\":\"1\",\"txnRespDescription\":\"Fail\",\"amount\":\"100\",\"txnStatus\":\"FAIL\"}";
        when(restTemplate.exchange(
                eq("https://example.org/icici/status"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(failBody.getBytes(StandardCharsets.UTF_8)));

        Transaction fail = gateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, fail.getTxnStatus());

        String rejBody = "{\"txnID\":\"GW3\",\"txnResponseCode\":\"1\",\"txnRespDescription\":\"Rej\",\"amount\":\"100\",\"txnStatus\":\"REJ\"}";
        when(restTemplate.exchange(
                eq("https://example.org/icici/status"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(rejBody.getBytes(StandardCharsets.UTF_8)));
        Transaction rej = gateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, rej.getTxnStatus());

        String pendingBody = "{\"txnID\":\"GW4\",\"txnResponseCode\":\"1\",\"txnRespDescription\":\"Wait\",\"amount\":\"100\",\"txnStatus\":\"PEN\"}";
        when(restTemplate.exchange(
                eq("https://example.org/icici/status"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(pendingBody.getBytes(StandardCharsets.UTF_8)));
        Transaction pending = gateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.PENDING, pending.getTxnStatus());
    }

    @Test(expected = RuntimeException.class)
    public void fetchStatusInvalidJsonTest() {
        when(restTemplate.exchange(
                eq("https://example.org/icici/status"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok("not-json".getBytes(StandardCharsets.UTF_8)));
        gateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
    }

    @Test(expected = RuntimeException.class)
    public void fetchStatusEmptyResponseTest() {
        when(restTemplate.exchange(
                eq("https://example.org/icici/status"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(new byte[0]));
        gateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
    }

    @Test(expected = RuntimeException.class)
    public void fetchStatusNullResponseBodyTest() {
        when(restTemplate.exchange(
                eq("https://example.org/icici/status"),
                eq(HttpMethod.POST),
                ArgumentMatchers.<HttpEntity<Map<String, Object>>>any(),
                eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(null));
        gateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
    }

    @Test(expected = RuntimeException.class)
    public void initiateRefundNotImplementedTest() {
        gateway.initiateRefund(Refund.builder().gateway("ICICI").build());
    }

    @Test(expected = RuntimeException.class)
    public void fetchRefundStatusNotImplementedTest() {
        gateway.fetchRefundStatus(Refund.builder().gateway("ICICI").build());
    }
}