package org.egov.nationaldashboardingest.jacoco;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import com.amazonaws.services.s3.model.GetObjectRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.egov.common.contract.request.RequestInfo;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.consumer.BulkIngestListener;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.repository.IngestDataRepository;
import org.egov.nationaldashboardingest.repository.querybuilder.NSSQueryBuilder;
import org.egov.nationaldashboardingest.service.BatchIngestionProcessor;
import org.egov.nationaldashboardingest.service.CustomIndexRequestDecoratorImpl;
import org.egov.nationaldashboardingest.service.IngestService;
import org.egov.nationaldashboardingest.service.impl.BatchIngestionProcessorImpl;
import org.egov.nationaldashboardingest.service.impl.BulkFileProcessorServiceImpl;
import org.egov.nationaldashboardingest.service.impl.BulkIngestServiceImpl;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.BulkIngestConstants;
import org.egov.nationaldashboardingest.utils.DelimitedStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.EmailUtil;
import org.egov.nationaldashboardingest.utils.ExcelStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.ExcelUtil;
import org.egov.nationaldashboardingest.utils.IngestUtil;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.utils.S3FileDownloader;
import org.egov.nationaldashboardingest.validators.IngestValidator;
import org.egov.nationaldashboardingest.web.models.BulkIngestInitDetail;
import org.egov.nationaldashboardingest.web.models.BulkIngestInitRequest;
import org.egov.nationaldashboardingest.web.models.BulkIngestJob;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.IngestAckData;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.egov.nationaldashboardingest.web.models.MasterDataRequest;
import org.egov.nationaldashboardingest.web.controllers.MetricIngestController;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;
import org.upyog.externalaudit.service.ExternalApiAuditLogger;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JacocoRemainingCoverageTest {

    @Mock
    private ElasticSearchRepository elasticSearchRepository;
    @Mock
    private IngestDataRepository dataRepository;
    @Mock
    private RestTemplate restTemplate;
    @Mock
    private Producer producer;
    @Mock
    private org.egov.nationaldashboardingest.service.CustomIndexRequestDecorator decorator;
    @Mock
    private ApplicationProperties applicationProperties;
    @Mock
    private IngestValidator ingestValidator;
    @Mock
    private IngestService ingestService;
    @Mock
    private ExternalApiAuditLogger integrationAuditLogger;
    @Mock
    private org.egov.nationaldashboardingest.repository.BulkIngestJobRepository bulkIngestJobRepository;
    @Mock
    private org.egov.nationaldashboardingest.utils.S3FileDownloader s3FileDownloader;
    @Mock
    private ExcelStreamingBatchReader excelStreamingBatchReader;
    @Mock
    private DelimitedStreamingBatchReader delimitedStreamingBatchReader;
    @Mock
    private BatchIngestionProcessor batchIngestionProcessor;
    @Mock
    private ExcelUtil excelUtil;
    @Mock
    private org.egov.nationaldashboardingest.service.BulkFileProcessorService bulkFileProcessorService;
    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void metricIngestController_resolvesCorrelationAndTenantBranches() {
        MetricIngestController controller = new MetricIngestController(ingestService, integrationAuditLogger);
        when(integrationAuditLogger.logInboundApi(any(), any())).thenAnswer(inv -> inv.getArgument(1, java.util.function.Supplier.class).get());
        when(ingestService.ingestData(any())).thenReturn(List.of());

        IngestRequest noCorrelation = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "tenant-only"))
                .ingestData(List.of())
                .build();
        noCorrelation.getRequestInfo().setCorrelationId("  ");
        assertEquals(HttpStatus.OK, controller.create(noCorrelation).getStatusCode());

        IngestRequest noTenant = IngestRequest.builder()
                .requestInfo(RequestInfo.builder().apiId("a").build())
                .ingestData(List.of())
                .build();
        assertEquals(HttpStatus.OK, controller.create(noTenant).getStatusCode());
    }

    @Test
    void bulkIngestService_initValidationAndCustomExceptionBranches() {
        BulkIngestServiceImpl service = new BulkIngestServiceImpl(producer, applicationProperties);
        BulkIngestInitRequest base = BulkIngestInitRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "t"))
                .details(BulkIngestInitDetail.builder().fileName("f.xlsx").stateCode("PB").build())
                .build();
        when(applicationProperties.getBulkIngestTopic()).thenReturn("topic");

        BulkIngestInitRequest blankState = BulkIngestInitRequest.builder()
                .details(BulkIngestInitDetail.builder().fileName("f.xlsx").stateCode(" ").build())
                .build();
        assertThrows(CustomException.class, () -> service.init(blankState));

        BulkIngestInitRequest blankFile = BulkIngestInitRequest.builder()
                .details(BulkIngestInitDetail.builder().fileName(" ").stateCode("PB").build())
                .build();
        assertThrows(CustomException.class, () -> service.init(blankFile));

        doThrow(new CustomException(BulkIngestConstants.ERR_CODE_ALREADY_EXISTS, "exists"))
                .when(producer).push(anyString(), anyString(), any());
        assertEquals(BulkIngestConstants.STATUS_CODE_ALREADY_PRESENT, service.init(base));

        doThrow(new CustomException("OTHER", "x")).when(producer).push(anyString(), anyString(), any());
        assertEquals(BulkIngestConstants.STATUS_CODE_FAILED, service.init(base));
    }

    @Test
    void bulkFileProcessor_coversFailureSkipAndDelimitedTypePaths() throws Exception {
        BulkFileProcessorServiceImpl service = new BulkFileProcessorServiceImpl(
                s3FileDownloader, excelStreamingBatchReader, delimitedStreamingBatchReader,
                batchIngestionProcessor, bulkIngestJobRepository);

        BulkIngestInitDetail missingName = BulkIngestInitDetail.builder().stateCode("PB").build();
        service.processBulkFile(missingName);

        BulkIngestInitDetail detail = BulkIngestInitDetail.builder().fileName("retry.data").stateCode(null).build();
        when(bulkIngestJobRepository.findByFileName("retry.data")).thenReturn(Optional.of(
                BulkIngestJob.builder().id("id-1").status("FAILED").build()));
        when(s3FileDownloader.downloadFileFromS3("retry.data")).thenReturn(null);
        service.processBulkFile(detail);
        verify(bulkIngestJobRepository).updateJobStatus(eq("id-1"), eq(BulkIngestConstants.JOB_STATUS_FAILED), eq(0), eq(0), anyLong());

        BulkIngestInitDetail byType = BulkIngestInitDetail.builder().fileName("plain.dat").fileType("CSV").build();
        when(bulkIngestJobRepository.findByFileName("plain.dat")).thenReturn(Optional.empty());
        File csv = File.createTempFile("plain", ".dat");
        when(s3FileDownloader.downloadFileFromS3("plain.dat")).thenReturn(csv);
        when(delimitedStreamingBatchReader.processDelimitedFileInBatches(eq(csv), isNull(), any())).thenReturn(1);
        service.processBulkFile(byType);
        verify(delimitedStreamingBatchReader).processDelimitedFileInBatches(eq(csv), isNull(), any());

        BulkIngestInitDetail boom = BulkIngestInitDetail.builder().fileName("boom.xlsx").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("boom.xlsx")).thenReturn(Optional.empty());
        File x = File.createTempFile("boom", ".xlsx");
        when(s3FileDownloader.downloadFileFromS3("boom.xlsx")).thenReturn(x);
        when(excelStreamingBatchReader.processExcelFileInBatches(eq(x), any())).thenThrow(new RuntimeException("io"));
        service.processBulkFile(boom);
        verify(bulkIngestJobRepository, atLeastOnce()).updateJobStatus(anyString(), eq(BulkIngestConstants.JOB_STATUS_FAILED), eq(0), eq(0), anyLong());
    }

    @Test
    void batchIngestionProcessor_fallbackTenantAndRequestInfo() {
        BatchIngestionProcessorImpl processor = new BatchIngestionProcessorImpl(ingestService, integrationAuditLogger, applicationProperties);
        List<Map<String, Object>> failures = new ArrayList<>();

        Data stateOnly = Data.builder().date("01-01-2024").module("PT").state("pb").build();
        IngestRowData nullRow = IngestRowData.builder().data(null).build();
        processor.processBatchWithFallback(Arrays.asList(null, nullRow), null, failures);

        Map<String, String> users = new HashMap<>();
        users.put("SUPERUUID", "configured-super");
        when(applicationProperties.getNationalDashboardUser()).thenReturn(users);
        when(integrationAuditLogger.logInboundApi(any(), any())).thenAnswer(inv -> inv.getArgument(1, java.util.function.Supplier.class).get());
        when(ingestService.ingestData(any())).thenReturn(List.of(1));

        IngestRowData bare = IngestRowData.builder().data(stateOnly).build();
        processor.processBatchWithFallback(List.of(bare), null, failures);
        verify(ingestService).ingestData(any());

        RequestInfo rowInfo = NationalDashboardTestFixtures.requestInfo("u", "t");
        IngestRowData withInfo = IngestRowData.builder()
                .requestInfo(rowInfo)
                .data(NationalDashboardTestFixtures.sampleMetricData())
                .build();
        processor.processBatchWithFallback(List.of(withInfo), NationalDashboardTestFixtures.requestInfo("d", "d"), failures);
    }

    @Test
    void jsonProcessorUtil_longAndNullBranches() throws Exception {
        JsonProcessorUtil util = new JsonProcessorUtil();
        ObjectNode node = objectMapper.createObjectNode();
        node.put("big", Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, util.convertJsonNodeToNativeType(node.get("big")));
        assertNull(util.convertJsonNodeToNativeType(objectMapper.readTree("{\"x\":[]}").get("x")));

        ObjectNode base = objectMapper.createObjectNode();
        util.addAppropriateBoxedTypeValueToBaseDocument(base, "big", Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, base.get("big").asLong());
    }

    @Test
    void customDecorator_scalarOnlyAndUsageTypeAndErrors() throws Exception {
        ObjectMapper spyMapper = spy(new ObjectMapper());
        CustomIndexRequestDecoratorImpl decoratorImpl = new CustomIndexRequestDecoratorImpl(spyMapper, new JsonProcessorUtil(), new IngestUtil());

        Data scalarOnly = Data.builder()
                .date("01-01-2024").module("COMMON").ward("W").ulb("u").region("R").state("S")
                .metrics(new HashMap<>(Map.of("transactions", 3)))
                .build();
        assertEquals(1, decoratorImpl.createFlattenedIndexRequestForCommon(scalarOnly).size());

        MasterData master = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        master.setMetrics(new HashMap<>(Map.of("budgetProposedForMunicipalCorporation", 1)));
        assertEquals(1, decoratorImpl.createFlattenedMasterDataRequest(master).size());

        Map<String, Object> metrics = new HashMap<>();
        metrics.put("todaysCollection", List.of(Map.of(
                "groupBy", "usageType",
                "buckets", List.of(Map.of("name", "mixed use", "value", 4)))));
        metrics.put("transactions", 1);
        Data usageTypeData = Data.builder()
                .date("01-01-2024").module("PT").ward("W").ulb("u").region("R").state("S")
                .metrics(new HashMap<>(metrics))
                .build();
        assertFalse(decoratorImpl.createFlattenedIndexRequest(usageTypeData).isEmpty());

        assertEquals("", CustomIndexRequestDecoratorImpl.toCamelCase(""));
        assertEquals("A B", CustomIndexRequestDecoratorImpl.toCamelCase("a b"));

        doThrow(new JsonProcessingException("bad") {}).when(spyMapper).writeValueAsString(any(Data.class));
        Data metricForJsonError = NationalDashboardTestFixtures.sampleMetricData();
        assertThrows(CustomException.class, () -> decoratorImpl.createFlattenedIndexRequest(metricForJsonError));

        reset(spyMapper);
        ObjectMapper spy2 = spy(new ObjectMapper());
        CustomIndexRequestDecoratorImpl decorator2 = new CustomIndexRequestDecoratorImpl(spy2, new JsonProcessorUtil(), new IngestUtil());
        doThrow(new JsonProcessingException("bad") {}).when(spy2).readTree(anyString());
        Data withBuckets = NationalDashboardTestFixtures.sampleMetricData();
        Data bucketCoverageData = withBuckets;
        assertThrows(CustomException.class, () -> decorator2.createFlattenedIndexRequest(bucketCoverageData));
    }

    @Test
    void excelStreamingBatchReader_coversIngestRequestAndFinalBatchBackfill() throws Exception {
        ApplicationProperties props = mock(ApplicationProperties.class);
        when(props.getBatchSize()).thenReturn(1);
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(objectMapper, props);

        File temp = File.createTempFile("excel-ingest-full", ".xlsx");
        String ingestRequestJson = objectMapper.writeValueAsString(IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u1", "pb.amritsar"))
                .ingestData(List.of(
                        NationalDashboardTestFixtures.sampleMetricData(),
                        NationalDashboardTestFixtures.sampleMetricData()))
                .build());
        String badJson = "{\"Data\":{\"date\":\"01-01-2024\",\"ulb\":\"u\"}}";
        try (XSSFWorkbook workbook = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            var sheet = workbook.createSheet();
            sheet.createRow(0); // empty
            var invalid = sheet.createRow(1);
            invalid.createCell(0).setCellValue("{not-json");
            var dataOnly = sheet.createRow(2);
            dataOnly.createCell(0).setCellValue(badJson);
            var ingestRow = sheet.createRow(3);
            ingestRow.createCell(0).setCellValue(ingestRequestJson);
            var brokenMetrics = sheet.createRow(4);
            brokenMetrics.createCell(0).setCellValue("01-01-2024");
            brokenMetrics.createCell(6).setCellValue("{bad");
            workbook.write(out);
        }
        AtomicInteger batches = new AtomicInteger();
        assertTrue(reader.processExcelFileInBatches(temp, b -> batches.incrementAndGet()) >= 2);
        assertTrue(batches.get() >= 2);
        temp.delete();
    }

    @Test
    void delimitedReader_nullPropertiesAndEdgeRows() throws Exception {
        DelimitedStreamingBatchReader reader = new DelimitedStreamingBatchReader(objectMapper, null);

        File withBlank = File.createTempFile("blankline", ".csv");
        try (FileWriter w = new FileWriter(withBlank)) {
            w.write("date,module,state,ulb,ward,region,val\n");
            w.write("\n");
            w.write("01-01-2024,PT,S,U,W,R,1\n");
            w.write(",PT,S,U,W,R,2\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(withBlank, ",", list -> {}));

        File longVal = File.createTempFile("longval", ".csv");
        try (FileWriter w = new FileWriter(longVal)) {
            w.write("date,module,state,ulb,ward,region,big\n");
            w.write("01-01-2024,PT,S,U,W,R,9999999999999\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(longVal, ",", list -> {}));

        File shortRow = File.createTempFile("short", ".csv");
        try (FileWriter w = new FileWriter(shortRow)) {
            w.write("date,module,state,ulb,ward,region,extra\n");
            w.write("01-01-2024,PT\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(shortRow, ",", list -> {}));

        File uuidNoUlb = File.createTempFile("uuid-state", ".csv");
        try (FileWriter w = new FileWriter(uuidNoUlb)) {
            w.write("date,module,state,ulb,user_uuid,region,val\n");
            w.write("01-01-2024,PT,S,,uuid-99,R,1\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(uuidNoUlb, ",", list -> {}));

        File corrupt = File.createTempFile("corrupt", ".csv");
        corrupt.setReadable(false);
        assertThrows(CustomException.class, () -> reader.processDelimitedFileInBatches(corrupt, ",", list -> {}));
    }

    @Test
    void elasticSearchRepository_exceptionBranches() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ElasticSearchRepository repository = new ElasticSearchRepository(restTemplate, objectMapper, props, producer);

        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenThrow(new RuntimeException("boom"));
        StringBuilder elasticsearchUri = new StringBuilder("http://es");
        assertThrows(CustomException.class, () -> repository.findIfRecordAlreadyExists(elasticsearchUri));

        props.setMaxDataSizeKafka(10);
        var node = objectMapper.createObjectNode();
        repository.pushDataToKafkaConnector(Map.of("idx", List.of(node)));
        verify(producer, times(1)).push(eq("persist-national-records"), any());
    }

    @Test
    void s3Downloader_successPath() {
        ApplicationProperties props = new ApplicationProperties();
        props.setAwsS3AccessKey("key");
        props.setAwsS3SecretKey("secret");
        props.setAwsS3Region("ap-south-1");
        props.setAwsS3Bucket("bucket");
        props.setBulkIngestTempDir(System.getProperty("java.io.tmpdir"));
        S3FileDownloader downloader = new S3FileDownloader(props);

        AmazonS3 s3 = mock(AmazonS3.class);
        AmazonS3ClientBuilder builder = mock(AmazonS3ClientBuilder.class);
        when(builder.withRegion(anyString())).thenReturn(builder);
        when(builder.withCredentials(any())).thenReturn(builder);
        when(builder.build()).thenReturn(s3);
        doAnswer(inv -> {
            File target = inv.getArgument(1);
            Files.writeString(target.toPath(), "payload");
            return null;
        }).when(s3).getObject(any(GetObjectRequest.class), any(File.class));

        try (var mocked = mockStatic(AmazonS3ClientBuilder.class)) {
            mocked.when(AmazonS3ClientBuilder::standard).thenReturn(builder);
            File file = downloader.downloadFileFromS3("object-key");
            assertTrue(file.exists());
            file.delete();
        }
    }

    @Test
    void bulkIngestListener_parseFailureIsSwallowed() {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        when(failingMapper.convertValue(any(), eq(BulkIngestInitDetail.class))).thenThrow(new IllegalArgumentException("bad"));
        BulkIngestListener listener = new BulkIngestListener(bulkFileProcessorService, failingMapper);
        listener.listen(Map.of("x", "y"), "k", "topic");
        verifyNoInteractions(bulkFileProcessorService);
    }

    @Test
    void emailUtil_withoutMatchingAttachment() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        EmailUtil util = new EmailUtil(producer, props, excelUtil);
        when(excelUtil.generateExcelFiles(any())).thenReturn(List.of());
        Map<String, Map<String, Object>> states = Map.of("XX", Map.of(
                "email", "e@x.com",
                "nodalOfficer", "N",
                "ULBs", List.of()));
        assertEquals(1, util.createEmailRequest(NationalDashboardTestFixtures.requestInfo("u", "t"), states).size());
    }

    @Test
    void nssQueryBuilder_emptyKeyList() {
        NSSQueryBuilder builder = new NSSQueryBuilder();
        String sql = builder.getNSSSearchQuery(List.of(), new ArrayList<>());
        assertTrue(sql.contains("EXISTS"));
    }

    @Test
    void ingestService_nonSuperUserWithValidTenant() {
        IngestService service = new IngestService(decorator, elasticSearchRepository, applicationProperties, ingestValidator, producer);
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        when(applicationProperties.getNationalDashboardUser()).thenReturn(props.getNationalDashboardUser());
        when(applicationProperties.getModuleIndexMapping()).thenReturn(props.getModuleIndexMapping());
        when(applicationProperties.getKeyDataTopic()).thenReturn("key-topic");
        when(ingestValidator.verifyTenant(any(), any())).thenReturn(true);
        when(ingestValidator.verifyPropertyType(any())).thenReturn(Set.of());
        when(ingestValidator.verifyPaymentChannel(any())).thenReturn(Set.of());
        when(ingestValidator.verifyIfDataAlreadyIngested(any())).thenReturn(new IngestAckData());
        when(ingestValidator.verifyUsage(any(), any())).thenReturn(true);
        when(ingestValidator.verifyPayment(any(), any())).thenReturn(true);
        doReturn(List.of(new com.fasterxml.jackson.databind.node.TextNode("{}")))
                .when(decorator).createFlattenedIndexRequest(any());

        IngestRequest request = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("state-uuid", "pb.amritsar"))
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build();
        assertEquals(1, service.ingestData(request).size());
    }

    @Test
    void ingestValidator_remainingBranches() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setNationalDashboardUsageTypePT(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannel(List.of("Digital"));
        ObjectMapper spyMapper = spy(new ObjectMapper());
        IngestValidator validator = new IngestValidator(props, spyMapper, new JsonProcessorUtil(),
                elasticSearchRepository, dataRepository, restTemplate, "http://mdms", "/search");

        MasterDataRequest masterReq = NationalDashboardTestFixtures.masterDataRequest();
        masterReq.getMasterData().setUlb("amritsar");
        masterReq.getRequestInfo().getUserInfo().setTenantId("pb.amritsar");
        assertDoesNotThrow(() -> validator.verifyCrossStateMasterDataRequest(masterReq));

        Data data = NationalDashboardTestFixtures.sampleMetricData();
        data.setDate("32-01-2024");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(data));

        Data badFormat = NationalDashboardTestFixtures.sampleMetricData();
        badFormat.setDate("1-1-2024");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(badFormat));

        Data special = NationalDashboardTestFixtures.sampleMetricData();
        special.setRegion("@bad");
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(special));

        Map<String, String> ptFields = new HashMap<>(props.getModuleFieldsMapping().get("PT"));
        ptFields.put("arr", "array::number");
        props.getModuleFieldsMapping().put("PT", ptFields);
        props.getModuleAllowedGroupByFieldsMapping().put("PT", List.of("paymentChannelType"));
        Data notArray = NationalDashboardTestFixtures.sampleMetricData();
        notArray.getMetrics().put("arr", 5);
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(notArray));

        Data badBucketType = NationalDashboardTestFixtures.sampleMetricData();
        badBucketType.getMetrics().put("arr", List.of(Map.of(
                "groupBy", "paymentChannelType",
                "buckets", List.of(Map.of("name", "A", "value", "text")))));
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(badBucketType));

        MasterData master = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        master.setFinancialYear("abcd-ef");
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(master));

        Map<String, String> masterPt = new HashMap<>(props.getMasterModuleFieldsMapping().get("PT"));
        masterPt.put("bad", "string");
        props.getMasterModuleFieldsMapping().put("PT", masterPt);
        master.setFinancialYear("2023-24");
        master.getMetrics().put("bad", 1);
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(master));

        Map<String, String> masterArr = new HashMap<>(props.getMasterModuleFieldsMapping().get("PT"));
        masterArr.put("arr", "array::number");
        props.getMasterModuleFieldsMapping().put("PT", masterArr);
        master.getMetrics().clear();
        master.getMetrics().put("arr", List.of(Map.of("buckets", List.of(Map.of("name", "A", "value", "x")))));
        assertThrows(CustomException.class, () -> validator.verifyMasterDataStructure(master));

        doThrow(new JsonProcessingException("x") {}).when(spyMapper).writeValueAsString(any(Data.class));
        Data dataJsonFailure = NationalDashboardTestFixtures.sampleMetricData();
        assertThrows(CustomException.class, () -> validator.verifyDataStructure(dataJsonFailure));
    }

    @Test
    void ingestValidator_mdmsPaymentAndDuplicatePaths() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setNationalDashboardUsageTypePT(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannel(List.of("Digital"));
        ObjectMapper spyMapper = spy(new ObjectMapper());
        IngestValidator validator = new IngestValidator(props, spyMapper, new JsonProcessorUtil(),
                elasticSearchRepository, dataRepository, restTemplate, "http://mdms", "/search");

        when(restTemplate.postForObject(anyString(), any(MdmsCriteriaReq.class), eq(Map.class)))
                .thenThrow(new RuntimeException("parse"));
        @SuppressWarnings("unchecked")
        List<Map<String, String>> mdmsFailure = (List<Map<String, String>>) ReflectionTestUtils.invokeMethod(
                validator, "postMdmsAndExtractList", "http://mdms", MdmsCriteriaReq.builder().build(), "$.x");
        assertTrue(mdmsFailure.isEmpty());

        Data usageSkip = NationalDashboardTestFixtures.sampleMetricData();
        usageSkip.getMetrics().put("todaysCollection", null);
        assertFalse(validator.verifyUsage(usageSkip, Set.of("Digital")));

        Data badUsage = usageMetricData();
        assertFalse(validator.verifyUsage(badUsage, Set.of("Other")));

        Data paymentSkip = NationalDashboardTestFixtures.sampleMetricData();
        HashMap<String, Object> skippedEntry = new HashMap<>();
        skippedEntry.put("groupBy", "other");
        skippedEntry.put("buckets", List.of());
        paymentSkip.getMetrics().put("todaysCollection", List.of(skippedEntry));
        assertFalse(validator.verifyPayment(paymentSkip, Set.of("Digital")));

        assertTrue(validator.verifyPayment(Data.builder().module(null).metrics(new HashMap<>()).build(), Set.of()));

        when(dataRepository.findIfRecordExists(anyList())).thenReturn(false);
        Data withColon = NationalDashboardTestFixtures.sampleMetricData();
        withColon.setWard("W:A");
        validator.verifyIfDataAlreadyIngested(List.of(withColon));

        assertEquals("Hello World", IngestValidator.toCamelCase("hello world"));

        when(restTemplate.postForObject(anyString(), any(MdmsCriteriaReq.class), eq(Map.class)))
                .thenReturn(mdmsResponseWithNullEmail());
        Map<String, Map<String, Object>> emailMap = validator.stateListMDMS(NationalDashboardTestFixtures.requestInfo("u", "t"));
        assertFalse(emailMap.containsKey("NA"));
    }

    private static Data usageMetricData() {
        HashMap<String, Object> entry = new HashMap<>();
        entry.put("groupBy", "usageCategory");
        HashMap<String, Object> bucket = new HashMap<>();
        bucket.put("name", "Residential");
        bucket.put("value", 1);
        entry.put("buckets", List.of(bucket));
        HashMap<String, Object> metrics = new HashMap<>();
        metrics.put("todaysCollection", List.of(entry));
        return Data.builder()
                .date("01-01-2024").module("PT").ward("W").ulb("pb.amritsar").region("R").state("Punjab")
                .metrics(metrics)
                .build();
    }

    private static Map<String, Object> mdmsResponseWithNullEmail() {
        Map<String, Object> tenant = new HashMap<>();
        tenant.put("nationalInfoUser", List.of(Map.of("stateCode", "NA")));
        tenant.put("nationalInfo", List.of(Map.of("stateCode", "NA", "code", "ulb1")));
        return Map.of("MdmsRes", Map.of("tenant", tenant));
    }
}