package org.egov.nationaldashboardingest.utils;

import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.web.models.Attachments;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailUtilTest {

    @Mock
    private Producer producer;
    @Mock
    private ExcelUtil excelUtil;

    @InjectMocks
    private EmailUtil emailUtil;

    @Test
    void createsAndSendsEmailRequests() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        EmailUtil util = new EmailUtil(producer, props, excelUtil);

        Map<String, Map<String, Object>> states = new HashMap<>();
        Map<String, Object> officer = new HashMap<>();
        officer.put("email", "state@example.com");
        officer.put("nodalOfficer", "Officer");
        officer.put("ULBs", List.of("ulb1"));
        states.put("PB", officer);

        Attachments attachment = new Attachments();
        attachment.setFileName("PB.xlsx");
        attachment.setContent(new byte[] {1});
        when(excelUtil.generateExcelFiles(states)).thenReturn(List.of(attachment));

        assertEquals(1, util.createEmailRequest(NationalDashboardTestFixtures.requestInfo("u", "t"), states).size());
        util.sendEmail(NationalDashboardTestFixtures.requestInfo("u", "t"), states);
        verify(producer).push(eq("email-topic"), any());
    }
}