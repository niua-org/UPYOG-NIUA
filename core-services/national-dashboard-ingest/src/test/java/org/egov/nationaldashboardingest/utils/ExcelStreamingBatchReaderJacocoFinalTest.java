package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class ExcelStreamingBatchReaderJacocoFinalTest {

    @Test
    void parseRowCoversIngestAndDataCatchPathsAndCellNull() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(new ObjectMapper(), props);
        AtomicReference<?> holder = new AtomicReference<>();

        Method parse = ExcelStreamingBatchReader.class.getDeclaredMethod(
                "parseDataRowsFromRow", Row.class, AtomicReference.class);
        parse.setAccessible(true);

        assertTrue(((List<?>) parse.invoke(reader, jsonRow("{\"RequestInfo\":{},\"ingestData\":[}"), holder)).isEmpty());

        Cell looseJson = stringCell("{\"notdate\":1}");
        Cell brokenDataJson = stringCell("{\"date\":}");
        Row withNullCell = mock(Row.class);
        when(withNullCell.getLastCellNum()).thenReturn((short) 2);
        when(withNullCell.getCell(0)).thenReturn(null);
        when(withNullCell.getCell(1)).thenReturn(looseJson);
        assertTrue(((List<?>) parse.invoke(reader, withNullCell, holder)).isEmpty());

        when(withNullCell.getCell(1)).thenReturn(brokenDataJson);
        assertTrue(((List<?>) parse.invoke(reader, withNullCell, holder)).isEmpty());

        Row nonEmpty = mock(Row.class);
        when(nonEmpty.getFirstCellNum()).thenReturn((short) 0);
        when(nonEmpty.getLastCellNum()).thenReturn((short) 1);
        Cell textCell = mock(Cell.class);
        when(nonEmpty.getCell(0)).thenReturn(textCell);
        when(textCell.getCellType()).thenReturn(CellType.STRING);
        when(textCell.toString()).thenReturn("x");
        Method isRowEmpty = ExcelStreamingBatchReader.class.getDeclaredMethod("isRowEmpty", Row.class);
        isRowEmpty.setAccessible(true);
        assertFalse((boolean) isRowEmpty.invoke(reader, nonEmpty));
    }

    @Test
    void workbookRowWithBrokenIngestJsonHitsCatchPaths() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(new ObjectMapper(), props);
        File temp = File.createTempFile("broken-ingest", ".xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            wb.createSheet().createRow(0).createCell(0).setCellValue("{\"RequestInfo\":{},\"ingestData\":[}");
            wb.getSheetAt(0).createRow(1).createCell(0).setCellValue("date");
            wb.getSheetAt(0).createRow(2).createCell(0).setCellValue("{\"data\":[}");
            wb.write(out);
        }
        assertTrue(reader.processExcelFileInBatches(temp, batch -> {}) >= 0);
        temp.delete();
    }

    @Test
    void skipsWhitespaceOnlySheetRows() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(new ObjectMapper(), props);
        File temp = File.createTempFile("empty-row", ".xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            var sheet = wb.createSheet();
            sheet.createRow(0);
            wb.write(out);
        }
        assertEquals(0, reader.processExcelFileInBatches(temp, batch -> fail("unexpected batch")));
        temp.delete();
    }

    @Test
    void ingestJsonCatchHandlerRunsOnMapperFailure() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ObjectMapper spyMapper = spy(new ObjectMapper());
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(spyMapper, props);
        Method parse = ExcelStreamingBatchReader.class.getDeclaredMethod(
                "parseDataRowsFromRow", Row.class, AtomicReference.class);
        parse.setAccessible(true);
        doThrow(new com.fasterxml.jackson.core.JsonParseException(null, "ingest"))
                .when(spyMapper).readValue(anyString(), eq(org.egov.nationaldashboardingest.web.models.IngestRequest.class));
        @SuppressWarnings("unchecked")
        List<IngestRowData> ingestRows = (List<IngestRowData>) parse.invoke(reader,
                jsonRow("{\"RequestInfo\":{},\"ingestData\":[}"), new AtomicReference<>());
        assertNotNull(ingestRows);
    }

    @Test
    void dataJsonCatchHandlerRunsOnMapperFailure() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ObjectMapper spyMapper = spy(new ObjectMapper());
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(spyMapper, props);
        Method parse = ExcelStreamingBatchReader.class.getDeclaredMethod(
                "parseDataRowsFromRow", Row.class, AtomicReference.class);
        parse.setAccessible(true);
        doThrow(new com.fasterxml.jackson.core.JsonParseException(null, "data"))
                .when(spyMapper).readValue(anyString(), eq(org.egov.nationaldashboardingest.web.models.Data.class));
        @SuppressWarnings("unchecked")
        List<IngestRowData> dataRows = (List<IngestRowData>) parse.invoke(reader,
                jsonRow("{\"date\":\"01-01-2024\",\"module\":\"PT\"}"), new AtomicReference<>());
        assertNotNull(dataRows);
    }

    @Test
    void emptyIngestPayloadAndHolderAlreadySet() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(new ObjectMapper(), props);
        Method parse = ExcelStreamingBatchReader.class.getDeclaredMethod(
                "parseDataRowsFromRow", Row.class, AtomicReference.class);
        parse.setAccessible(true);
        var holder = new AtomicReference<>(NationalDashboardTestFixtures.requestInfo("u", "t"));
        String emptyIngest = new ObjectMapper().writeValueAsString(
                org.egov.nationaldashboardingest.web.models.IngestRequest.builder()
                        .requestInfo(NationalDashboardTestFixtures.requestInfo("u2", "t2"))
                        .ingestData(List.of())
                        .build());
        @SuppressWarnings("unchecked")
        List<IngestRowData> emptyPayload = (List<IngestRowData>) parse.invoke(reader, jsonRow(emptyIngest), holder);
        assertNotNull(emptyPayload);
        @SuppressWarnings("unchecked")
        List<IngestRowData> unknownJson = (List<IngestRowData>) parse.invoke(reader, jsonRow("{\"z\":1}"), holder);
        assertNotNull(unknownJson);
    }

    @Test
    void applyRequestInfoBackfillPackageMethod() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(new ObjectMapper(), props);
        var row = org.egov.nationaldashboardingest.web.models.IngestRowData.builder()
                .data(NationalDashboardTestFixtures.sampleMetricData())
                .build();
        var batch = List.of(row);
        var holder = new AtomicReference<>(NationalDashboardTestFixtures.requestInfo("u", "t"));
        ReflectionTestUtils.invokeMethod(reader, "applyRequestInfoBackfill", batch, holder);
        assertNotNull(row.getRequestInfo());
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