package org.egov.nationaldashboardingest.jacoco;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.egov.common.contract.request.RequestInfo;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.repository.IngestDataRepository;
import org.egov.nationaldashboardingest.repository.BulkIngestJobRepository;
import org.egov.nationaldashboardingest.service.CustomIndexRequestDecoratorImpl;
import org.egov.nationaldashboardingest.service.BatchIngestionProcessor;
import org.egov.nationaldashboardingest.service.impl.BatchIngestionProcessorImpl;
import org.egov.nationaldashboardingest.service.impl.BulkFileProcessorServiceImpl;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.BulkIngestConstants;
import org.egov.nationaldashboardingest.utils.DelimitedStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.ExcelStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.ExcelUtil;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.utils.S3FileDownloader;
import org.egov.nationaldashboardingest.validators.IngestValidator;
import org.egov.nationaldashboardingest.web.models.BulkIngestInitDetail;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.apache.poi.ss.usermodel.Cell;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JacocoHundredPercentTest {

    @Mock
    private S3FileDownloader s3FileDownloader;
    @Mock
    private ExcelStreamingBatchReader excelStreamingBatchReader;
    @Mock
    private DelimitedStreamingBatchReader delimitedStreamingBatchReader;
    @Mock
    private BatchIngestionProcessor batchIngestionProcessor;
    @Mock
    private BulkIngestJobRepository bulkIngestJobRepository;
    @InjectMocks
    private BulkFileProcessorServiceImpl bulkFileProcessorService;

    @Test
    void excelFinalBatchBackfillsRequestInfoOnEarlierRows() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        ObjectMapper mapper = new ObjectMapper();
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(mapper, props);

        String dataOnly = "{\"date\":\"01-01-2024\",\"module\":\"PT\",\"state\":\"S\",\"ulb\":\"u\",\"ward\":\"w\",\"region\":\"r\",\"metrics\":{\"transactions\":1}}";
        String withReq = mapper.writeValueAsString(IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "pb"))
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build());

        File temp = File.createTempFile("excel-final-batch", ".xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            var sheet = wb.createSheet();
            sheet.createRow(0).createCell(0).setCellValue(dataOnly);
            sheet.createRow(1).createCell(0).setCellValue(withReq);
            wb.write(out);
        }

        List<IngestRowData> lastBatch = new ArrayList<>();
        reader.processExcelFileInBatches(temp, batch -> {
            lastBatch.clear();
            lastBatch.addAll(batch);
        });
        assertEquals(2, lastBatch.size());
        assertNotNull(lastBatch.get(0).getRequestInfo());
        assertNotNull(lastBatch.get(1).getRequestInfo());
        temp.delete();

        List<IngestRowData> batch = new ArrayList<>();
        batch.add(IngestRowData.builder().data(NationalDashboardTestFixtures.sampleMetricData()).build());
        AtomicReference<RequestInfo> holderRef = new AtomicReference<>(NationalDashboardTestFixtures.requestInfo("u", "t"));
        ReflectionTestUtils.invokeMethod(reader, "applyRequestInfoBackfill", batch, holderRef);
        assertNotNull(batch.get(0).getRequestInfo());
        ReflectionTestUtils.invokeMethod(reader, "applyRequestInfoBackfill", batch, new AtomicReference<>());
    }

    @Test
    void excelPrivateParsingCellTypesAndJsonBranches() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(new ObjectMapper(), props);
        AtomicReference<RequestInfo> holder = new AtomicReference<>();

        Method parse = ExcelStreamingBatchReader.class.getDeclaredMethod(
                "parseDataRowsFromRow", Row.class, AtomicReference.class);
        parse.setAccessible(true);
        Method isRowEmpty = ExcelStreamingBatchReader.class.getDeclaredMethod("isRowEmpty", Row.class);
        isRowEmpty.setAccessible(true);
        Method cellStr = ExcelStreamingBatchReader.class.getDeclaredMethod("getCellValueAsString", Cell.class);
        cellStr.setAccessible(true);

        Cell headerCell = stringCell("date");
        Row headerRow = mock(Row.class);
        when(headerRow.getLastCellNum()).thenReturn((short) 1);
        when(headerRow.getCell(anyInt())).thenReturn(headerCell);
        assertTrue(((List<?>) parse.invoke(reader, headerRow, holder)).isEmpty());

        Cell c0 = stringCell("01-01-2024");
        Cell c1 = stringCell("PT");
        Cell c2 = stringCell("S");
        Cell c3 = stringCell("u");
        Cell c4 = stringCell("w");
        Cell c5 = stringCell("r");
        Cell c6 = stringCell("plain-metrics");
        Row tabular = mock(Row.class);
        when(tabular.getLastCellNum()).thenReturn((short) 7);
        when(tabular.getCell(0)).thenReturn(c0);
        when(tabular.getCell(1)).thenReturn(c1);
        when(tabular.getCell(2)).thenReturn(c2);
        when(tabular.getCell(3)).thenReturn(c3);
        when(tabular.getCell(4)).thenReturn(c4);
        when(tabular.getCell(5)).thenReturn(c5);
        when(tabular.getCell(6)).thenReturn(c6);
        assertFalse(((List<?>) parse.invoke(reader, tabular, holder)).isEmpty());

        assertTrue(((List<?>) parse.invoke(reader, jsonRow("{\"RequestInfo\":{},\"ingestData\":[}"), holder)).isEmpty());
        assertFalse(((List<?>) parse.invoke(reader, jsonRow("{\"ulb\":\"only-tenant\"}"), holder)).isEmpty());

        Cell payloadHeader = stringCell("payload_json");
        Row payloadRow = mock(Row.class);
        when(payloadRow.getLastCellNum()).thenReturn((short) 1);
        when(payloadRow.getCell(anyInt())).thenReturn(payloadHeader);
        assertTrue(((List<?>) parse.invoke(reader, payloadRow, holder)).isEmpty());

        Cell numeric = mock(Cell.class);
        when(numeric.getCellType()).thenReturn(CellType.NUMERIC);
        when(numeric.getNumericCellValue()).thenReturn(42.0);
        assertEquals("42.0", cellStr.invoke(reader, numeric));

        Cell bool = mock(Cell.class);
        when(bool.getCellType()).thenReturn(CellType.BOOLEAN);
        when(bool.getBooleanCellValue()).thenReturn(true);
        assertEquals("true", cellStr.invoke(reader, bool));

        Cell formula = mock(Cell.class);
        when(formula.getCellType()).thenReturn(CellType.FORMULA);
        when(formula.getCellFormula()).thenReturn("A1+B1");
        assertEquals("A1+B1", cellStr.invoke(reader, formula));

        Row blankTypeRow = mock(Row.class);
        when(blankTypeRow.getFirstCellNum()).thenReturn((short) 0);
        when(blankTypeRow.getLastCellNum()).thenReturn((short) 1);
        Cell blankCell = mock(Cell.class);
        when(blankTypeRow.getCell(0)).thenReturn(blankCell);
        when(blankCell.getCellType()).thenReturn(CellType.BLANK);
        assertTrue((boolean) isRowEmpty.invoke(reader, blankTypeRow));
    }

    @Test
    void delimitedRemainingHeaderAndParseBranches() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(1);
        DelimitedStreamingBatchReader reader = new DelimitedStreamingBatchReader(new ObjectMapper(), props);

        File rich = File.createTempFile("delim-rich", ".csv");
        try (FileWriter w = new FileWriter(rich)) {
            w.write("date,module,state,tenantid,ward,region,user_uuid,user.uuid,payload_json,cess.usageCategory.RESIDENTIAL,m.rate,flag\n");
            w.write("01-01-2024,PT,S,U,W,R,uid-1,uid-2,\"{\\\"transactions\\\":3}\",10,5,true\n");
            w.write("02-01-2024,PT,S,U,W,R,uid-1,uid-2,notjson,11,,false\n");
        }
        AtomicInteger rows = new AtomicInteger();
        assertEquals(2, reader.processDelimitedFileInBatches(rich, ",", batch -> rows.addAndGet(batch.size())));
        rich.delete();

        File shortLine = File.createTempFile("delim-null-row", ".csv");
        try (FileWriter w = new FileWriter(shortLine)) {
            w.write("date,module\n");
            w.write(",\n");
        }
        assertEquals(0, reader.processDelimitedFileInBatches(shortLine, ",", list -> {}));
        shortLine.delete();

        assertEquals(Integer.valueOf(42), ReflectionTestUtils.invokeMethod(reader, "parseValue", "42"));
        assertEquals(3.5, ReflectionTestUtils.invokeMethod(reader, "parseValue", "3.5"));

        DelimitedStreamingBatchReader nullPropsReader =
                new DelimitedStreamingBatchReader(new ObjectMapper(), null);
        File one = File.createTempFile("delim-null-props", ".csv");
        try (FileWriter w = new FileWriter(one)) {
            w.write("date,module\n");
            w.write("01-01-2024,PT\n");
        }
        assertEquals(1, nullPropsReader.processDelimitedFileInBatches(one, ",", list -> {}));
        one.delete();

        File tsv = File.createTempFile("auto-tsv", ".csv");
        try (FileWriter w = new FileWriter(tsv)) {
            w.write("date\tmodule\n");
            w.write("01-01-2024\tPT\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(tsv, null, list -> {}));
        tsv.delete();
    }

    @Test
    void bulkProcessorDelimitedVariantsAndDeleteWarning() throws Exception {
        BulkIngestInitDetail tsv = BulkIngestInitDetail.builder().fileName("a.tsv").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("a.tsv")).thenReturn(Optional.empty());
        File tempTsv = File.createTempFile("bulk-tsv", ".tsv");
        when(s3FileDownloader.downloadFileFromS3("a.tsv")).thenReturn(tempTsv);
        when(delimitedStreamingBatchReader.processDelimitedFileInBatches(eq(tempTsv), isNull(), any())).thenReturn(1);
        bulkFileProcessorService.processBulkFile(tsv);

        BulkIngestInitDetail csvType = BulkIngestInitDetail.builder().fileName("plain.dat").fileType("CSV").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("plain.dat")).thenReturn(Optional.empty());
        File tempDat = File.createTempFile("bulk-dat", ".dat");
        when(s3FileDownloader.downloadFileFromS3("plain.dat")).thenReturn(tempDat);
        when(delimitedStreamingBatchReader.processDelimitedFileInBatches(eq(tempDat), isNull(), any())).thenReturn(1);
        bulkFileProcessorService.processBulkFile(csvType);

        BulkIngestInitDetail psvType = BulkIngestInitDetail.builder().fileName("x.dat").fileType("PSV").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("x.dat")).thenReturn(Optional.empty());
        File roDir = Files.createTempDirectory("bulk-ro").toFile();
        File locked = new File(roDir, "locked.psv");
        assertTrue(locked.createNewFile());
        roDir.setWritable(false);
        when(s3FileDownloader.downloadFileFromS3("x.dat")).thenReturn(locked);
        when(delimitedStreamingBatchReader.processDelimitedFileInBatches(eq(locked), isNull(), any())).thenReturn(1);
        bulkFileProcessorService.processBulkFile(psvType);
        roDir.setWritable(true);
        locked.delete();
        roDir.delete();

        verify(bulkIngestJobRepository, atLeastOnce()).updateJobStatus(anyString(),
                eq(BulkIngestConstants.JOB_STATUS_COMPLETED), eq(1), eq(0), anyLong());
    }

    @Test
    void ingestValidatorPrivateBranches() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setNationalDashboardUsageTypePT(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannel(List.of("todaysCollection"));
        RestTemplate restTemplate = mock(RestTemplate.class);
        IngestValidator validator = new IngestValidator(props, new ObjectMapper(), new JsonProcessorUtil(),
                mock(ElasticSearchRepository.class), mock(IngestDataRepository.class),
                restTemplate, "http://mdms", "/search");

        assertThrows(org.egov.tracer.model.CustomException.class,
                () -> ReflectionTestUtils.invokeMethod(validator, "validateStringNotNumeric", "-"));
        assertThrows(org.egov.tracer.model.CustomException.class,
                () -> ReflectionTestUtils.invokeMethod(validator, "validateStringNotNumeric", "."));
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(validator, "validateStringNotNumeric", "a"));

        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(validator, "isValidSystemDefinedDateFormat", "2024-01-01"));
        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(validator, "isValidSystemDefinedDateFormat", "01-01-24"));
        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(validator, "isValidSystemDefinedDateFormat", "01-1-2024"));
        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(validator, "isValidSystemDefinedDateFormat", "1-01-2024"));
        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(validator, "isValidSystemDefinedDateFormat", "01-02"));

        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(validator, "validateStringNotNumeric", "PlainText"));

        assertTrue((Boolean) ReflectionTestUtils.invokeMethod(validator, "isValidSystemDefinedDateFormat", "01-01-2024"));

        assertTrue((Boolean) ReflectionTestUtils.invokeMethod(validator, "isTenantMatchingMigratedList",
                "pb.amritsar", "Punjab",
                List.of(Map.of("code", "pb.amritsar", "stateName", "Punjab"))));
        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(validator, "isTenantMatchingMigratedList",
                "pb.amritsar", "Punjab",
                List.of(Map.of("code", "other", "stateName", "Punjab"))));
        assertFalse((Boolean) ReflectionTestUtils.invokeMethod(validator, "isTenantMatchingMigratedList",
                "pb.amritsar", "Punjab",
                List.of(Map.of("code", "pb.amritsar", "stateName", "Karnataka"))));

        Set<String> usage = new HashSet<>(Set.of("Residential"));
        assertTrue((Boolean) ReflectionTestUtils.invokeMethod(validator, "allUsagesValid", usage, usage));
        Set<String> payments = new HashSet<>(Set.of("Digital"));
        assertTrue((Boolean) ReflectionTestUtils.invokeMethod(validator, "allPaymentChannelsValid", payments, payments));

        when(restTemplate.postForObject(anyString(), any(MdmsCriteriaReq.class), eq(Map.class))).thenReturn(stateMdmsPayload());
        Map<String, Map<String, Object>> stateMap = validator.stateListMDMS(NationalDashboardTestFixtures.requestInfo("u", "t"));
        assertTrue(stateMap.containsKey("PB"));
        @SuppressWarnings("unchecked")
        List<String> ulbs = (List<String>) stateMap.get("PB").get("ULBs");
        assertEquals(List.of("pb.ulb1"), ulbs);
    }

    @Test
    void smallUtilityBranches() throws Exception {
        assertNull(CustomIndexRequestDecoratorImpl.toCamelCase(null));

        JsonProcessorUtil json = new JsonProcessorUtil();
        assertEquals(9223372036854775806L,
                json.convertJsonNodeToNativeType(new ObjectMapper().readTree("9223372036854775806")));
        assertEquals(3.14d, json.convertJsonNodeToNativeType(new ObjectMapper().readTree("3.14")));

        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ExcelUtil excelUtil = new ExcelUtil(mock(org.egov.nationaldashboardingest.service.StateListDB.class), props);
        Method createCell = ExcelUtil.class.getDeclaredMethod("createCell", Row.class, int.class, Object.class,
                org.apache.poi.ss.usermodel.CellStyle.class);
        createCell.setAccessible(true);
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            var row = wb.createSheet().createRow(0);
            var style = wb.createCellStyle();
            createCell.invoke(excelUtil, row, 0, Boolean.TRUE, style);
            assertEquals(true, row.getCell(0).getBooleanCellValue());
        }

        ApplicationProperties propsSpy = spy(NationalDashboardTestFixtures.minimalApplicationProperties());
        when(propsSpy.getNationalDashboardUser()).thenReturn(Map.of("OTHER", "no-super"));
        var batchProcessor = new BatchIngestionProcessorImpl(
                mock(org.egov.nationaldashboardingest.service.IngestService.class),
                mock(org.upyog.externalaudit.service.ExternalApiAuditLogger.class),
                propsSpy);
        RequestInfo fallback = (RequestInfo) ReflectionTestUtils.invokeMethod(
                batchProcessor, "createFallbackSystemRequestInfo", "tenant-1");
        assertNotNull(fallback.getUserInfo());
    }

    private static Map<String, Object> stateMdmsPayload() {
        Map<String, Object> tenant = new HashMap<>();
        tenant.put("nationalInfoUser", List.of(
                Map.of("stateCode", "SKIP"),
                Map.of("emailId", "orphan@example.com"),
                Map.of(
                        "stateCode", "PB",
                        "emailId", "pb@example.com",
                        "NodalOfficerName", "Officer")));
        tenant.put("nationalInfo", List.of(
                Map.of("stateCode", "PB", "code", "pb.ulb1"),
                Map.of("stateCode", "PB"),
                Map.of("stateCode", "XX", "code", "skip")));
        return Map.of("MdmsRes", Map.of("tenant", tenant));
    }

    private static Row jsonRow(String payload) {
        Cell cell = stringCell(payload);
        Row row = mock(Row.class);
        when(row.getLastCellNum()).thenReturn((short) 1);
        when(row.getCell(0)).thenReturn(cell);
        when(row.getCell(anyInt())).thenReturn(cell);
        return row;
    }

    private static Cell stringCell(String value) {
        Cell cell = mock(Cell.class);
        when(cell.getCellType()).thenReturn(CellType.STRING);
        when(cell.getStringCellValue()).thenReturn(value);
        return cell;
    }
}