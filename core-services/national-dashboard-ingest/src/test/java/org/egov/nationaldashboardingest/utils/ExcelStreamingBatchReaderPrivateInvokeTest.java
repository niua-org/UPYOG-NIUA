package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class ExcelStreamingBatchReaderPrivateInvokeTest {

    private ExcelStreamingBatchReader reader;
    private AtomicReference<org.egov.common.contract.request.RequestInfo> holder;

    @BeforeEach
    void setUp() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        reader = new ExcelStreamingBatchReader(new ObjectMapper(), props);
        holder = new AtomicReference<>();
        holder.set(NationalDashboardTestFixtures.requestInfo("u", "t"));
    }

    @Test
    void parseDataRowsFromRowJsonBranches() throws Exception {
        var method = ExcelStreamingBatchReader.class.getDeclaredMethod(
                "parseDataRowsFromRow", Row.class, AtomicReference.class);
        method.setAccessible(true);

        String goodData = "{\"date\":\"01-01-2024\",\"module\":\"PT\",\"state\":\"S\",\"ulb\":\"u\",\"ward\":\"w\",\"region\":\"r\",\"metrics\":{\"transactions\":1}}";
        assertFalse(((List<?>) method.invoke(reader, jsonRow(goodData), holder)).isEmpty());

        String requestMissingReq = "{\"ingestData\":[{\"date\":\"01-01-2024\",\"module\":\"PT\",\"state\":\"S\",\"ulb\":\"u\",\"ward\":\"w\",\"region\":\"r\",\"metrics\":{\"transactions\":1}}]}";
        @SuppressWarnings("unchecked")
        List<IngestRowData> noReqRows = (List<IngestRowData>) method.invoke(reader, jsonRow(requestMissingReq), holder);
        assertFalse(noReqRows.isEmpty());
        assertNotNull(noReqRows.get(0).getRequestInfo());

    }

    private static Row jsonRow(String payload) {
        Row row = mock(Row.class);
        when(row.getLastCellNum()).thenReturn((short) 1);
        Cell cell = mock(Cell.class);
        when(row.getCell(0)).thenReturn(cell);
        when(row.getCell(anyInt())).thenReturn(cell);
        when(cell.getCellType()).thenReturn(CellType.STRING);
        when(cell.getStringCellValue()).thenReturn(payload);
        return row;
    }
}