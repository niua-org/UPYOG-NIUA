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
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class PayGovGatewayCoverageTest {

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
    public void generateRedirectFormDataIncludesModuleWhenShortTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setModule("PT");
        txn.setCallbackUrl("https://upyog.niua.org/citizen/pay/return");
        String json = payGovGateway.generateRedirectFormData(txn);
        assertNotNull(json);
        assertTrue(json.contains("orderId"));
    }

    @Test
    public void generateRedirectFormDataLongModuleUsesFullCodeTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setModule("LONGMODULE");
        txn.setCallbackUrl("https://upyog.niua.org/citizen/pay/return");
        String json = payGovGateway.generateRedirectFormData(txn);
        assertTrue(json.contains("LONGMODULE"));
    }

    @Test
    public void fetchStatusFailureGenericMessageTest() {
        String message = String.join("|", "F", "UATMERCHANT", "PG_TXN_001", "PT001", "UPI", "pay_REF", "400",
                "GENERIC_ERROR", "Payment failed", "2020-07-22 17:06:06.366");
        mockStatusOk(signed(message));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(PgConstants.TXN_FAILURE_GATEWAY, result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatusDeclinedMerchantTest() {
        String message = String.join("|", "F", "UATMERCHANT", "PG_TXN_001", "PT001", "UPI", "pay_REF", "400",
                "PAYMENT_DECLINED_M", "Payment failed", "2020-07-22 17:06:06.366");
        mockStatusOk(signed(message));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals("Transaction Failed At Merchant ", result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatusDeclinedSurepayTest() {
        String message = String.join("|", "F", "UATMERCHANT", "PG_TXN_001", "PT001", "UPI", "pay_REF", "400",
                "PAYMENT_DECLINED_S", "Payment failed", "2020-07-22 17:06:06.366");
        mockStatusOk(signed(message));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals("Transaction Failed At Surepay", result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatusDeclinedCaseDTest() {
        String message = String.join("|", "D", "UATMERCHANT", "PG_TXN_001", "PT001", "UPI", "PAYMENT_DECLINED_M",
                "2020-07-22 09:55:56.236");
        mockStatusOk(signed(message));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        assertEquals("Transaction Failed At Merchant ", result.getTxnStatusMsg());
    }

    @Test
    public void fetchStatusInitiatedCaseITest() {
        String message = String.join("|", "I", "UATMERCHANT", "PG_TXN_001", "PT001", "UPI", "ORDER_INITIATED",
                "2020-07-22 10:27:28.312");
        mockStatusOk(signed(message));
        Transaction result = payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        assertEquals(Transaction.TxnStatusEnum.PENDING, result.getTxnStatus());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusUnknownFlagTest() {
        String message = signed("X|UATMERCHANT|PG_TXN_001");
        mockStatusOk(message);
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusNonOkHttpTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>("error", HttpStatus.BAD_REQUEST));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusNullBodyTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(null, HttpStatus.OK));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusHttpErrorInvalidJsonTest() {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "400", null,
                        "not-json".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));
        payGovGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
    }

    private void mockStatusOk(String body) {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));
    }

    private String signed(String message) {
        return message + "|" + PayGovUtils.generateCRC32Checksum(message, secretKey);
    }
}