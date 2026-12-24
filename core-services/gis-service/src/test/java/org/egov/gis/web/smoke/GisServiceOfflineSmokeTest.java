package org.egov.gis.web.smoke;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.gis.models.GisRequest;
import org.egov.gis.models.GisResponse;
import org.egov.gis.service.GisService;
import org.egov.gis.web.controller.GisController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Offline MockMvc smoke checks for {@link GisController}. Runs with {@code mvn verify} in
 * {@code gis-service}; does not require {@code BASE_URL} or a live UPYOG gateway.
 */
@ExtendWith(MockitoExtension.class)
class GisServiceOfflineSmokeTest {

    @Mock
    private GisService gisService;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new GisController(gisService)).build();
        objectMapper = new ObjectMapper();
    }

    /**
     * GET {@code /gis/v1/business-services} returns HTTP 200 and the adapter registry list from {@link GisService}.
     */
    @Test
    void businessServices_returns200() throws Exception {
        when(gisService.getAvailableBusinessServices()).thenReturn(List.of("PT", "ASSET"));

        mockMvc.perform(get("/gis/v1/business-services"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("PT"))
                .andExpect(jsonPath("$[1]").value("ASSET"));
    }

    /**
     * POST {@code /gis/v1/{service}/points/_search} returns HTTP 200 and echoes tenant plus {@code totalCount} from the mocked service layer.
     */
    @Test
    void pointsSearch_returns200WithTenantAndCount() throws Exception {
        GisRequest request = GisRequest.builder()
                .tenantId("pb.amritsar")
                .businessService("PT")
                .requestInfo(RequestInfo.builder().build())
                .build();
        GisResponse response = GisResponse.builder()
                .tenantId("pb.amritsar")
                .businessService("PT")
                .totalCount(0)
                .entities(Collections.emptyList())
                .build();
        when(gisService.getEntitiesWithPoints(any(GisRequest.class))).thenReturn(response);

        mockMvc.perform(post("/gis/v1/PT/points/_search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value("pb.amritsar"))
                .andExpect(jsonPath("$.totalCount").value(0));
    }

    /**
     * POST {@code /gis/v1/{service}/polygons/_search} returns HTTP 200 and echoes {@code businessService} and {@code totalCount}.
     */
    @Test
    void polygonsSearch_returns200WithBusinessService() throws Exception {
        GisRequest request = GisRequest.builder()
                .tenantId("pb.amritsar")
                .businessService("PT")
                .requestInfo(RequestInfo.builder().build())
                .build();
        GisResponse response = GisResponse.builder()
                .tenantId("pb.amritsar")
                .businessService("PT")
                .totalCount(1)
                .entities(Collections.emptyList())
                .build();
        when(gisService.getEntitiesWithPolygons(any(GisRequest.class))).thenReturn(response);

        mockMvc.perform(post("/gis/v1/PT/polygons/_search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.businessService").value("PT"))
                .andExpect(jsonPath("$.totalCount").value(1));
    }
}