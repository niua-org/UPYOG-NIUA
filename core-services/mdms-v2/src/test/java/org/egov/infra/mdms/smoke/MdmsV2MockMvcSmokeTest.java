package org.egov.infra.mdms.smoke;

import com.fasterxml.jackson.databind.ObjectMapper;
import net.minidev.json.JSONArray;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.controller.MDMSController;
import org.egov.infra.mdms.model.MdmsCriteria;
import org.egov.infra.mdms.model.MdmsCriteriaReq;
import org.egov.infra.mdms.service.MDMSService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Offline MockMvc smoke checks for mdms-v2 HTTP mappings (no Spring Boot context or live stack).
 */
@ExtendWith(MockitoExtension.class)
class MdmsV2MockMvcSmokeTest {

    @Mock
    private MDMSService mdmsService;

    @InjectMocks
    private MDMSController mdmsController;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(mdmsController).build();
        objectMapper = new ObjectMapper();
    }

    @Test
    void v1Search_returnsOkWithMdmsRes() throws Exception {
        Map<String, Map<String, JSONArray>> masters = new HashMap<>();
        when(mdmsService.search(any(MdmsCriteriaReq.class))).thenReturn(masters);

        MdmsCriteriaReq body = MdmsCriteriaReq.builder()
                .requestInfo(RequestInfo.builder().build())
                .mdmsCriteria(MdmsCriteria.builder().tenantId("pg").build())
                .build();

        mockMvc.perform(post("/v1/_search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.MdmsRes").exists());
    }
}