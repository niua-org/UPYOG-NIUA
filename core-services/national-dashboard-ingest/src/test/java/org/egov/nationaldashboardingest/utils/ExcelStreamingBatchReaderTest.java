package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExcelStreamingBatchReaderTest {

    @Mock
    private ApplicationProperties applicationProperties;

    private ExcelStreamingBatchReader reader;

    @BeforeEach
    void setUp() {
        reader = new ExcelStreamingBatchReader(new ObjectMapper(), applicationProperties);
        lenient().when(applicationProperties.getBatchSize()).thenReturn(100);
    }

    @Test
    void parsesJsonPayloadRowsAndBatchFlush() throws Exception {
        when(applicationProperties.getBatchSize()).thenReturn(1);
        File temp = File.createTempFile("excel-json", ".xlsx");
        String json = "{\"RequestInfo\":{\"apiId\":\"a\"},\"ingestData\":[{\"date\":\"01-01-2024\",\"module\":\"PT\",\"state\":\"S\",\"ulb\":\"u\",\"ward\":\"w\",\"region\":\"r\",\"metrics\":{\"transactions\":2}}]}";
        try (XSSFWorkbook workbook = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            XSSFSheet sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue(json);
            sheet.createRow(1).createCell(0).setCellValue(json);
            workbook.write(out);
        }
        java.util.concurrent.atomic.AtomicInteger batches = new java.util.concurrent.atomic.AtomicInteger();
        int count = reader.processExcelFileInBatches(temp, batch -> batches.incrementAndGet());
        assertTrue(count >= 2);
        assertTrue(batches.get() >= 2);
        temp.delete();
    }

    @Test
    void parsesTabularExcelRows() throws Exception {
        File temp = File.createTempFile("excel-ingest", ".xlsx");
        try (XSSFWorkbook workbook = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            XSSFSheet sheet = workbook.createSheet();
            var header = sheet.createRow(0);
            String[] cols = {"date", "module", "state", "ulb", "ward", "region", "transactions"};
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i]);
            }
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue("01-01-2024");
            row.createCell(1).setCellValue("PT");
            row.createCell(2).setCellValue("Punjab");
            row.createCell(3).setCellValue("pb.amritsar");
            row.createCell(4).setCellValue("W1");
            row.createCell(5).setCellValue("North");
            row.createCell(6).setCellValue(5);
            workbook.write(out);
        }

        List<IngestRowData> rows = new ArrayList<>();
        int count = reader.processExcelFileInBatches(temp, rows::addAll);
        assertEquals(1, count);
        assertEquals("PT", rows.get(0).getData().getModule());
        temp.delete();
    }
}