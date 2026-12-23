package org.egov.pg.service.gateways.nttdata;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.EnrichmentService;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockedStatic;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.Method;
import java.util.Collections;
import static junit.framework.TestCase.assertNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

@RunWith(MockitoJUnitRunner.class)
public class NttdataGatewayCoverageTest {

    private static final String AUTH_DECRYPT_KEY = "75AEF0FA1B94B3C10D4F5B268F757F11";

    private NttdataGateway gateway;

    @Before
    public void setUp() {
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.nttdataEnv());
        gateway = new NttdataGateway(mock(RestTemplate.class), new ObjectMapper(), environment,
                mock(EnrichmentService.class));
    }

    @Test
    public void decryptDataInvalidJsonReturnsNullTest() {
        String enc = AuthEncryption.getAuthEncrypted("{not-json", AUTH_DECRYPT_KEY);
        assertNull(gateway.decryptData(enc));
    }

    @Test(expected = CustomException.class)
    public void generateRedirectUriTokenApiThrowsWrappedTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getAtomTokenId(anyString(), anyString(), anyString()))
                    .thenThrow(new RuntimeException("down"));
            gateway.generateRedirectURI(GatewayTestFixtures.sampleTransaction());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusStatusApiThrowsWrappedTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenThrow(new RuntimeException("down"));
            gateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void fetchStatusInvalidResponsePrefixTest() {
        try (MockedStatic<AipayService> mocked = mockStatic(AipayService.class)) {
            mocked.when(() -> AipayService.getTransactionStatus(anyString(), anyString(), anyString()))
                    .thenReturn("invalid-prefix");
            gateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), Collections.emptyMap());
        }
    }

    @Test(expected = CustomException.class)
    public void transformRawResponseNullParserTest() throws Exception {
        Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawResponse", ResponseParser.class, Transaction.class);
        method.setAccessible(true);
        try {
            method.invoke(gateway, null, GatewayTestFixtures.sampleTransaction());
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    @Test
    public void transformRawResponseEmptyInstrumentTest() throws Exception {
        Method method = NttdataGateway.class.getDeclaredMethod(
                "transformRawResponse", ResponseParser.class, Transaction.class);
        method.setAccessible(true);
        ResponseParser parser = new ResponseParser();
        parser.setPayInstrument(null);
        try {
            method.invoke(gateway, parser, GatewayTestFixtures.sampleTransaction());
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof CustomException);
        }
    }
}