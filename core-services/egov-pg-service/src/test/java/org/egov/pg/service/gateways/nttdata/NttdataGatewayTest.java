package org.egov.pg.service.gateways.nttdata;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.EnrichmentService;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.egov.pg.testsupport.TestApplicationProperties;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockedStatic;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;

import java.net.URI;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

@RunWith(MockitoJUnitRunner.class)
public class NttdataGatewayTest {

    private static final String AUTH_DECRYPT_KEY = TestApplicationProperties.nttAuthDecryptKey();

    private NttdataGateway nttdataGateway;

    @Before
    public void setUp() {
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.nttdataEnv());
        nttdataGateway = new NttdataGateway(new ObjectMapper(), environment,
                mock(EnrichmentService.class));
    }

    @Test
    public void metadataTest() {
        assertTrue(nttdataGateway.isActive());
        assertEquals("NTTDATA", nttdataGateway.gatewayName());
        assertEquals("transactionId", nttdataGateway.transactionIdKeyInResponse());
        assertNull(nttdataGateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction()));
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriEncryptionFailureOuterCatchTest() {
        try (MockedStatic<AuthEncryption> encMock = mockStatic(AuthEncryption.class)) {
            encMock.when(() -> AuthEncryption.getAuthEncrypted(anyString(), anyString()))
                    .thenThrow(new RuntimeException("encrypt failed"));
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test
    public void generateRedirectUriAllowsNullUserContactTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.getUser().setEmailId(null);
        txn.getUser().setMobileNumber(null);
        String tokenJson = "{\"atomTokenId\":\"ATOM123\"}";
        String enc = AuthEncryption.getAuthEncrypted(tokenJson, AUTH_DECRYPT_KEY);
        String mockResp = "merchId=317156&encData=" + enc;
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString())).thenReturn(mockResp);
            assertNotNull(nttdataGateway.generateRedirectURI(txn));
        }
    }

    @Test
    public void generateRedirectUriTest() {
        String tokenJson = "{\"atomTokenId\":\"ATOM123\"}";
        String enc = AuthEncryption.getAuthEncrypted(tokenJson, AUTH_DECRYPT_KEY);
        String mockResp = "merchId=317156&encData=" + enc;
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString())).thenReturn(mockResp);
            URI uri = nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
            assertNotNull(uri);
            assertTrue(uri.toString().contains("atomTokenId=ATOM123"));
        }
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriNullTokenResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString())).thenReturn(null);
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusInnerCatchWhenPayInstrumentEmptyTest() {
        String enc = AuthEncryption.getAuthEncrypted("{\"OTS0000\":\"x\",\"payInstrument\":[]}", AUTH_DECRYPT_KEY);
        String mockResp = "encData=" + enc + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(mockResp);
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusEncryptionFailureOuterCatchTest() {
        try (MockedStatic<AuthEncryption> encMock = mockStatic(AuthEncryption.class)) {
            encMock.when(() -> AuthEncryption.getAuthEncrypted(anyString(), anyString()))
                    .thenThrow(new RuntimeException("encrypt failed"));
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusNullTxnAmountOuterCatchTest() {
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setTxnAmount(null);
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn("encData=ignored&merchId=317156");
            nttdataGateway.fetchStatus(txn, Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusNullStatusApiResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(null);
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusInvalidEncDataPrefixTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn("merchId=317156&encData=abc");
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriInvalidTokenResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString())).thenReturn("invalid");
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriMerchIdOnlyResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString()))
                    .thenReturn("merchId=317156");
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusMerchIdOnlyResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn("merchId=317156");
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriEmptyEncDataSegmentTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString()))
                    .thenReturn("merchId=317156&encData=");
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriInvalidDecryptedTokenJsonTest() {
        String badJson = "{not-json";
        String enc = AuthEncryption.getAuthEncrypted(badJson, AUTH_DECRYPT_KEY);
        String mockResp = "merchId=317156&encData=" + enc;
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString())).thenReturn(mockResp);
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriEmptyTokenResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString())).thenReturn("");
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusWhitespaceApiResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(" ");
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusEmptyApiResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString())).thenReturn("");
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriEncDataPrefixResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString()))
                    .thenReturn("encData=abc&merchId=317156");
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test
    public void fetchStatusSuccessTest() {
        String statusJson = buildStatusJson("OTS0000");
        String enc = AuthEncryption.getAuthEncrypted(statusJson, AUTH_DECRYPT_KEY);
        String mockResp = "encData=" + enc + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(mockResp);
            Transaction result = nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
            assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
        }
    }

    @Test
    public void fetchStatusPendingTest() {
        String statusJson = buildStatusJson("OTS0551");
        String enc = AuthEncryption.getAuthEncrypted(statusJson, AUTH_DECRYPT_KEY);
        String mockResp = "encData=" + enc + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(mockResp);
            Transaction result = nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
            assertEquals(Transaction.TxnStatusEnum.PENDING, result.getTxnStatus());
        }
    }

    @Test
    public void fetchStatusFailureTest() {
        String statusJson = buildStatusJson("OTS9999");
        String enc = AuthEncryption.getAuthEncrypted(statusJson, AUTH_DECRYPT_KEY);
        String mockResp = "encData=" + enc + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(mockResp);
            Transaction result = nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
            assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusCorruptedDecryptedJsonTest() {
        String enc = AuthEncryption.getAuthEncrypted("not-valid-json", AUTH_DECRYPT_KEY);
        String mockResp = "encData=" + enc + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(mockResp);
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusMissingSuccessMarkerTest() {
        String statusJson = "{\"payInstrument\":[]}";
        String enc = AuthEncryption.getAuthEncrypted(statusJson, AUTH_DECRYPT_KEY);
        String mockResp = "encData=" + enc + "&merchId=317156";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(mockResp);
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test
    public void decryptDataRoundTripTest() {
        String json = buildStatusJson("OTS0000");
        String enc = AuthEncryption.getAuthEncrypted(json, AUTH_DECRYPT_KEY);
        ResponseParser parser = nttdataGateway.decryptData(enc);
        assertNotNull(parser);
    }

    @Test
    public void decryptDataInvalidJsonReturnsNullTest() {
        String enc = AuthEncryption.getAuthEncrypted("{not-json", AUTH_DECRYPT_KEY);
        assertNull(nttdataGateway.decryptData(enc));
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriTokenApiThrowsTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString()))
                    .thenThrow(new RuntimeException("down"));
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusInvalidStatusApiResponseTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn("bad-response");
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusStatusApiThrowsTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenThrow(new RuntimeException("status down"));
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusEncryptionFailureTest() {
        try (MockedStatic<AuthEncryption> mocked = mockStatic(AuthEncryption.class)) {
            mocked.when(() -> AuthEncryption.getAuthEncrypted(anyString(), anyString()))
                    .thenThrow(new RuntimeException("encrypt failed"));
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void transformRawResponseNullPayInstrumentTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod("transformRawResponse",
                ResponseParser.class, Transaction.class);
        method.setAccessible(true);
        ResponseParser parser = new ResponseParser();
        parser.setPayInstrument(null);
        try {
            method.invoke(nttdataGateway, parser, GatewayTestFixtures.sampleTransaction());
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    @Test(expected = CustomException.class)
    public void transformRawResponseNullParserTest() throws Exception {
        java.lang.reflect.Method method = NttdataGateway.class.getDeclaredMethod("transformRawResponse",
                ResponseParser.class, Transaction.class);
        method.setAccessible(true);
        try {
            method.invoke(nttdataGateway, null, GatewayTestFixtures.sampleTransaction());
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    private static String buildStatusJson(String statusCode) {
        ResponseDetails details = new ResponseDetails();
        details.setStatusCode(statusCode);
        details.setMessage("msg");
        BankDetails bankDetails = new BankDetails();
        bankDetails.setBankTxnId("BANK1");
        PayModeSpecificData modeData = new PayModeSpecificData();
        modeData.setBankDetails(bankDetails);
        PayDetails payDetails = new PayDetails();
        payDetails.setTotalAmount("100");
        PayInstrument instrument = new PayInstrument();
        instrument.setResponseDetails(details);
        instrument.setPayModeSpecificData(modeData);
        instrument.setPayDetails(payDetails);
        ResponseParser parser = new ResponseParser();
        parser.setPayInstrument(List.of(instrument));
        String json = new Gson().toJson(parser);
        if (!json.contains("OTS0000")) {
            json = json.substring(0, json.length() - 1) + ",\"marker\":\"OTS0000\"}";
        }
        return json;
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriInvalidMerchantHostTest() throws Exception {
        Map<String, String> env = new HashMap<>(GatewayTestFixtures.nttdataEnv());
        env.put("nttdata.merchant.checkout.host", "ht tp://bad host");
        nttdataGateway = new NttdataGateway(new ObjectMapper(), GatewayTestFixtures.environmentWith(env),
                mock(EnrichmentService.class));
        String tokenJson = "{\"atomTokenId\":\"tok-1\"}";
        String enc = AuthEncryption.getAuthEncrypted(tokenJson, AUTH_DECRYPT_KEY);
        String serverResp = "merchId=1&encData=" + enc;
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString())).thenReturn(serverResp);
            nttdataGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusInvalidJsonAfterDecryptTest() throws Exception {
        String badJson = "OTS0000-not-valid-json";
        String enc = AuthEncryption.getAuthEncrypted(badJson, AUTH_DECRYPT_KEY);
        String serverResp = "encData=" + enc + "&merchId=1";
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn(serverResp);
            nttdataGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }
}