package org.egov.nationaldashboardingest.jacoco;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.DelimitedStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.ExcelStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.ExcelUtil;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.Data;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileWriter;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class JacocoBundleCompleteTest {

    @Test
    void delimitedReaderCoversRegionUuidAndWideIntegerScalar() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(10);
        DelimitedStreamingBatchReader reader = new DelimitedStreamingBatchReader(new ObjectMapper(), props);
        File temp = File.createTempFile("jacoco-delimited", ".psv");
        try (FileWriter writer = new FileWriter(temp)) {
            writer.write("date|module|state|ulb|ward|region|uuid|metrics_json|transactions.usageCategory.Residential|cess.Residential|wideMetric\n");
            writer.write("01-01-2024|PT|Punjab|pb.amritsar|W1|North|user-uuid-1|{\"transactions\":1}|100|50|42\n");
            writer.write("|PT|Punjab|pb.amritsar|W1|North|user-uuid-2|1\n");
        }
        AtomicInteger rows = new AtomicInteger();
        int processed = reader.processDelimitedFileInBatches(temp, "|", batch -> rows.addAndGet(batch.size()));
        assertEquals(1, processed);
        assertEquals(1, rows.get());
        temp.delete();
    }

    @Test
    void delimitedParseValueReturnsLongOutsideIntRange() throws Exception {
        DelimitedStreamingBatchReader reader = new DelimitedStreamingBatchReader(new ObjectMapper(),
                NationalDashboardTestFixtures.minimalApplicationProperties());
        Method parseValue = DelimitedStreamingBatchReader.class.getDeclaredMethod("parseValue", String.class);
        parseValue.setAccessible(true);
        assertEquals(42, parseValue.invoke(reader, "42"));
        assertEquals(-3000000000L, parseValue.invoke(reader, "-3000000000"));
        assertEquals(3000000000L, parseValue.invoke(reader, "3000000000"));
    }

    @Test
    void jsonAndExcelUtilRemainingBranches() throws Exception {
        JsonProcessorUtil json = new JsonProcessorUtil();
        assertEquals(1.25d, json.convertJsonNodeToNativeType(JsonNodeFactory.instance.numberNode(1.25d)));
        assertEquals(1.25d, json.convertJsonNodeToNativeType(new ObjectMapper().readTree("1.25")));

        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ExcelUtil excelUtil = new ExcelUtil(mock(org.egov.nationaldashboardingest.service.StateListDB.class), props);
        Method createCell = ExcelUtil.class.getDeclaredMethod(
                "createCell", Row.class, int.class, Object.class, org.apache.poi.ss.usermodel.CellStyle.class);
        createCell.setAccessible(true);
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            var row = wb.createSheet().createRow(0);
            var style = wb.createCellStyle();
            createCell.invoke(excelUtil, row, 0, new Object(), style);
            createCell.invoke(excelUtil, row, 1, Boolean.FALSE, style);
        }
    }

    @Test
    void excelReaderCoversRemainingJsonAndCellBranches() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(new ObjectMapper(), props);
        Method parse = ExcelStreamingBatchReader.class.getDeclaredMethod(
                "parseDataRowsFromRow", Row.class, AtomicReference.class);
        parse.setAccessible(true);
        Method isRowEmpty = ExcelStreamingBatchReader.class.getDeclaredMethod("isRowEmpty", Row.class);
        isRowEmpty.setAccessible(true);
        AtomicReference<Object> holder = new AtomicReference<>();

        String ingestPayload = new ObjectMapper().writeValueAsString(IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "t"))
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build());
        parse.invoke(reader, jsonRow(ingestPayload), new AtomicReference<>());
        parse.invoke(reader, jsonRow("{\"RequestInfo\":{},\"date\":}"), new AtomicReference<>());
        parse.invoke(reader, jsonRow("{\"module\":\"PT\",\"ulb\":\"pb\"}"), new AtomicReference<>());

        Row rowWithBoolean = mock(Row.class);
        when(rowWithBoolean.getFirstCellNum()).thenReturn((short) 0);
        when(rowWithBoolean.getLastCellNum()).thenReturn((short) 1);
        var boolCell = mock(org.apache.poi.ss.usermodel.Cell.class);
        when(rowWithBoolean.getCell(0)).thenReturn(boolCell);
        when(boolCell.getCellType()).thenReturn(CellType.BOOLEAN);
        when(boolCell.getBooleanCellValue()).thenReturn(true);
        when(boolCell.toString()).thenReturn("TRUE");
        assertFalse((boolean) isRowEmpty.invoke(reader, rowWithBoolean));

        File temp = File.createTempFile("excel-json-rows", ".xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); var out = new java.io.FileOutputStream(temp)) {
            var sheet = wb.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("payload_json");
            sheet.createRow(1).createCell(0).setCellValue(ingestPayload);
            sheet.createRow(2).createCell(0).setCellValue("{\"RequestInfo\":{},\"date\":}");
            wb.write(out);
        }
        reader.processExcelFileInBatches(temp, batch -> assertFalse(batch.isEmpty()));
        temp.delete();

        ObjectMapper spyMapper = spy(new ObjectMapper());
        ExcelStreamingBatchReader spyReader = new ExcelStreamingBatchReader(spyMapper, props);
        Row sparseRow = mock(Row.class);
        var blankCell = mock(org.apache.poi.ss.usermodel.Cell.class);
        when(blankCell.getCellType()).thenReturn(CellType.BLANK);
        when(blankCell.toString()).thenReturn("");
        var jsonCell = mock(org.apache.poi.ss.usermodel.Cell.class);
        when(jsonCell.getCellType()).thenReturn(CellType.STRING);
        when(jsonCell.getStringCellValue()).thenReturn("{\"RequestInfo\":{},\"ingestData\":null}");
        when(sparseRow.getLastCellNum()).thenReturn((short) 2);
        when(sparseRow.getCell(0)).thenReturn(blankCell);
        when(sparseRow.getCell(1)).thenReturn(jsonCell);
        doReturn(IngestRequest.builder().ingestData(null).build()).when(spyMapper)
                .readValue(anyString(), eq(IngestRequest.class));
        assertTrue(((List<?>) parse.invoke(spyReader, sparseRow, new AtomicReference<>())).isEmpty());

        holder.set(NationalDashboardTestFixtures.requestInfo("held", "t"));
        doReturn(IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "t"))
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build()).when(spyMapper).readValue(anyString(), eq(IngestRequest.class));
        var jsonCell2 = mock(org.apache.poi.ss.usermodel.Cell.class);
        when(jsonCell2.getCellType()).thenReturn(CellType.STRING);
        when(jsonCell2.getStringCellValue()).thenReturn("{\"RequestInfo\":{},\"ingestData\":[{}]}");
        when(sparseRow.getCell(1)).thenReturn(jsonCell2);
        assertEquals(1, ((List<?>) parse.invoke(spyReader, sparseRow, holder)).size());

        doThrow(new IllegalArgumentException("x")).when(spyMapper).readValue(anyString(), eq(IngestRequest.class));
        doReturn(Data.builder().date("01-01-2024").build()).when(spyMapper).readValue(anyString(), eq(Data.class));
        when(jsonCell.getStringCellValue()).thenReturn("{\"RequestInfo\":{},\"x\":1}");
        assertFalse(((List<?>) parse.invoke(spyReader, sparseRow, new AtomicReference<>())).isEmpty());
        doReturn(Data.builder().ulb("pb").build()).when(spyMapper).readValue(anyString(), eq(Data.class));
        when(jsonCell.getStringCellValue()).thenReturn("{\"RequestInfo\":{},\"y\":1}");
        assertFalse(((List<?>) parse.invoke(spyReader, sparseRow, new AtomicReference<>())).isEmpty());

        doReturn(Data.builder().build()).when(spyMapper).readValue(anyString(), eq(Data.class));
        when(jsonCell.getStringCellValue()).thenReturn("{\"RequestInfo\":{},\"z\":1}");
        assertTrue(((List<?>) parse.invoke(spyReader, sparseRow, new AtomicReference<>())).isEmpty());

        doThrow(new IllegalArgumentException("bad-data")).when(spyMapper).readValue(anyString(), eq(Data.class));
        when(jsonCell.getStringCellValue()).thenReturn("{\"RequestInfo\":{},\"bad\":1}");
        assertTrue(((List<?>) parse.invoke(spyReader, sparseRow, new AtomicReference<>())).isEmpty());

        Row nullCellRow = mock(Row.class);
        when(nullCellRow.getFirstCellNum()).thenReturn((short) 0);
        when(nullCellRow.getLastCellNum()).thenReturn((short) 2);
        when(nullCellRow.getCell(0)).thenReturn(null);
        var valuedCell = mock(org.apache.poi.ss.usermodel.Cell.class);
        when(nullCellRow.getCell(1)).thenReturn(valuedCell);
        when(valuedCell.getCellType()).thenReturn(CellType.STRING);
        when(valuedCell.toString()).thenReturn("value");
        assertFalse((boolean) isRowEmpty.invoke(reader, nullCellRow));
    }

    private static Row jsonRow(String payload) {
        var cell = mock(org.apache.poi.ss.usermodel.Cell.class);
        when(cell.getCellType()).thenReturn(CellType.STRING);
        when(cell.getStringCellValue()).thenReturn(payload);
        Row row = mock(Row.class);
        when(row.getLastCellNum()).thenReturn((short) 1);
        when(row.getCell(0)).thenReturn(cell);
        when(row.getCell(anyInt())).thenReturn(cell);
        return row;
    }
}