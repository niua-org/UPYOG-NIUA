package org.egov.nationaldashboardingest.utils;

import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.service.StateListDB;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExcelUtilTest {

    @Mock
    private StateListDB stateListDB;

    @InjectMocks
    private ExcelUtil excelUtil;

    @Test
    void generatesAttachmentPerState() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        ExcelUtil util = new ExcelUtil(stateListDB, props);

        Map<String, Map<String, List<String>>> db = new HashMap<>();
        db.put("PB", Map.of("ulb1", List.of("PT")));
        when(stateListDB.findIfRecordExists()).thenReturn(db);

        Map<String, Map<String, Object>> states = new HashMap<>();
        Map<String, Object> officer = new HashMap<>();
        officer.put("ULBs", List.of("ulb1"));
        states.put("PB", officer);

        var attachments = util.generateExcelFiles(states);
        assertEquals(1, attachments.size());
        assertEquals("PB.xlsx", attachments.get(0).getFileName());
        assertTrue(attachments.get(0).getContent().length > 0);
    }
}