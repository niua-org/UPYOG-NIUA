package org.egov.pg.service.gateways.axis;

import org.egov.pg.models.Transaction;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(Parameterized.class)
public class AxisGatewayResponseCodesTest {

    @Mock
    private RestTemplate restTemplate;

    private AxisGateway axisGateway;

    private final String responseCode;
    private final Transaction.TxnStatusEnum expectedStatus;

    public AxisGatewayResponseCodesTest(String responseCode, Transaction.TxnStatusEnum expectedStatus) {
        this.responseCode = responseCode;
        this.expectedStatus = expectedStatus;
    }

    @Parameters(name = "code={0}")
    public static Collection<Object[]> codes() {
        return Arrays.asList(new Object[][] {
                {"0", Transaction.TxnStatusEnum.SUCCESS},
                {"1", Transaction.TxnStatusEnum.FAILURE},
                {"2", Transaction.TxnStatusEnum.FAILURE},
                {"3", Transaction.TxnStatusEnum.FAILURE},
                {"4", Transaction.TxnStatusEnum.FAILURE},
                {"5", Transaction.TxnStatusEnum.FAILURE},
                {"6", Transaction.TxnStatusEnum.FAILURE},
                {"7", Transaction.TxnStatusEnum.FAILURE},
                {"8", Transaction.TxnStatusEnum.FAILURE},
                {"9", Transaction.TxnStatusEnum.FAILURE},
                {"A", Transaction.TxnStatusEnum.FAILURE},
                {"B", Transaction.TxnStatusEnum.FAILURE},
                {"C", Transaction.TxnStatusEnum.FAILURE},
                {"D", Transaction.TxnStatusEnum.FAILURE},
                {"E", Transaction.TxnStatusEnum.FAILURE},
                {"F", Transaction.TxnStatusEnum.FAILURE},
                {"I", Transaction.TxnStatusEnum.FAILURE},
                {"L", Transaction.TxnStatusEnum.FAILURE},
                {"M", Transaction.TxnStatusEnum.FAILURE},
                {"N", Transaction.TxnStatusEnum.FAILURE},
                {"P", Transaction.TxnStatusEnum.PENDING},
                {"R", Transaction.TxnStatusEnum.FAILURE},
                {"S", Transaction.TxnStatusEnum.FAILURE},
                {"T", Transaction.TxnStatusEnum.FAILURE},
                {"U", Transaction.TxnStatusEnum.FAILURE},
                {"V", Transaction.TxnStatusEnum.FAILURE},
                {"?", Transaction.TxnStatusEnum.FAILURE},
                {"Z", Transaction.TxnStatusEnum.FAILURE},
        });
    }

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.axisEnv());
        axisGateway = new AxisGateway(restTemplate, environment);
    }

    @Test
    public void fetchStatusMapsResponseCodeTest() {
        String body = "vpc_TxnResponseCode=" + responseCode + "&vpc_Amount=10000&vpc_TransactionNo=AXIS1&vpc_Card=VISA";
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok(body));
        Transaction result = axisGateway.fetchStatus(GatewayTestFixtures.sampleTransaction(), new HashMap<>());
        assertEquals(expectedStatus, result.getTxnStatus());
        assertNotNull(result.getGatewayStatusMsg());
    }
}