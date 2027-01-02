package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import org.egov.tracer.model.CustomException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExcelStreamingBatchReaderComprehensiveTest {

    @Mock
    private ApplicationProperties applicationProperties;

    private ExcelStreamingBatchReader reader;

    @BeforeEach
    void setUp() {
        reader = new ExcelStreamingBatchReader(new ObjectMapper(), applicationProperties);
        lenient().when(applicationProperties.getBatchSize()).thenReturn(100);
    }

    @Test
    void parsesDataJsonScalarRowAndCellTypes() throws Exception {
        File temp = File.createTempFile("excel-full", ".xlsx");
        String dataJson = "{\"date\":\"01-01-2024\",\"module\":\"PT\",\"state\":\"S\",\"ulb\":\"u\",\"ward\":\"w\",\"region\":\"r\",\"metrics\":{\"transactions\":2}}";
        try (XSSFWorkbook workbook = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            XSSFSheet sheet = workbook.createSheet();
            sheet.createRow(0); // empty
            sheet.createRow(1).createCell(0).setCellValue("date"); // header-like
            var typed = sheet.createRow(2);
            typed.createCell(0).setCellValue(dataJson);
            var tabular = sheet.createRow(3);
            tabular.createCell(0).setCellValue("01-01-2024");
            tabular.createCell(1).setCellValue("PT");
            tabular.createCell(2).setCellValue("S");
            tabular.createCell(3).setCellValue("u");
            tabular.createCell(4).setCellValue("w");
            tabular.createCell(5).setCellValue("r");
            tabular.createCell(6).setCellValue("{\"transactions\":4}");
            var cells = sheet.createRow(4);
            cells.createCell(0).setCellValue(true);
            cells.createCell(1).setCellValue(1.5);
            org.apache.poi.ss.usermodel.CreationHelper helper = workbook.getCreationHelper();
            var dateCell = cells.createCell(2);
            dateCell.setCellValue(new java.util.Date(0L));
            var style = workbook.createCellStyle();
            style.setDataFormat(helper.createDataFormat().getFormat("m/d/yy"));
            dateCell.setCellStyle(style);
            cells.createCell(3).setCellFormula("1+1");
            cells.createCell(4).setBlank();
            workbook.write(out);
        }
        List<Integer> batches = new ArrayList<>();
        int count = reader.processExcelFileInBatches(temp, batch -> batches.add(batch.size()));
        assertTrue(count >= 2);
        temp.delete();
    }

    @Test
    void wrapsIoFailuresAsCustomException() {
        File missing = new File("/tmp/does-not-exist-national-ingest.xlsx");
        assertThrows(CustomException.class, () -> reader.processExcelFileInBatches(missing, list -> {
        }));
    }
}