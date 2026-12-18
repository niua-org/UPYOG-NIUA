package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExcelStreamingBatchReaderJacocoBranchesTest {

    @Test
    void coversJsonFallbacksRequestInfoBackfillAndEmptyRows() throws Exception {
        ApplicationProperties props = mock(ApplicationProperties.class);
        when(props.getBatchSize()).thenReturn(1);
        ObjectMapper mapper = new ObjectMapper();
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(mapper, props);

        String withReqInfo = mapper.writeValueAsString(IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "pb.amritsar"))
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build());
        String withoutReqInfo = mapper.writeValueAsString(IngestRequest.builder()
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build());
        String badIngest = "{\"RequestInfo\":{},\"ingestData\":[}";
        String goodDataOnly = "{\"date\":\"01-01-2024\",\"module\":\"PT\",\"state\":\"S\",\"ulb\":\"u\",\"ward\":\"w\",\"region\":\"r\",\"metrics\":{\"transactions\":1}}";
        String badDataOnly = "{\"Data\":{\"noFields\":true}}";

        File temp = File.createTempFile("excel-branches", ".xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            var sheet = wb.createSheet();
            sheet.createRow(0).createCell(0).setBlank();
            sheet.createRow(1).createCell(0).setCellValue(withReqInfo);
            sheet.createRow(2).createCell(0).setCellValue(withoutReqInfo);
            sheet.createRow(3).createCell(0).setCellValue(badIngest);
            sheet.createRow(4).createCell(0).setCellValue(goodDataOnly);
            sheet.createRow(5).createCell(0).setCellValue(badDataOnly);
            var tabular = sheet.createRow(6);
            tabular.createCell(0).setCellValue("01-01-2024");
            tabular.createCell(1).setCellValue("PT");
            tabular.createCell(2).setCellValue("S");
            tabular.createCell(3).setCellValue("u");
            tabular.createCell(4).setCellValue("w");
            tabular.createCell(5).setCellValue("r");
            tabular.createCell(6).setCellValue("{\"transactions\":2}");
            var whitespaceOnly = sheet.createRow(7);
            whitespaceOnly.createCell(0).setCellValue("   ");
            whitespaceOnly.createCell(1).setCellType(CellType.BLANK);
            wb.write(out);
        }

        AtomicReference<Integer> lastBatchSize = new AtomicReference<>();
        int total = reader.processExcelFileInBatches(temp, batch -> lastBatchSize.set(batch.size()));
        assertTrue(total >= 3);
        assertNotNull(lastBatchSize.get());
        temp.delete();
    }
}