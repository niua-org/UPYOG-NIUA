package org.egov.tenant.smoke;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.tenant.domain.service.TenantService;
import org.egov.tenant.web.contract.factory.ResponseInfoFactory;
import org.egov.tenant.web.controller.TenantController;
import org.egov.tracer.kafka.ErrorQueueProducer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Offline MockMvc smoke for tenant (no live gateway or UPYOG stack required).
 */
@Tag("offline")
@Tag("smoke")
@ExtendWith(SpringExtension.class)
@WebMvcTest(TenantController.class)
class TenantOfflineSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TenantService tenantService;

    @MockitoBean
    private ResponseInfoFactory responseInfoFactory;

    @MockitoBean
    private ErrorQueueProducer errorQueueProducer;

    @Test
    void tenantSearchEndpoint_returnsOk() throws Exception {
        when(tenantService.getTenants(any(), any(RequestInfo.class))).thenReturn(Collections.emptyList());
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(RequestInfo.class), anyBoolean()))
                .thenReturn(ResponseInfo.builder().apiId("tenant").build());

        mockMvc.perform(post("/v1/tenant/_search")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"RequestInfo\":{\"apiId\":\"tenant\",\"ver\":\"1.0\",\"msgId\":\"smoke\",\"action\":\"search\"}}"))
                .andExpect(status().isOk());
    }
}