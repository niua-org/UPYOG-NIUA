package org.egov.pg.service.gateways.paygov;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.pg.models.Transaction;
import org.egov.pg.repository.PgDetailRepository;
import org.egov.pg.service.gateways.GatewayTestFixtures;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;
import org.mockito.Mockito;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.util.Arrays;
import java.util.Collection;

import static junit.framework.TestCase.assertTrue;

@RunWith(Parameterized.class)
public class PayGovGatewayModuleTest {

    private final String moduleInput;
    private final String expectedServiceId;

    @Parameters(name = "module {0} -> {1}")
    public static Collection<Object[]> data() {
        return Arrays.asList(new Object[][] {
                { "PT", "PT001" },
                { "SW", "SW001" },
                { "WS", "WS001" },
                { "FSM", "FSM001" },
                { "TL", "TL001" },
                { "BPA", "BPA001" },
                { "XYZ", "MCS001" },
                { null, "MCS001" },
                { "", "MCS001" },
        });
    }

    public PayGovGatewayModuleTest(String moduleInput, String expectedServiceId) {
        this.moduleInput = moduleInput;
        this.expectedServiceId = expectedServiceId;
    }

    @Test
    public void generateRedirectUriMapsModuleCodes() {
        PayGovGateway gateway = new PayGovGateway(
                Mockito.mock(RestTemplate.class),
                GatewayTestFixtures.environmentWith(GatewayTestFixtures.paygovEnv()),
                new ObjectMapper(),
                Mockito.mock(PgDetailRepository.class));
        Transaction txn = GatewayTestFixtures.sampleTransaction();
        txn.setModule(moduleInput);
        URI uri = gateway.generateRedirectURI(txn);
        assertTrue(uri.toString().contains("serviceId=" + expectedServiceId));
    }
}