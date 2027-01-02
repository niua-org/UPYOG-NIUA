package org.egov.nationaldashboardingest.smoke;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.nationaldashboardingest.service.BulkIngestService;
import org.egov.nationaldashboardingest.service.IngestService;
import org.egov.nationaldashboardingest.service.StateFetchService;
import org.egov.nationaldashboardingest.utils.EmailUtil;
import org.egov.nationaldashboardingest.web.controllers.BulkDataIngestController;
import org.egov.nationaldashboardingest.web.controllers.EmailController;
import org.egov.nationaldashboardingest.web.controllers.MetricIngestController;
import org.egov.nationaldashboardingest.web.models.BulkIngestInitDetail;
import org.egov.nationaldashboardingest.web.models.BulkIngestInitRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.upyog.externalaudit.service.ExternalApiAuditLogger;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Offline MockMvc smoke tests for REST controllers (no live Kafka, Postgres, or gateway).
 */
class NationalDashboardIngestOfflineSmokeTest {

    @Test
    void bulkInitEndpointReturnsOk() throws Exception {
        BulkIngestService bulkIngestService = mock(BulkIngestService.class);
        when(bulkIngestService.init(any())).thenReturn(1);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new BulkDataIngestController(bulkIngestService)).build();

        BulkIngestInitRequest request = BulkIngestInitRequest.builder()
                .details(BulkIngestInitDetail.builder().fileName("demo.xlsx").stateCode("pb").build())
                .build();
        mockMvc.perform(post("/bulk/v1/_init")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new ObjectMapper().writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    void emailEndpointAcceptsRequest() throws Exception {
        StateFetchService stateFetchService = mock(StateFetchService.class);
        EmailUtil emailUtil = mock(EmailUtil.class);
        when(stateFetchService.stateList(any())).thenReturn(Map.of());
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new EmailController(stateFetchService, emailUtil)).build();

        mockMvc.perform(post("/email/_sendEmail")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"RequestInfo\":{\"apiId\":\"a\",\"ver\":\"1\",\"msgId\":\"m\"}}"))
                .andExpect(status().isOk());
    }

    @Test
    void metricIngestEndpointReturnsOk() throws Exception {
        IngestService ingestService = mock(IngestService.class);
        ExternalApiAuditLogger auditLogger = mock(ExternalApiAuditLogger.class);
        when(auditLogger.logInboundApi(any(), any())).thenAnswer(inv -> inv.getArgument(1, java.util.function.Supplier.class).get());
        when(ingestService.ingestData(any())).thenReturn(java.util.List.of(1));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MetricIngestController(ingestService, auditLogger)).build();

        String body = "{\"RequestInfo\":{\"apiId\":\"a\",\"ver\":\"1\",\"msgId\":\"m\",\"userInfo\":{\"uuid\":\"u\",\"tenantId\":\"pb\"}},"
                + "\"Data\":[{\"date\":\"01-01-2024\",\"module\":\"PT\",\"state\":\"S\",\"ulb\":\"u\",\"ward\":\"w\",\"region\":\"r\",\"metrics\":{\"transactions\":1}}]}";
        mockMvc.perform(post("/metric/_ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }
}