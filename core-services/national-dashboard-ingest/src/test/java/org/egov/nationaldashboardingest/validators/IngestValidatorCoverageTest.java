package org.egov.nationaldashboardingest.validators;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.repository.IngestDataRepository;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.egov.nationaldashboardingest.web.models.MasterDataRequest;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IngestValidatorCoverageTest {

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
        props.setNationalDashboardUsageTypeWS(List.of("todaysCollection"));
        props.setNationalDashboardUsageTypeFSM(List.of("todaysCollection"));
        props.setNationalDashboardUsageTypeNOC(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannelMISC(List.of("todaysCollection"));
        validator = new IngestValidator(props, new com.fasterxml.jackson.databind.ObjectMapper(), new JsonProcessorUtil(),
                elasticSearchRepository, dataRepository, restTemplate, "http://mdms", "/search");
    }

    @Test
    void masterDataCrossStateBranches() {
        MasterDataRequest request = NationalDashboardTestFixtures.masterDataRequest();
        request.getMasterData().setUlb("pb.other");
        request.getRequestInfo().getUserInfo().setTenantId("pb.amritsar");
        assertThrows(CustomException.class, () -> validator.verifyCrossStateMasterDataRequest(request));

        request.getMasterData().setUlb("amritsar");
        request.getRequestInfo().getUserInfo().setTenantId("pb.mohali");
        assertThrows(CustomException.class, () -> validator.verifyCrossStateMasterDataRequest(request));
    }

    @Test
    void dataStructureEdgeCases() {
        Data data = NationalDashboardTestFixtures.sampleMetricData();
        data.setWard("Ward:A");
        assertDoesNotThrow(() -> validator.verifyDataStructure(data));

        Data badField = NationalDashboardTestFixtures.sampleMetricData();
        badField.getMetrics().put("unknown", 1);
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(badField));

        Data badType = NationalDashboardTestFixtures.sampleMetricData();
        badType.getMetrics().put("transactions", "x");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(badType));

        Map<String, String> ptFields = new HashMap<>(props.getModuleFieldsMapping().get("PT"));
        ptFields.put("buckets", "array::number");
        props.getModuleFieldsMapping().put("PT", ptFields);
        Data arrayMetric = NationalDashboardTestFixtures.sampleMetricData();
        arrayMetric.getMetrics().put("buckets", List.of(Map.of("groupBy", "paymentChannelType", "buckets",
                List.of(Map.of("name", "A", "value", 1)))));
        props.getModuleAllowedGroupByFieldsMapping().put("PT", List.of("paymentChannelType"));
        assertDoesNotThrow(() -> validator.verifyDataStructure(arrayMetric));
    }

    @Test
    void masterDataFinancialYearAndMapping() {
        MasterData master = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        master.setFinancialYear("bad");
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(master));

        master.setFinancialYear("2023-24");
        master.setModule("ZZ");
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(master));
    }

    @Test
    void moduleUsageAndPaymentBranches() {
        Data ws = NationalDashboardTestFixtures.sampleMetricData();
        ws.setModule("WS");
        assertNotNull(validator.verifyUsage(ws, Set.of()));

        Data mcollect = NationalDashboardTestFixtures.sampleMetricData();
        mcollect.setModule("MCOLLECT");
        assertNotNull(validator.verifyPayment(mcollect, Set.of()));

        Data fsm = NationalDashboardTestFixtures.sampleMetricData();
        fsm.setModule("FSM");
        assertNotNull(validator.verifyUsage(fsm, Set.of("A")));
    }

    @Test
    void rejectInvalidStringFields() {
        Data invalidUlb = NationalDashboardTestFixtures.sampleMetricData();
        invalidUlb.setUlb("-");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(invalidUlb));

        Data futureDate = NationalDashboardTestFixtures.sampleMetricData();
        futureDate.setDate(LocalDate.now().plusDays(1).format(DateTimeFormatter.ofPattern("dd-MM-yyyy")));
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(futureDate));
    }

    @Test
    void paymentModeGroupByPath() {
        HashMap<String, Object> entry = new HashMap<>();
        entry.put("groupBy", "paymentMode");
        HashMap<String, String> bucket = new HashMap<>();
        bucket.put("name", "Cash");
        entry.put("buckets", List.of(bucket));
        HashMap<String, Object> metrics = new HashMap<>();
        metrics.put("todaysCollection", List.of(entry));
        Data data = NationalDashboardTestFixtures.sampleMetricData();
        data.setMetrics(metrics);
        assertNotNull(validator.verifyPayment(data, Set.of("Cash")));
    }
}