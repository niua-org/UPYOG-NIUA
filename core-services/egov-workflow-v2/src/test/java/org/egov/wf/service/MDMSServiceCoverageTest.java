package org.egov.wf.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.wf.config.WorkflowConfig;
import org.egov.wf.repository.ServiceRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MDMSServiceCoverageTest {

    @Mock
    private WorkflowConfig config;
    @Mock
    private WorkflowConfig workflowConfig;
    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    private MDMSService mdmsService;

    @BeforeEach
    void setUp() {
        mdmsService = new MDMSService(config, serviceRequestRepository, workflowConfig);
        when(config.getMdmsHost()).thenReturn("http://mdms");
        when(config.getMdmsEndPoint()).thenReturn("/egov-mdms-service/v1/_search");
        when(config.getStateLevelTenantId()).thenReturn("pb");
        when(workflowConfig.getStateLevelTenantId()).thenReturn("pb");
    }

    @Test
    void stateLevelMapping_parsesBusinessServiceConfig() {
        Map<String, Object> mdmsPayload = new HashMap<>();
        Map<String, Object> workflow = new HashMap<>();
        workflow.put("BusinessServiceMasterConfig", List.of(
                Map.of("businessService", "TL", "isStatelevel", "true"),
                Map.of("businessService", "PT", "isStatelevel", "false")));
        Map<String, Object> mdmsRes = new HashMap<>();
        mdmsRes.put("Workflow", workflow);
        mdmsPayload.put("MdmsRes", mdmsRes);

        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(mdmsPayload);

        mdmsService.stateLevelMapping();

        assertThat(mdmsService.getStateLevelMapping())
                .containsEntry("TL", true)
                .containsEntry("PT", false);
    }

    @Test
    void mDMSCall_buildsRequestAndReturnsResult() {
        Object expected = Map.of("ok", true);
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(expected);

        assertThat(mdmsService.mDMSCall(new RequestInfo())).isSameAs(expected);
        verify(serviceRequestRepository).fetchResult(any(StringBuilder.class), any());
    }

    @Test
    void getBusinessServiceMDMS_usesDedicatedRequestBuilder() {
        Object expected = Map.of("workflow", "data");
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(expected);

        assertThat(mdmsService.getBusinessServiceMDMS()).isSameAs(expected);
    }

    @Test
    void fetchSlotPercentageForNearingSla_readsJsonPath() {
        Map<String, Object> commonMasters = new HashMap<>();
        commonMasters.put("wfSlaConfig", List.of(Map.of("slotPercentage", 80)));
        Map<String, Object> mdmsRes = new HashMap<>();
        mdmsRes.put("common-masters", commonMasters);
        Map<String, Object> payload = new HashMap<>();
        payload.put("MdmsRes", mdmsRes);

        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(payload);

        assertThat(mdmsService.fetchSlotPercentageForNearingSla(new RequestInfo())).isEqualTo(80);
    }

    @Test
    void getMdmsSearchUrl_concatenatesHostAndEndpoint() {
        StringBuilder url = mdmsService.getMdmsSearchUrl();
        assertThat(url.toString()).isEqualTo("http://mdms/egov-mdms-service/v1/_search");
    }
}
