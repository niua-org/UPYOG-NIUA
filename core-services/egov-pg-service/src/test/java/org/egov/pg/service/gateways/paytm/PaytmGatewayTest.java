package org.egov.pg.service.gateways.paytm;

import com.paytm.pg.merchant.CheckSumServiceHelper;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.egov.tracer.model.CustomException;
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
import java.util.Collections;
import java.util.TreeMap;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class PaytmGatewayTest {

    @Mock
    private RestTemplate restTemplate;

    private PaytmGateway paytmGateway;

    @Before
    public void setUp() {
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.paytmEnv());
        paytmGateway = new PaytmGateway(restTemplate, environment);
    }

    @Test
    public void metadataTest() {
        assertTrue(paytmGateway.isActive());
        assertEquals("PAYTM", paytmGateway.gatewayName());
        assertEquals("ORDERID", paytmGateway.transactionIdKeyInResponse());
        org.junit.Assert.assertNull(paytmGateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction()));
    }

    @Test
    public void generateRedirectUriTest() {
        try (MockedStatic<CheckSumServiceHelper> mocked = mockStatic(CheckSumServiceHelper.class)) {
            CheckSumServiceHelper helper = mock(CheckSumServiceHelper.class);
            mocked.when(CheckSumServiceHelper::getCheckSumServiceHelper).thenReturn(helper);
            when(helper.genrateCheckSum(anyString(), org.mockito.ArgumentMatchers.<TreeMap<String, String>>any()))
                    .thenReturn("CHECKSUM");
            URI uri = paytmGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
            assertNotNull(uri);
            assertTrue(uri.toString().contains("CHECKSUMHASH=CHECKSUM"));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriChecksumFailureTest() throws Exception {
        try (MockedStatic<CheckSumServiceHelper> mocked = mockStatic(CheckSumServiceHelper.class)) {
            CheckSumServiceHelper helper = mock(CheckSumServiceHelper.class);
            mocked.when(CheckSumServiceHelper::getCheckSumServiceHelper).thenReturn(helper);
            when(helper.genrateCheckSum(anyString(), org.mockito.ArgumentMatchers.<TreeMap<String, String>>any()))
                    .thenThrow(new RuntimeException("checksum"));
            paytmGateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test
    public void fetchStatusSuccessTest() throws Exception {
        try (MockedStatic<CheckSumServiceHelper> mocked = mockStatic(CheckSumServiceHelper.class)) {
            CheckSumServiceHelper helper = mock(CheckSumServiceHelper.class);
            mocked.when(CheckSumServiceHelper::getCheckSumServiceHelper).thenReturn(helper);
            when(helper.genrateCheckSum(anyString(), org.mockito.ArgumentMatchers.<TreeMap<String, String>>any()))
                    .thenReturn("CHECKSUM");
            PaytmResponse body = new PaytmResponse("MID", "TXN", "PG_TXN_001", "BANK",
                    "100", "INR", "TXN_SUCCESS", "01", "Ok", "date", "GW", "HDFC", "CC", "SALE", "0");
            when(restTemplate.postForEntity(anyString(), any(), eq(PaytmResponse.class)))
                    .thenReturn(ResponseEntity.ok(body));
            Transaction result = paytmGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
            assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
        }
    }

    @Test
    public void fetchStatusFailureTest() throws Exception {
        try (MockedStatic<CheckSumServiceHelper> mocked = mockStatic(CheckSumServiceHelper.class)) {
            CheckSumServiceHelper helper = mock(CheckSumServiceHelper.class);
            mocked.when(CheckSumServiceHelper::getCheckSumServiceHelper).thenReturn(helper);
            when(helper.genrateCheckSum(anyString(), org.mockito.ArgumentMatchers.<TreeMap<String, String>>any()))
                    .thenReturn("CHECKSUM");
            PaytmResponse body = new PaytmResponse("MID", "TXN", "PG_TXN_001", "BANK",
                    "100", "INR", "TXN_FAILURE", "02", "Fail", "date", "GW", "HDFC", "CC", "SALE", "0");
            when(restTemplate.postForEntity(anyString(), any(), eq(PaytmResponse.class)))
                    .thenReturn(ResponseEntity.ok(body));
            Transaction result = paytmGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
            assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusChecksumGenerationFailureTest() throws Exception {
        try (MockedStatic<CheckSumServiceHelper> mocked = mockStatic(CheckSumServiceHelper.class)) {
            CheckSumServiceHelper helper = mock(CheckSumServiceHelper.class);
            mocked.when(CheckSumServiceHelper::getCheckSumServiceHelper).thenReturn(helper);
            when(helper.genrateCheckSum(anyString(), org.mockito.ArgumentMatchers.<TreeMap<String, String>>any()))
                    .thenThrow(new RuntimeException("checksum"));
            paytmGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test
    public void fetchStatusPendingWhenStatusUnknownTest() throws Exception {
        try (MockedStatic<CheckSumServiceHelper> mocked = mockStatic(CheckSumServiceHelper.class)) {
            CheckSumServiceHelper helper = mock(CheckSumServiceHelper.class);
            mocked.when(CheckSumServiceHelper::getCheckSumServiceHelper).thenReturn(helper);
            when(helper.genrateCheckSum(anyString(), org.mockito.ArgumentMatchers.<TreeMap<String, String>>any()))
                    .thenReturn("CHECKSUM");
            PaytmResponse body = new PaytmResponse("MID", "TXN", "PG_TXN_001", "BANK",
                    "100", "INR", "PENDING", "99", "Waiting", "date", "GW", "HDFC", "CC", "SALE", "0");
            when(restTemplate.postForEntity(anyString(), any(), eq(PaytmResponse.class)))
                    .thenReturn(ResponseEntity.ok(body));
            Transaction result = paytmGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
            assertEquals(Transaction.TxnStatusEnum.PENDING, result.getTxnStatus());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusRestErrorTest() throws Exception {
        try (MockedStatic<CheckSumServiceHelper> mocked = mockStatic(CheckSumServiceHelper.class)) {
            CheckSumServiceHelper helper = mock(CheckSumServiceHelper.class);
            mocked.when(CheckSumServiceHelper::getCheckSumServiceHelper).thenReturn(helper);
            when(helper.genrateCheckSum(anyString(), org.mockito.ArgumentMatchers.<TreeMap<String, String>>any()))
                    .thenReturn("CHECKSUM");
            when(restTemplate.postForEntity(anyString(), any(), eq(PaytmResponse.class)))
                    .thenThrow(new RestClientException("down"));
            paytmGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test
    public void generateRedirectFormDataAndRefundStubsTest() {
        assertEquals(null, paytmGateway.generateRedirectFormData(GatewayTestFixtures.sampleTransaction()));
        assertEquals(null, paytmGateway.initiateRefund(org.egov.pg.models.Refund.builder().build()));
        assertEquals(null, paytmGateway.fetchRefundStatus(org.egov.pg.models.Refund.builder().build()));
    }
}