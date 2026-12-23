package org.egov.pg.service.gateways.axis;

import org.egov.pg.models.Transaction;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@RunWith(Parameterized.class)
public class AxisResponseCodeCoverageTest {

    private final String responseCode;

    private RestTemplate restTemplate;
    private AxisGateway axisGateway;

    public AxisResponseCodeCoverageTest(String responseCode) {
        this.responseCode = responseCode;
    }

    @Parameters(name = "code={0}")
    public static Collection<Object[]> codes() {
        return Arrays.asList(new Object[][] {
                {"0"}, {"1"}, {"2"}, {"3"}, {"4"}, {"5"}, {"6"}, {"7"}, {"8"}, {"9"},
                {"A"}, {"B"}, {"C"}, {"D"}, {"E"}, {"F"}, {"I"}, {"L"}, {"M"}, {"N"},
                {"P"}, {"R"}, {"S"}, {"T"}, {"U"}, {"V"}, {"?"}, {"Z"},
        });
    }

    @Before
    public void setUp() {
        restTemplate = mock(RestTemplate.class);
        Environment environment = GatewayTestFixtures.environmentWith(GatewayTestFixtures.axisEnv());
        axisGateway = new AxisGateway(restTemplate, environment);
    }

    @Test
    public void fetchStatusMapsGatewayResponseCode() {
        String body = "vpc_TxnResponseCode=" + responseCode + "&vpc_Amount=10000&vpc_TransactionNo=AXIS_REF";
        if ("0".equals(responseCode)) {
            body += "&vpc_Card=VISA";
        }
        when(restTemplate.postForEntity(anyString(), eq(""), eq(String.class)))
                .thenReturn(ResponseEntity.ok(body));

        Transaction current = GatewayTestFixtures.sampleTransaction();
        Transaction result = axisGateway.fetchStatus(current, new HashMap<>());

        assertNotNull(result.getGatewayStatusMsg());
        if ("0".equals(responseCode)) {
            assertEquals(Transaction.TxnStatusEnum.SUCCESS, result.getTxnStatus());
        } else if ("P".equalsIgnoreCase(responseCode)) {
            assertEquals(Transaction.TxnStatusEnum.PENDING, result.getTxnStatus());
        } else {
            assertEquals(Transaction.TxnStatusEnum.FAILURE, result.getTxnStatus());
        }
        assertEquals(responseCode, result.getGatewayStatusCode());
    }
}