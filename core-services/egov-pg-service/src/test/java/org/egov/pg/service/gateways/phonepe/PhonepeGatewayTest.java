package org.egov.pg.service.gateways.phonepe;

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
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class PhonepeGatewayTest {

    @Mock
    private RestTemplate restTemplate;

    private PhonepeGateway phonepeGateway;

    @Before
    public void setUp() {
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.phonepeEnv());
        phonepeGateway = new PhonepeGateway(restTemplate, new ObjectMapper(), environment);
    }

    @Test
    public void metadataTest() {
        assertTrue(phonepeGateway.isActive());
        assertEquals("PHONEPE", phonepeGateway.gatewayName());
        assertEquals("transactionId", phonepeGateway.transactionIdKeyInResponse());
    }

    @Test
    public void generateRedirectUriTest() throws Exception {
        when(restTemplate.postForLocation(any(String.class), any()))
                .thenReturn(new URI("/pg/redirect?token=abc"));
        URI uri = phonepeGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        assertNotNull(uri);
        assertTrue(uri.getHost().contains("phonepe"));
    }

    @Test(expected = ServiceCallException.class)
    public void generateRedirectUriRestErrorTest() {
        when(restTemplate.postForLocation(any(String.class), any())).thenThrow(new RestClientException("down"));
        phonepeGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test
    public void fetchStatusSuccessTest() {
        PhonepeResponse response = new PhonepeResponse(true, "PAYMENT_SUCCESS", "ok", "PG_TXN_001",
                "MERCHANT1", "10000", "REF1", null, null);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.GET), any(), eq(PhonepeResponse.class)))
                .thenReturn(ResponseEntity.ok(response));

        Transaction result = phonepeGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
        assertEquals("REF1", result.getGatewayTxnId());
    }

    @Test
    public void fetchStatusPendingTest() {
        PhonepeResponse response = new PhonepeResponse(false, "PAYMENT_PENDING", "pending", "PG_TXN_001",
                "MERCHANT1", null, null, null, null);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.GET), any(), eq(PhonepeResponse.class)))
                .thenReturn(ResponseEntity.ok(response));

        Transaction result = phonepeGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.PENDING, result.getTxnStatus());
    }

    @Test(expected = ServiceCallException.class)
    public void fetchStatusRestErrorTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.GET), any(), eq(PhonepeResponse.class)))
                .thenThrow(new RestClientException("down"));
        phonepeGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test
    public void fetchStatusFailureTest() {
        PhonepeResponse response = new PhonepeResponse(false, "PAYMENT_FAILED", "failed", "PG_TXN_001",
                "MERCHANT1", null, null, null, null);
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.GET), any(), eq(PhonepeResponse.class)))
                .thenReturn(ResponseEntity.ok(response));

        Transaction result = phonepeGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
    }

    @Test
    public void generateRedirectFormDataIsNullTest() {
        assertEquals(null, phonepeGateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction()));
    }

    @Test(expected = CustomException.class)
    public void fetchStatusChecksumFailureTest() throws Exception {
        try (MockedStatic<MessageDigest> mocked = mockStatic(MessageDigest.class)) {
            mocked.when(() -> MessageDigest.getInstance(org.mockito.ArgumentMatchers.anyString()))
                    .thenThrow(new NoSuchAlgorithmException("none"));
            phonepeGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriChecksumFailureTest() throws Exception {
        try (MockedStatic<MessageDigest> mocked = mockStatic(MessageDigest.class)) {
            mocked.when(() -> MessageDigest.getInstance(org.mockito.ArgumentMatchers.anyString()))
                    .thenThrow(new NoSuchAlgorithmException("none"));
            phonepeGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test
    public void refundStubsReturnNullTest() {
        assertEquals(null, phonepeGateway.initiateRefund(org.egov.pg.models.Refund.builder().build()));
        assertEquals(null, phonepeGateway.fetchRefundStatus(org.egov.pg.models.Refund.builder().build()));
    }
}