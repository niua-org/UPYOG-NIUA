package org.egov.nationaldashboardingest.jacoco;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.repository.IngestDataRepository;
import org.egov.nationaldashboardingest.service.CustomIndexRequestDecoratorImpl;
import org.egov.nationaldashboardingest.service.impl.BatchIngestionProcessorImpl;
import org.egov.nationaldashboardingest.service.impl.BulkIngestServiceImpl;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.DelimitedStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.ExcelStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.IngestUtil;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.validators.IngestValidator;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.io.FileWriter;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JacocoNinetyNinePushTest {

    @Mock
    private ElasticSearchRepository elasticSearchRepository;
    @Mock
    private IngestDataRepository dataRepository;
    @Mock
    private RestTemplate restTemplate;
    @Mock
    private org.egov.nationaldashboardingest.producer.Producer producer;
    @Mock
    private org.egov.nationaldashboardingest.service.IngestService ingestService;
    @Mock
    private org.upyog.externalaudit.service.ExternalApiAuditLogger auditLogger;
    @Mock
    private ApplicationProperties applicationProperties;

    @Test
    void elasticSearchFindRecordAccessAndGenericErrors() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ElasticSearchRepository repo = new ElasticSearchRepository(restTemplate, new ObjectMapper(), props, producer);
        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenThrow(new ResourceAccessException("es down"));
        assertThrows(org.egov.tracer.model.CustomException.class,
                () -> repo.findIfRecordAlreadyExists(new StringBuilder("http://es")));

        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenThrow(new RuntimeException("other"));
        assertThrows(org.egov.tracer.model.CustomException.class,
                () -> repo.findIfRecordAlreadyExists(new StringBuilder("http://es")));
    }

    @Test
    void jsonProcessorDoubleBranch() throws Exception {
        JsonProcessorUtil util = new JsonProcessorUtil();
        var node = new ObjectMapper().readTree("{\"d\":1.25}");
        assertEquals(1.25, util.convertJsonNodeToNativeType(node.get("d")));
    }

    @Test
    void bulkIngestBlankStateBranch() {
        BulkIngestServiceImpl service = new BulkIngestServiceImpl(producer, applicationProperties);
        var req = org.egov.nationaldashboardingest.web.models.BulkIngestInitRequest.builder()
                .details(org.egov.nationaldashboardingest.web.models.BulkIngestInitDetail.builder()
                        .fileName("a.csv").stateCode("").build())
                .build();
        assertThrows(org.egov.tracer.model.CustomException.class, () -> service.init(req));
    }

    @Test
    void batchProcessorEmptyRowBranch() {
        var processor = new BatchIngestionProcessorImpl(ingestService, auditLogger, applicationProperties);
        processor.processBatchWithFallback(List.of(), null, new java.util.ArrayList<>());
    }

    @Test
    void ingestValidatorUsagePaymentSuccessPaths() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setNationalDashboardUsageTypePT(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannel(List.of("todaysCollection"));
        IngestValidator v = new IngestValidator(props, new ObjectMapper(), new JsonProcessorUtil(),
                elasticSearchRepository, dataRepository, restTemplate, "http://mdms", "/search");

        HashMap<String, Object> usageEntry = new HashMap<>();
        usageEntry.put("groupBy", "usageCategory");
        HashMap<String, Object> bucket = new HashMap<>();
        bucket.put("name", "Residential");
        bucket.put("value", 2);
        usageEntry.put("buckets", List.of(bucket));
        HashMap<String, Object> metrics = new HashMap<>();
        metrics.put("todaysCollection", List.of(usageEntry));
        Data usage = Data.builder().date("01-01-2024").module("PT").ward("W").ulb("u").region("R").state("S")
                .metrics(metrics).build();
        HashMap<String, Object> secondBucket = new HashMap<>();
        secondBucket.put("name", "Commercial");
        secondBucket.put("value", 1);
        usageEntry.put("buckets", List.of(bucket, secondBucket));
        assertTrue(v.verifyUsage(usage, Set.of("Residential", "Commercial")));

        HashMap<String, Object> payEntry = new HashMap<>();
        payEntry.put("groupBy", "paymentChannelType");
        HashMap<String, Object> payBucket = new HashMap<>();
        payBucket.put("name", "Digital");
        payBucket.put("value", 1);
        payEntry.put("buckets", List.of(payBucket));
        metrics.put("todaysCollection", List.of(payEntry));
        Data payment = Data.builder().date("01-01-2024").module("PT").ward("W").ulb("u").region("R").state("S")
                .metrics(new HashMap<>(metrics)).build();
        HashMap<String, Object> payBucket2 = new HashMap<>();
        payBucket2.put("name", "Cash");
        payBucket2.put("value", 2);
        payEntry.put("buckets", List.of(payBucket, payBucket2));
        assertTrue(v.verifyPayment(payment, Set.of("Digital", "Cash")));
        assertFalse(v.verifyPayment(payment, Set.of("Cash")));

        HashMap<String, Object> payMetrics = new HashMap<>();
        HashMap<String, Object> skip = new HashMap<>();
        skip.put("groupBy", "other");
        skip.put("buckets", List.of());
        payMetrics.put("todaysCollection", List.of(skip));
        Data skippedPayment = Data.builder().date("01-01-2024").module("PT").ward("W").ulb("u").region("R").state("S")
                .metrics(payMetrics).build();
        assertFalse(v.verifyPayment(skippedPayment, Set.of("Digital")));

        assertEquals("", IngestValidator.toCamelCase(""));

        Data dotRegion = NationalDashboardTestFixtures.sampleMetricData();
        dotRegion.setRegion(".");
        assertThrows(org.egov.tracer.model.CustomException.class, () -> v.verifyDataStructure(dotRegion));

        assertTrue((Boolean) ReflectionTestUtils.invokeMethod(v, "isValidSystemDefinedDateFormat", "01-01-2024"));
        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(v, "isValidSystemDefinedDateFormat", "1-1-2024"));

        when(restTemplate.postForObject(anyString(), any(), eq(Map.class))).thenReturn(Map.of(
                "MdmsRes", Map.of("tenant", Map.of("nationalInfo",
                        List.of(Map.of("code", "pb.amritsar", "stateName", "Punjab"))))));
        assertTrue(v.verifyTenant(NationalDashboardTestFixtures.requestInfo("u", "t"),
                List.of(NationalDashboardTestFixtures.sampleMetricData())));
    }

    @Test
    void customDecoratorCommonJsonError() throws Exception {
        ObjectMapper spy = spy(new ObjectMapper());
        var decorator = new CustomIndexRequestDecoratorImpl(spy, new JsonProcessorUtil(), new IngestUtil());
        doThrow(new JsonProcessingException("x") {}).when(spy).writeValueAsString(any(Data.class));
        assertThrows(org.egov.tracer.model.CustomException.class,
                () -> decorator.createFlattenedIndexRequestForCommon(NationalDashboardTestFixtures.sampleMetricData()));
    }

    @Test
    void delimitedMetricsJsonMerge() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        var reader = new DelimitedStreamingBatchReader(new ObjectMapper(), props);
        File f = File.createTempFile("metrics-merge", ".csv");
        try (FileWriter w = new FileWriter(f)) {
            w.write("date,module,state,ulb,ward,region,metrics\n");
            w.write("01-01-2024,PT,S,U,W,R,\"{\\\"transactions\\\":7,\\\"extra\\\":2}\"\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(f, ",", list -> {}));
        f.delete();
    }

    @Test
    void excelStreamingPrivateRowHelpers() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(new ObjectMapper(), props);

        Method isRowEmpty = ExcelStreamingBatchReader.class.getDeclaredMethod("isRowEmpty", Row.class);
        isRowEmpty.setAccessible(true);
        assertTrue((boolean) isRowEmpty.invoke(reader, new Object[] { null }));

        Row row = mock(Row.class);
        when(row.getFirstCellNum()).thenReturn((short) 0);
        when(row.getLastCellNum()).thenReturn((short) 1);
        Cell cell = mock(Cell.class);
        when(row.getCell(0)).thenReturn(cell);
        when(cell.getCellType()).thenReturn(CellType.STRING);
        when(cell.toString()).thenReturn("data");
        assertFalse((boolean) isRowEmpty.invoke(reader, row));

    }
}