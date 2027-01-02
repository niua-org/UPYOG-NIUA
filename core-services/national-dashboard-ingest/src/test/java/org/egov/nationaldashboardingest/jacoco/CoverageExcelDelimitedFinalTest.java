package org.egov.nationaldashboardingest.jacoco;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.DelimitedStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.ExcelStreamingBatchReader;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class CoverageExcelDelimitedFinalTest {

    @Test
    void excelBackfillsSharedRequestInfoAcrossRows() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(1);
        ObjectMapper mapper = new ObjectMapper();
        ExcelStreamingBatchReader reader = new ExcelStreamingBatchReader(mapper, props);

        String seed = mapper.writeValueAsString(IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "pb.amritsar"))
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build());
        String noInfo = mapper.writeValueAsString(IngestRequest.builder()
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build());

        File temp = File.createTempFile("excel-backfill", ".xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(temp)) {
            wb.createSheet().createRow(0).createCell(0).setCellValue(seed);
            wb.getSheetAt(0).createRow(1).createCell(0).setCellValue(noInfo);
            wb.write(out);
        }
        AtomicReference<IngestRowData> second = new AtomicReference<>();
        AtomicInteger batches = new AtomicInteger();
        reader.processExcelFileInBatches(temp, batch -> {
            batches.incrementAndGet();
            if (batches.get() == 2) {
                second.set(batch.get(0));
            }
        });
        assertEquals(2, batches.get());
        assertNotNull(second.get());
        assertNotNull(second.get().getRequestInfo());
        temp.delete();
    }

    @Test
    void delimitedMergesMetricsJsonColumn() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        DelimitedStreamingBatchReader reader = new DelimitedStreamingBatchReader(new ObjectMapper(), props);
        File f = File.createTempFile("merge-metrics", ".csv");
        try (FileWriter w = new FileWriter(f)) {
            w.write("date,module,state,ulb,ward,region,metrics\n");
            w.write("01-01-2024,PT,S,U,W,R,{\"transactions\":9}\n");
        }
        List<IngestRowData> rows = new ArrayList<>();
        assertEquals(1, reader.processDelimitedFileInBatches(f, ",", rows::addAll));
        assertEquals(9, rows.get(0).getData().getMetrics().get("transactions"));
        f.delete();
    }
}