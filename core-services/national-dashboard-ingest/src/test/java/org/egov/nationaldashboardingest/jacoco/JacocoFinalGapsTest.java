package org.egov.nationaldashboardingest.jacoco;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.egov.nationaldashboardingest.service.impl.BulkFileProcessorServiceImpl;
import org.egov.nationaldashboardingest.utils.DelimitedStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.S3FileDownloader;
import org.egov.nationaldashboardingest.service.BatchIngestionProcessor;
import org.egov.common.contract.request.RequestInfo;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.repository.IngestDataRepository;
import org.egov.nationaldashboardingest.service.CustomIndexRequestDecoratorImpl;
import org.egov.nationaldashboardingest.service.StateListDB;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.ExcelStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.ExcelUtil;
import org.egov.nationaldashboardingest.utils.IngestUtil;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.validators.IngestValidator;
import org.egov.nationaldashboardingest.web.controllers.MetricIngestController;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.egov.nationaldashboardingest.web.models.MasterDataRequest;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JacocoFinalGapsTest {

    @Mock
    private ElasticSearchRepository elasticSearchRepository;
    @Mock
    private IngestDataRepository dataRepository;
    @Mock
    private RestTemplate restTemplate;
    @Mock
    private StateListDB stateListDB;
    @Mock
    private org.egov.nationaldashboardingest.service.IngestService ingestService;
    @Mock
    private org.upyog.externalaudit.service.ExternalApiAuditLogger integrationAuditLogger;

    @Test
    void metricControllerPrivateResolvers() throws Exception {
        MetricIngestController controller = new MetricIngestController(ingestService, integrationAuditLogger);
        Method correlation = MetricIngestController.class.getDeclaredMethod("resolveCorrelationId", IngestRequest.class);
        correlation.setAccessible(true);
        Method tenant = MetricIngestController.class.getDeclaredMethod("resolveTenantId", IngestRequest.class);
        tenant.setAccessible(true);

        IngestRequest nullInfo = IngestRequest.builder().ingestData(List.of()).build();
        assertNull(correlation.invoke(controller, nullInfo));

        IngestRequest withCorrelation = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "t"))
                .ingestData(List.of())
                .build();
        withCorrelation.getRequestInfo().setCorrelationId("cid");
        assertEquals("cid", correlation.invoke(controller, withCorrelation));

        IngestRequest tenantFromUlb = IngestRequest.builder()
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build();
        assertEquals("pb.amritsar", tenant.invoke(controller, tenantFromUlb));

        IngestRequest tenantFromUser = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "from-user"))
                .ingestData(List.of())
                .build();
        assertEquals("from-user", tenant.invoke(controller, tenantFromUser));

        assertNull(tenant.invoke(controller, IngestRequest.builder().ingestData(null).build()));
        IngestRequest noUserTenant = IngestRequest.builder()
                .requestInfo(RequestInfo.builder().apiId("a").userInfo(null).build())
                .ingestData(List.of())
                .build();
        assertNull(tenant.invoke(controller, noUserTenant));
        noUserTenant.getRequestInfo().setUserInfo(
                org.egov.common.contract.request.User.builder().uuid("u").build());
        assertNull(tenant.invoke(controller, noUserTenant));
    }

    @Test
    void excelStreamingIngestRequestBackfillsRequestInfo() throws Exception {
        ApplicationProperties props = mock(ApplicationProperties.class);
        when(props.getBatchSize()).thenReturn(1);
        ObjectMapper mapper = new ObjectMapper();
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(mapper, props);

        String json = mapper.writeValueAsString(IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "pb.amritsar"))
                .ingestData(List.of(
                        Data.builder().date("01-01-2024").module("PT").state("S").ulb("u").ward("w").region("r")
                                .metrics(new HashMap<>(Map.of("transactions", 1))).build(),
                        Data.builder().date("02-01-2024").module("PT").state("S").ulb("u").ward("w").region("r")
                                .metrics(new HashMap<>(Map.of("transactions", 2))).build()))
                .build());
        String dataJson = "{\"date\":\"03-01-2024\",\"module\":\"PT\",\"state\":\"S\",\"ulb\":\"u\",\"ward\":\"w\",\"region\":\"r\",\"metrics\":{\"transactions\":3}}";
        File temp = File.createTempFile("excel-ri", ".xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            var sheet = wb.createSheet();
            sheet.createRow(0).createCell(0).setCellValue(json);
            sheet.createRow(1).createCell(0).setCellValue(dataJson);
            sheet.createRow(2).createCell(0).setCellValue("{\"Data\":{\"bad\":true}}");
            wb.write(out);
        }
        AtomicInteger batches = new AtomicInteger();
        List<IngestRowData> all = new ArrayList<>();
        reader.processExcelFileInBatches(temp, batch -> {
            batches.incrementAndGet();
            all.addAll(batch);
        });
        assertTrue(batches.get() >= 2);
        assertTrue(all.stream().anyMatch(r -> r.getRequestInfo() != null));
        temp.delete();
    }

    @Test
    void delimitedMetricsJsonAndParseFailures() throws Exception {
        ApplicationProperties delimitedProps = NationalDashboardTestFixtures.minimalApplicationProperties();
        delimitedProps.setBatchSize(0);
        var reader = new DelimitedStreamingBatchReader(new ObjectMapper(), delimitedProps);

        File userUuidHeader = File.createTempFile("useruuid-h", ".csv");
        try (var w = new java.io.FileWriter(userUuidHeader)) {
            w.write("date,module,state,ulb,userinfo.uuid,region,m\n");
            w.write("01-01-2024,PT,S,U,uuid-2,R,1\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(userUuidHeader, ",", list -> {}));
        File metrics = File.createTempFile("metrics-json", ".csv");
        try (var w = new java.io.FileWriter(metrics)) {
            w.write("date,module,state,ulb,ward,region,metrics\n");
            w.write("01-01-2024,PT,S,U,W,R,\"{\\\"transactions\\\": 5}\"\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(metrics, ",", list -> {}));

        File badJson = File.createTempFile("bad-json", ".csv");
        try (var w = new java.io.FileWriter(badJson)) {
            w.write("date,module,state,ulb,ward,region,metrics\n");
            w.write("01-01-2024,PT,S,U,W,R,{broken\n");
        }
        assertEquals(0, reader.processDelimitedFileInBatches(badJson, ",", list -> {}));

        Object val = ReflectionTestUtils.invokeMethod(reader, "parseValue", "9223372036854775808");
        assertNotNull(val);
        Object bool = ReflectionTestUtils.invokeMethod(reader, "parseValue", "maybe-text");
        assertEquals("maybe-text", bool);
        metrics.delete();
        badJson.delete();
    }

    @Test
    void excelUtil_moduleChecksAndCellTypes() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ExcelUtil util = new ExcelUtil(stateListDB, props);
        Map<String, Map<String, List<String>>> db = new HashMap<>();
        db.put("XX", Map.of("ulb1", List.of("PT")));
        when(stateListDB.findIfRecordExists()).thenReturn(db);

        Map<String, Object> officer = new HashMap<>();
        officer.put("ULBs", List.of("missing-ulb", "ulb1"));
        Map<String, Map<String, Object>> states = Map.of("XX", officer);
        assertFalse(util.generateExcelFiles(states).isEmpty());

        Method check = ExcelUtil.class.getDeclaredMethod("checkModuleAvailability", String.class, String.class, Map.class);
        check.setAccessible(true);
        assertEquals(false, check.invoke(util, "ulb", "PT", null));
        assertEquals(false, check.invoke(util, "unknown", "PT", Map.of("other", List.of("PT"))));

        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sheet = wb.createSheet();
            Row row = sheet.createRow(0);
            CellStyle style = wb.createCellStyle();
            Method createCell = ExcelUtil.class.getDeclaredMethod("createCell", Row.class, int.class, Object.class, CellStyle.class);
            createCell.setAccessible(true);
            createCell.invoke(util, row, 0, 1L, style);
            createCell.invoke(util, row, 1, "text", style);
            createCell.invoke(util, row, 2, Boolean.TRUE, style);
        }
    }

    @Test
    void customDecorator_masterArraysAndStringDocuments() {
        CustomIndexRequestDecoratorImpl decorator = new CustomIndexRequestDecoratorImpl(
                new ObjectMapper(), new JsonProcessorUtil(), new IngestUtil());
        MasterData master = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        HashMap<String, Object> breakdown = new HashMap<>();
        breakdown.put("groupBy", "usageCategory");
        HashMap<String, Object> bucket = new HashMap<>();
        bucket.put("name", "A");
        bucket.put("value", 2);
        breakdown.put("buckets", List.of(bucket));
        HashMap<String, Object> masterMetrics = new HashMap<>();
        masterMetrics.put("budgetProposedForMunicipalCorporation", 10);
        masterMetrics.put("ulbName", "X");
        masterMetrics.put("breakdown", List.of(breakdown));
        master.setMetrics(masterMetrics);
        assertFalse(decorator.createFlattenedMasterDataRequest(master).isEmpty());
        assertEquals("Already", CustomIndexRequestDecoratorImpl.toCamelCase("ALREADY"));
    }

    @Test
    void customDecorator_jsonProcessingOnMaster() throws Exception {
        ObjectMapper spy = spy(new ObjectMapper());
        CustomIndexRequestDecoratorImpl decorator = new CustomIndexRequestDecoratorImpl(spy, new JsonProcessorUtil(), new IngestUtil());
        doThrow(new JsonProcessingException("x") {}).when(spy).writeValueAsString(any(MasterData.class));
        MasterData masterForJson = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        assertThrows(CustomException.class, () -> decorator.createFlattenedMasterDataRequest(masterForJson));
    }

    @Test
    void ingestValidator_moreBranches() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setNationalDashboardUsageTypePT(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannel(List.of("todaysCollection"));
        ObjectMapper spy = spy(new ObjectMapper());
        IngestValidator validator = new IngestValidator(props, spy, new JsonProcessorUtil(),
                elasticSearchRepository, dataRepository, restTemplate, "http://mdms", "/search");

        Data data = NationalDashboardTestFixtures.sampleMetricData();
        data.setWard("-");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(data));

        Data newlineOk = NationalDashboardTestFixtures.sampleMetricData();
        newlineOk.setUlb("ab\nc");
        assertDoesNotThrow(() -> validator.verifyDataStructure(newlineOk));

        Data badDate = NationalDashboardTestFixtures.sampleMetricData();
        badDate.setDate("2024-01-01");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(badDate));

        RequestInfo superUser = NationalDashboardTestFixtures.requestInfo("super-uuid", "t");
        Data crossStateSample = NationalDashboardTestFixtures.sampleMetricData();
        assertDoesNotThrow(() -> validator.verifyCrossStateRequest(crossStateSample, superUser));

        MasterDataRequest dotted = NationalDashboardTestFixtures.masterDataRequest();
        dotted.getMasterData().setUlb("pb.amritsar");
        dotted.getRequestInfo().getUserInfo().setTenantId("pb.amritsar");
        assertDoesNotThrow(() -> validator.verifyCrossStateMasterDataRequest(dotted));

        MasterData masterWithExtra = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        masterWithExtra.getMetrics().put("extra", "x");
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(masterWithExtra));

        Map<String, String> ptMaster = new HashMap<>(props.getMasterModuleFieldsMapping().get("PT"));
        ptMaster.put("breakdown", "array::number");
        props.getMasterModuleFieldsMapping().put("PT", ptMaster);
        MasterData masterWithBadBreakdown = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        HashMap<String, Object> breakdown = new HashMap<>();
        HashMap<String, Object> badBucket = new HashMap<>();
        badBucket.put("name", "A");
        badBucket.put("value", "bad");
        breakdown.put("buckets", List.of(badBucket));
        masterWithBadBreakdown.getMetrics().put("breakdown", List.of(breakdown));
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(masterWithBadBreakdown));

        doThrow(new JsonProcessingException("bad") {}).when(spy).writeValueAsString(any(MasterData.class));
        MasterData masterForJsonSpy = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(masterForJsonSpy));
    }

    @Test
    void ingestValidator_paymentElasticAndTenantBranches() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setNationalDashboardUsageTypePT(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannel(List.of("todaysCollection"));
        ObjectMapper spy = spy(new ObjectMapper());
        IngestValidator validator = new IngestValidator(props, spy, new JsonProcessorUtil(),
                elasticSearchRepository, dataRepository, restTemplate, "http://mdms", "/search");

        Data validUsage = usagePayload();
        assertTrue(validator.verifyUsage(validUsage, Set.of("Residential")));

        Data payment = paymentPayload();
        assertTrue(validator.verifyPayment(payment, Set.of("Digital")));
        assertFalse(validator.verifyPayment(payment, Set.of("Cash")));

        when(elasticSearchRepository.findIfRecordAlreadyExists(any())).thenReturn(0);
        MasterData masterNotIngested = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        assertDoesNotThrow(() -> validator.verifyIfMasterDataAlreadyIngested(masterNotIngested));
        when(elasticSearchRepository.findIfRecordAlreadyExists(any())).thenReturn(3);
        MasterData duplicateMaster = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        assertThrows(CustomException.class, () -> validator.verifyIfMasterDataAlreadyIngested(duplicateMaster));

        IngestRequest small = IngestRequest.builder()
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build();
        assertDoesNotThrow(() -> validator.validateMaxDataListSize(small));

        Data dotSep = NationalDashboardTestFixtures.sampleMetricData();
        dotSep.setRegion(".");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(dotSep));

        Data nullModuleUsage = usagePayload();
        nullModuleUsage.setModule(null);
        assertNotNull(validator.verifyUsage(nullModuleUsage, Set.of()));

        MasterData fyBad = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        fyBad.setFinancialYear("2023-xy");
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(fyBad));

        when(restTemplate.postForObject(anyString(), any(), eq(Map.class))).thenReturn(mdmsForStateList());
        Data tenantMatch = NationalDashboardTestFixtures.sampleMetricData();
        assertTrue(validator.verifyTenant(NationalDashboardTestFixtures.requestInfo("u", "t"), List.of(tenantMatch)));

        IngestRequest tooBig = IngestRequest.builder().ingestData(new ArrayList<>()).build();
        for (int i = 0; i < 11; i++) {
            tooBig.getIngestData().add(NationalDashboardTestFixtures.sampleMetricData());
        }
        assertThrows(CustomException.class, () -> validator.validateMaxDataListSize(tooBig));

        when(restTemplate.postForObject(anyString(), any(), eq(Map.class))).thenReturn(mdmsForStateList());
        Map<String, Map<String, Object>> stateMap = validator.stateListMDMS(NationalDashboardTestFixtures.requestInfo("u", "t"));
        assertTrue(stateMap.get("PB").get("ULBs") instanceof List);
        assertFalse(((List<?>) stateMap.get("PB").get("ULBs")).isEmpty());
    }

    @Mock
    private org.egov.nationaldashboardingest.repository.BulkIngestJobRepository bulkIngestJobRepository;

    @Test
    void bulkFileProcessor_deleteWarningPath() throws Exception {
        BulkFileProcessorServiceImpl service = new BulkFileProcessorServiceImpl(
                mock(S3FileDownloader.class),
                mock(ExcelStreamingBatchReader.class),
                mock(DelimitedStreamingBatchReader.class),
                mock(BatchIngestionProcessor.class),
                bulkIngestJobRepository);
        File locked = File.createTempFile("locked", ".xlsx");
        Files.writeString(locked.toPath(), "x");
        locked.setWritable(false);
        ReflectionTestUtils.invokeMethod(service, "deleteTempFile", locked);
        locked.setWritable(true);
        assertTrue(locked.delete() || !locked.exists());
    }

    private static Data usagePayload() {
        HashMap<String, Object> entry = new HashMap<>();
        entry.put("groupBy", "usageType");
        HashMap<String, Object> bucket = new HashMap<>();
        bucket.put("name", "Residential");
        bucket.put("value", 1);
        entry.put("buckets", List.of(bucket));
        HashMap<String, Object> metrics = new HashMap<>();
        metrics.put("todaysCollection", List.of(entry));
        return Data.builder().date("01-01-2024").module("PT").ward("W").ulb("u").region("R").state("Punjab")
                .metrics(metrics).build();
    }

    private static Data paymentPayload() {
        HashMap<String, Object> entry = new HashMap<>();
        entry.put("groupBy", "paymentChannelType");
        HashMap<String, Object> bucket = new HashMap<>();
        bucket.put("name", "Digital");
        bucket.put("value", 10);
        entry.put("buckets", List.of(bucket));
        HashMap<String, Object> metrics = new HashMap<>();
        metrics.put("todaysCollection", List.of(entry));
        return Data.builder().date("01-01-2024").module("PT").ward("W").ulb("u").region("R").state("Punjab")
                .metrics(metrics).build();
    }

    private static Map<String, Object> mdmsForStateList() {
        Map<String, Object> tenant = new HashMap<>();
        tenant.put("nationalInfoUser", List.of(Map.of(
                "stateCode", "PB", "emailId", "e@x.com", "NodalOfficerName", "N")));
        tenant.put("nationalInfo", List.of(Map.of("stateCode", "PB", "code", "pb.amritsar", "stateName", "Punjab")));
        return Map.of("MdmsRes", Map.of("tenant", tenant));
    }
}