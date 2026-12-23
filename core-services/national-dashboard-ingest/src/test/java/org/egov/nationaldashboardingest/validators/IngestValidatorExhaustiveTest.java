package org.egov.nationaldashboardingest.validators;

import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.repository.IngestDataRepository;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class IngestValidatorExhaustiveTest {

    @Mock
    private ElasticSearchRepository elasticSearchRepository;
    @Mock
    private IngestDataRepository dataRepository;
    @Mock
    private RestTemplate restTemplate;

    private IngestValidator validator;
    private ApplicationProperties props;

    @BeforeEach
    void setUp() {
        props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setNationalDashboardUsageTypePT(List.of("todaysCollection"));
        props.setNationalDashboardUsageTypeWS(List.of("todaysCollection"));
        props.setNationalDashboardUsageTypeFSM(List.of("todaysCollection"));
        props.setNationalDashboardUsageTypeNOC(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannel(List.of("Digital"));
        props.setNationalDashboardpaymentChannelMISC(List.of("Digital"));
        validator = new IngestValidator(props, new com.fasterxml.jackson.databind.ObjectMapper(), new JsonProcessorUtil(),
                elasticSearchRepository, dataRepository, restTemplate, "http://mdms", "/search");
    }

    @ParameterizedTest
    @ValueSource(strings = {"COMMON", "PGR", "TL", "OBPS", "MCOLLECT", "SV", "FINANCE", "PTR", "EWASTE", "ECHALLAN", "ADV", "CHB", "PT", "WS", "FIRENOC", "FSM", "UNKNOWN"})
    void usageResolverCoversModules(String module) {
        Data data = NationalDashboardTestFixtures.sampleMetricData();
        data.setModule(module);
        assertNotNull(validator.verifyUsage(data, Set.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"COMMON", "PGR", "EWASTE", "PT", "FIRENOC", "TL", "FSM", "WS", "OBPS", "SV", "FINANCE", "PTR", "ECHALLAN", "ADV", "CHB", "MCOLLECT", "ZZ"})
    void paymentResolverCoversModules(String module) {
        Data data = NationalDashboardTestFixtures.sampleMetricData();
        data.setModule(module);
        assertNotNull(validator.verifyPayment(data, Set.of("Digital", "Cash")));
    }

    @org.junit.jupiter.api.Test
    void masterArrayTypeValidation() {
        Map<String, String> masterPt = new HashMap<>(props.getMasterModuleFieldsMapping().get("PT"));
        masterPt.put("breakdown", "array::number");
        props.getMasterModuleFieldsMapping().put("PT", masterPt);

        MasterData master = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        HashMap<String, Object> breakdown = new HashMap<>();
        breakdown.put("groupBy", "usageCategory");
        HashMap<String, Object> bucket = new HashMap<>();
        bucket.put("name", "A");
        bucket.put("value", 1);
        breakdown.put("buckets", List.of(bucket));
        master.getMetrics().put("breakdown", List.of(breakdown));
        assertDoesNotThrow(() -> validator.verifyMasterDataStructure(master));

        master.getMetrics().put("breakdown", "not-array");
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(master));
    }

    @org.junit.jupiter.api.Test
    void collectsUsageTypeBuckets() {
        HashMap<String, Object> entry = new HashMap<>();
        entry.put("groupBy", "usageType");
        HashMap<String, String> bucket = new HashMap<>();
        bucket.put("name", "Residential");
        entry.put("buckets", List.of(bucket));
        HashMap<String, Object> metrics = new HashMap<>();
        metrics.put("todaysCollection", List.of(entry));
        Data data = NationalDashboardTestFixtures.sampleMetricData();
        data.setMetrics(metrics);
        assertTrue(validator.verifyUsage(data, Set.of("Residential")));
    }

    @org.junit.jupiter.api.Test
    void groupByAndBucketValidationFailures() {
        Map<String, String> ptFields = new HashMap<>(props.getModuleFieldsMapping().get("PT"));
        ptFields.put("arr", "array::number");
        props.getModuleFieldsMapping().put("PT", ptFields);

        Data data = NationalDashboardTestFixtures.sampleMetricData();
        HashMap<String, Object> badGroup = new HashMap<>();
        badGroup.put("groupBy", "notAllowed");
        badGroup.put("buckets", List.of(Map.of("name", "A", "value", 1)));
        data.getMetrics().put("arr", List.of(badGroup));
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(data));

        props.getModuleAllowedGroupByFieldsMapping().remove("PT");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(data));
    }
}