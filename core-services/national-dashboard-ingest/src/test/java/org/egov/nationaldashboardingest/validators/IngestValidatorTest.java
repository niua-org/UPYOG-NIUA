package org.egov.nationaldashboardingest.validators;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.repository.IngestDataRepository;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.IngestAckData;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.egov.nationaldashboardingest.web.models.MasterDataRequest;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IngestValidatorTest {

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
        props.setNationalDashboardpaymentChannel(List.of("Digital"));
        validator = new IngestValidator(
                props,
                new ObjectMapper(),
                new JsonProcessorUtil(),
                elasticSearchRepository,
                dataRepository,
                restTemplate,
                "http://mdms",
                "/mdms-v2/_search");
    }

    @Test
    void crossStateAndMasterChecks() {
        Data data = NationalDashboardTestFixtures.sampleMetricData();
        RequestInfo ok = NationalDashboardTestFixtures.requestInfo("state-uuid", "pb.amritsar");
        assertDoesNotThrow(() -> validator.verifyCrossStateRequest(data, ok));

        RequestInfo bad = NationalDashboardTestFixtures.requestInfo("other", "pb.amritsar");
        assertThrows(CustomException.class, () -> validator.verifyCrossStateRequest(data, bad));

        MasterDataRequest master = NationalDashboardTestFixtures.masterDataRequest();
        master.getRequestInfo().getUserInfo().getRoles().add(NationalDashboardTestFixtures.adaptorRole());
        assertDoesNotThrow(() -> validator.verifyCrossStateMasterDataRequest(master));
    }

    @Test
    void verifyDataStructure_happyPathAndFailures() {
        assertDoesNotThrow(() -> validator.verifyDataStructure(NationalDashboardTestFixtures.sampleMetricData()));

        Data badDate = NationalDashboardTestFixtures.sampleMetricData();
        badDate.setDate("bad");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(badDate));

        Data numericUlb = NationalDashboardTestFixtures.sampleMetricData();
        numericUlb.setUlb("12");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(numericUlb));

        Data unknownModule = NationalDashboardTestFixtures.sampleMetricData();
        unknownModule.setModule("XX");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(unknownModule));
    }

    @Test
    void verifyMasterDataStructure() {
        MasterData master = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        assertDoesNotThrow(() -> validator.verifyMasterDataStructure(master));

        MasterData incomplete = MasterData.builder()
                .financialYear("2023-24")
                .module("PT")
                .region("North")
                .state("Punjab")
                .ulb("amritsar")
                .metrics(new HashMap<>(Map.of("ulbName", "X")))
                .build();
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(incomplete));
    }

    @Test
    void verifyTenantAndMdmsHelpers() {
        Map<String, Object> mdms = mdmsResponse();
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class))).thenReturn(mdms);

        Data data = NationalDashboardTestFixtures.sampleMetricData();
        RequestInfo ri = NationalDashboardTestFixtures.requestInfo("u", "t");
        assertTrue(validator.verifyTenant(ri, List.of(data)));

        assertFalse(validator.verifyTenant(ri, List.of(Data.builder()
                .ulb("wrong")
                .state("Punjab")
                .build())));

        assertEquals(Set.of("RESIDENTIAL"), validator.verifyPropertyType(ri));
        assertEquals(Set.of("DIGITAL"), validator.verifyPaymentChannel(ri));

        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenThrow(new ResourceAccessException("down"));
        assertThrows(CustomException.class, () -> validator.verifyPropertyType(ri));

        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad", null, "err".getBytes(StandardCharsets.UTF_8), null));
        assertThrows(ServiceCallException.class, () -> validator.verifyPaymentChannel(ri));

    }

    @Test
    void verifyPaymentAndUsageOnSamplePayload() {
        Data sample = NationalDashboardTestFixtures.sampleMetricData();
        assertNotNull(validator.verifyPayment(sample, Set.of("Digital")));
        assertNotNull(validator.verifyUsage(sample, Set.of()));
    }

    @Test
    void usagePaymentAndDuplicates() {
        when(dataRepository.findIfRecordExists(anyList())).thenReturn(false);

        Data paymentData = paymentChannelMetricData();
        assertFalse(validator.verifyPayment(paymentData, Set.of("Cash")));

        Data common = NationalDashboardTestFixtures.sampleMetricData();
        common.setModule("COMMON");
        assertTrue(validator.verifyPayment(common, Set.of("Digital")));

        assertTrue(validator.verifyUsage(common, Set.of()));

        Data withUsage = usageMetricData();
        assertTrue(validator.verifyUsage(withUsage, Set.of("Residential")));

        Data data = NationalDashboardTestFixtures.sampleMetricData();
        IngestAckData ack = validator.verifyIfDataAlreadyIngested(List.of(data));
        assertFalse(ack.getAckEntities().isEmpty());

        List<Data> dup = List.of(data, NationalDashboardTestFixtures.sampleMetricData());
        assertThrows(CustomException.class, () -> validator.verifyIfDataAlreadyIngested(dup));
    }

    @Test
    void rejectsIngestWhenJdbcRecordAlreadyExists() {
        Data data = NationalDashboardTestFixtures.sampleMetricData();
        when(dataRepository.findIfRecordExists(anyList())).thenReturn(true);
        List<Data> ingestBatch = List.of(data);
        assertThrows(CustomException.class, () -> validator.verifyIfDataAlreadyIngested(ingestBatch));
    }

    @Test
    void rejectsDuplicateMasterDataInSearchIndex() {
        when(elasticSearchRepository.findIfRecordAlreadyExists(any())).thenReturn(1);
        MasterData ingestedMaster = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        assertThrows(CustomException.class, () -> validator.verifyIfMasterDataAlreadyIngested(ingestedMaster));
    }

    @Test
    void maxListSizeAndCamelCase() {
        IngestRequest req = IngestRequest.builder()
                .ingestData(new ArrayList<>())
                .build();
        for (int i = 0; i < 11; i++) {
            req.getIngestData().add(NationalDashboardTestFixtures.sampleMetricData());
        }
        assertThrows(CustomException.class, () -> validator.validateMaxDataListSize(req));
        assertEquals("Hello", IngestValidator.toCamelCase("hello"));
        assertNull(IngestValidator.toCamelCase(null));
    }

    @Test
    void stateListBuildsEmailMap() {
        when(restTemplate.postForObject(anyString(), any(MdmsCriteriaReq.class), eq(Map.class)))
                .thenReturn(mdmsResponse());
        RequestInfo ri = NationalDashboardTestFixtures.requestInfo("u", "t");
        Map<String, Map<String, Object>> map = validator.stateListMDMS(ri);
        assertTrue(map.containsKey("PB"));
        assertEquals("a@b.com", map.get("PB").get("email"));
    }

    private static Data paymentChannelMetricData() {
        HashMap<String, Object> collectionEntry = new HashMap<>();
        collectionEntry.put("groupBy", "paymentChannelType");
        HashMap<String, String> bucket = new HashMap<>();
        bucket.put("name", "DIGITAL");
        collectionEntry.put("buckets", List.of(bucket));

        HashMap<String, Object> metrics = new HashMap<>();
        metrics.put("todaysCollection", List.of(collectionEntry));
        metrics.put("transactions", 1);

        return Data.builder()
                .date("01-01-2024")
                .module("PT")
                .ward("W1")
                .ulb("pb.amritsar")
                .region("North")
                .state("Punjab")
                .metrics(metrics)
                .build();
    }

    private static Data usageMetricData() {
        Map<String, Object> metrics = new HashMap<>();
        List<HashMap<String, Object>> usage = new ArrayList<>();
        HashMap<String, Object> usageEntry = new HashMap<>();
        usageEntry.put("groupBy", "usageCategory");
        HashMap<String, Object> usageBucket = new HashMap<>();
        usageBucket.put("name", "Residential");
        usageBucket.put("value", 1);
        usageEntry.put("buckets", List.of(usageBucket));
        usage.add(usageEntry);
        metrics.put("todaysCollection", usage);
        return Data.builder()
                .date("01-01-2024")
                .module("PT")
                .ward("W1")
                .ulb("pb.amritsar")
                .region("North")
                .state("Punjab")
                .metrics(new HashMap<>(metrics))
                .build();
    }

    private static Map<String, Object> mdmsResponse() {
        Map<String, Object> tenant = new HashMap<>();
        tenant.put("nationalInfo", List.of(Map.of("code", "pb.amritsar", "stateName", "Punjab", "stateCode", "PB")));
        tenant.put("propertyType", List.of(Map.of("code", "RESIDENTIAL")));
        tenant.put("nationalInfoUser", List.of(Map.of(
                "stateCode", "PB",
                "emailId", "a@b.com",
                "NodalOfficerName", "Officer")));
        Map<String, Object> common = Map.of("PaymentChannel", List.of(Map.of("code", "DIGITAL")));
        return Map.of("MdmsRes", Map.of("tenant", tenant, "common-masters", common));
    }
}