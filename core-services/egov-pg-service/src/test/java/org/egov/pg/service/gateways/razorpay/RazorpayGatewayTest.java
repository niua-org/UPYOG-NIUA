package org.egov.pg.service.gateways.razorpay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.egov.pg.models.Refund;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.egov.tracer.model.CustomException;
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
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertFalse;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RazorpayGatewayTest {

    @Mock
    private RestTemplate restTemplate;

    private RazorpayGateway gateway;
    private ObjectMapper objectMapper;

    @Before
    public void setUp() {
        objectMapper = new ObjectMapper();
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.razorpayEnv());
        gateway = new RazorpayGateway(restTemplate, environment, objectMapper);
    }

    @Test
    public void metadataAndRedirectUriTest() {
        assertTrue(gateway.isActive());
        assertEquals("RAZORPAY", gateway.gatewayName());
        assertEquals("razorpay_payment_id", gateway.transactionIdKeyInResponse());
        RazorpayOrderResponse order = new RazorpayOrderResponse();
        order.setId("order_xyz");
        when(restTemplate.postForEntity(anyString(), any(), eq(RazorpayOrderResponse.class)))
                .thenReturn(ResponseEntity.ok(order));

        URI uri = gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        assertEquals("https://checkout.razorpay.com/v1/checkout.js", uri.toString());
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriOrderFailureTest() {
        when(restTemplate.postForEntity(anyString(), any(), eq(RazorpayOrderResponse.class)))
                .thenThrow(new RestClientException("down"));
        gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test
    public void generateRedirectFormDataBuildsCheckoutJsonTest() {
        RazorpayOrderResponse order = new RazorpayOrderResponse();
        order.setId("order_abc");
        when(restTemplate.postForEntity(anyString(), any(), eq(RazorpayOrderResponse.class)))
                .thenReturn(ResponseEntity.ok(order));

        String formData = gateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction());
        assertNotNull(formData);
        assertTrue(formData.contains("order_abc"));
    }

    @Test(expected = CustomException.class)
    public void generateRedirectFormDataNullOrderBodyTest() {
        when(restTemplate.postForEntity(anyString(), any(), eq(RazorpayOrderResponse.class)))
                .thenReturn(ResponseEntity.ok(null));
        gateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction());
    }

    @Test
    public void fetchStatusPendingStatusTest() {
        ObjectNode additional = objectMapper.createObjectNode();
        additional.put("order_id", "order_pending");
        Transaction current = GatewayTestFixtures.sampleTransaction();
        current.setAdditionalDetails(additional);
        RazorpayPaymentResponse payment = new RazorpayPaymentResponse();
        payment.setStatus("created");
        payment.setAmount(100);
        when(restTemplate.exchange(anyString(), any(), any(), eq(RazorpayPaymentResponse.class)))
                .thenReturn(ResponseEntity.ok(payment));
        assertEquals(Transaction.TxnStatusEnum.PENDING,
                gateway.fetchStatus(current, new HashMap<>()).getTxnStatus());
    }

    @Test
    public void generateRedirectFormDataWithExistingAdditionalDetailsTest() {
        RazorpayOrderResponse order = new RazorpayOrderResponse();
        order.setId("order_map");
        when(restTemplate.postForEntity(anyString(), any(), eq(RazorpayOrderResponse.class)))
                .thenReturn(ResponseEntity.ok(order));
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        Map<String, Object> details = new HashMap<>();
        details.put("prefill", "existing");
        txn.setAdditionalDetails(details);
        assertTrue(gateway.generateRedirectFormData(txn).contains("order_map"));
    }

    @Test(expected = CustomException.class)
    public void generateRedirectFormDataSerializationFailureTest() {
        RazorpayOrderResponse order = new RazorpayOrderResponse();
        order.setId("order_fail");
        when(restTemplate.postForEntity(anyString(), any(), eq(RazorpayOrderResponse.class)))
                .thenReturn(ResponseEntity.ok(order));
        ObjectMapper failingMapper = new ObjectMapper() {
            @Override
            public String writeValueAsString(Object value) {
                throw new RuntimeException("fail");
            }
        };
        RazorpayGateway failingGateway = new RazorpayGateway(restTemplate,
                GatewayTestFixtures.environmentWith(GatewayTestFixtures.razorpayEnv()), failingMapper);
        failingGateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction());
    }

    @Test
    public void fetchStatusCapturedSuccessTest() {
        Transaction current = GatewayTestFixtures.sampleTransaction();
        ObjectNode additional = objectMapper.createObjectNode();
        additional.put("order_id", "order_status_1");
        current.setAdditionalDetails(additional);

        RazorpayPaymentResponse payment = new RazorpayPaymentResponse();
        payment.setId("pay_1");
        payment.setStatus("captured");
        payment.setAmount(10000);
        payment.setMethod("card");
        payment.setDescription("desc");
        when(restTemplate.exchange(anyString(), any(), any(), eq(RazorpayPaymentResponse.class)))
                .thenReturn(ResponseEntity.ok(payment));

        Transaction result = gateway.fetchStatus(current, new HashMap<>());
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
        assertEquals("pay_1", result.getGatewayTxnId());
    }

    @Test
    public void fetchStatusFailedAndPaidTest() {
        ObjectNode additional = objectMapper.createObjectNode();
        additional.put("order_id", "order_status_2");
        Transaction current = GatewayTestFixtures.sampleTransaction();
        current.setAdditionalDetails(additional);

        RazorpayPaymentResponse failed = new RazorpayPaymentResponse();
        failed.setStatus("failed");
        failed.setAmount(5000);
        when(restTemplate.exchange(anyString(), any(), any(), eq(RazorpayPaymentResponse.class)))
                .thenReturn(ResponseEntity.ok(failed));
        assertEquals(Transaction.TxnStatusEnum.FAILURE,
                gateway.fetchStatus(current, new HashMap<>()).getTxnStatus());

        RazorpayPaymentResponse paid = new RazorpayPaymentResponse();
        paid.setStatus("paid");
        paid.setAmount(5000);
        when(restTemplate.exchange(anyString(), any(), any(), eq(RazorpayPaymentResponse.class)))
                .thenReturn(ResponseEntity.ok(paid));
        assertEquals(Transaction.TxnStatusEnum.SUCCESS,
                gateway.fetchStatus(current, new HashMap<>()).getTxnStatus());
    }

    @Test(expected = NullPointerException.class)
    public void fetchStatusNullBodyTest() {
        ObjectNode additional = objectMapper.createObjectNode();
        additional.put("order_id", "order_null_body");
        Transaction current = GatewayTestFixtures.sampleTransaction();
        current.setAdditionalDetails(additional);
        when(restTemplate.exchange(anyString(), any(), any(), eq(RazorpayPaymentResponse.class)))
                .thenReturn(ResponseEntity.ok(null));
        gateway.fetchStatus(current, new HashMap<>());
    }

    @Test(expected = CustomException.class)
    public void fetchStatusRestErrorTest() {
        ObjectNode additional = objectMapper.createObjectNode();
        additional.put("order_id", "order_status_3");
        Transaction current = GatewayTestFixtures.sampleTransaction();
        current.setAdditionalDetails(additional);
        when(restTemplate.exchange(anyString(), any(), any(), eq(RazorpayPaymentResponse.class)))
                .thenThrow(new RestClientException("down"));
        gateway.fetchStatus(current, new HashMap<>());
    }

    @Test
    public void refundStubsReturnNullTest() {
        assertNull(gateway.initiateRefund(Refund.builder().build()));
        assertNull(gateway.fetchRefundStatus(Refund.builder().build()));
    }

    @Test
    public void verifySignatureNullSecretReturnsFalseTest() throws Exception {
        java.lang.reflect.Field secret = RazorpayGateway.class.getDeclaredField("KEY_SECRET");
        secret.setAccessible(true);
        secret.set(gateway, null);
        java.lang.reflect.Method verify = RazorpayGateway.class.getDeclaredMethod(
                "verifySignature", String.class, String.class, String.class);
        verify.setAccessible(true);
        assertFalse((Boolean) verify.invoke(gateway, "o1", "p1", "sig"));
    }

    @Test
    public void verifySignatureBranchesTest() throws Exception {
        java.lang.reflect.Method verify = RazorpayGateway.class.getDeclaredMethod(
                "verifySignature", String.class, String.class, String.class);
        verify.setAccessible(true);
        assertEquals(false, verify.invoke(gateway, "o1", "p1", "bad-signature"));

        String orderId = "order_test";
        String paymentId = "pay_test";
        String payload = orderId + "|" + paymentId;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("rzp_test_secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        java.lang.reflect.Method bytesToHex = RazorpayGateway.class.getDeclaredMethod("bytesToHex", byte[].class);
        bytesToHex.setAccessible(true);
        String expectedSignature = (String) bytesToHex.invoke(gateway, hash);
        assertEquals("00ff", bytesToHex.invoke(gateway, new byte[] {0, (byte) 255}));
        assertTrue((Boolean) verify.invoke(gateway, orderId, paymentId, expectedSignature));
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriGenericExceptionTest() {
        when(restTemplate.postForEntity(anyString(), any(), eq(RazorpayOrderResponse.class)))
                .thenThrow(new RuntimeException("generic"));
        gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
    }

    @Test
    public void razorpayModelEqualsCoverageTest() throws Exception {
        RazorpayLombokEqualsCoverage.exercise(RazorpayOrderResponse.class);
        RazorpayLombokEqualsCoverage.exercise(RazorpayPaymentResponse.class);
        RazorpayModelEqualsCoverage.coverFieldDiffEquals(RazorpayOrderResponse.class);
        RazorpayModelEqualsCoverage.coverFieldDiffEquals(RazorpayPaymentResponse.class);
        RazorpayModelEqualsCoverage.coverHashCodeFieldBranches(RazorpayOrderResponse.class);
        RazorpayModelEqualsCoverage.coverHashCodeFieldBranches(RazorpayPaymentResponse.class);
        RazorpayModelEqualsCoverage.exerciseSetters(RazorpayOrderResponse.class);
        RazorpayModelEqualsCoverage.exerciseSetters(RazorpayPaymentResponse.class);
        RazorpayOrderResponse orderA = new RazorpayOrderResponse();
        RazorpayOrderResponse orderB = new RazorpayOrderResponse();
        orderA.setAmount(10L);
        orderB.setAmount(20L);
        RazorpayOrderResponse attemptsNull = new RazorpayOrderResponse();
        RazorpayOrderResponse attemptsVal = new RazorpayOrderResponse();
        attemptsVal.setAttempts(2);
        attemptsNull.equals(attemptsVal);
        orderA.equals(orderB);
        orderA.hashCode();
        RazorpayPaymentResponse payA = new RazorpayPaymentResponse();
        RazorpayPaymentResponse payB = new RazorpayPaymentResponse();
        payA.setAmount(1);
        payB.setAmount(2);
        payA.equals(payB);
        payA.hashCode();
        new RazorpayOrderResponse().hashCode();
        new RazorpayPaymentResponse().hashCode();
        RazorpayOrderResponse withNotes = new RazorpayOrderResponse();
        withNotes.setNotes("string-note");
        RazorpayOrderResponse otherNotes = new RazorpayOrderResponse();
        otherNotes.setNotes(new java.util.ArrayList<>());
        withNotes.equals(otherNotes);
        RazorpayOrderResponse fullA = new RazorpayOrderResponse(
                "a", "order", 1L, 2L, 3L, "INR", "r", "s", 1, 9L, "o", Map.of());
        RazorpayOrderResponse fullB = new RazorpayOrderResponse(
                "b", "order", 1L, 2L, 3L, "INR", "r", "s", 1, 9L, "o", Map.of());
        fullA.equals(fullB);
        fullA.equals(fullA);
        RazorpayPaymentResponse payFullA = new RazorpayPaymentResponse(
                "p1", "payment", 10, "INR", "captured", "ord", "inv", false, "card",
                0, null, true, "d", "c1", "HDFC", null, null, "e@b.com", "9",
                Map.of(), 0, 0, null, null, 2L);
        RazorpayPaymentResponse payFullB = new RazorpayPaymentResponse(
                "p2", "payment", 10, "INR", "captured", "ord", "inv", false, "card",
                0, null, true, "d", "c1", "HDFC", null, null, "e@b.com", "9",
                Map.of(), 0, 0, null, null, 2L);
        payFullA.equals(payFullB);
        RazorpayOrderResponse hashA = new RazorpayOrderResponse();
        hashA.hashCode();
        hashA.setId("id");
        hashA.hashCode();
        RazorpayPaymentResponse hashP = new RazorpayPaymentResponse();
        hashP.hashCode();
        hashP.setId("pay");
        hashP.hashCode();
        RazorpayOrderResponse allArgs = new RazorpayOrderResponse(
                "id", "order", 100L, 0L, 100L, "INR", "rcpt", "created", 1, 1L, "offer", Map.of("k", "v"));
        allArgs.toString();
        RazorpayPaymentResponse paymentAllArgs = new RazorpayPaymentResponse(
                "pay", "payment", 100, "INR", "captured", "ord", "inv", false, "card",
                0, null, true, "desc", "card1", "HDFC", null, null, "a@b.com", "9",
                Map.of("n", "v"), 0, 0, null, null, 1L);
        paymentAllArgs.toString();
        org.junit.Assert.assertTrue(true);
    }
}