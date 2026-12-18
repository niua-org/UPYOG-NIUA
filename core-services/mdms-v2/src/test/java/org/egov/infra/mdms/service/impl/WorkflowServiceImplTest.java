package org.egov.infra.mdms.service.impl;

import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Covers workflow creation and transitions, including invalid responses and service failures. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkflowServiceImplTest {

    @Mock
    private ApplicationConfig applicationConfig;

    @Mock
    private RestTemplate restTemplate;

    private WorkflowServiceImpl workflowService;

    @BeforeEach
    void setUp() {
        workflowService = new WorkflowServiceImpl(applicationConfig, restTemplate);
        when(applicationConfig.getWorkflowHost()).thenReturn("http://workflow");
        when(applicationConfig.getWorkflowTransitionEndpoint()).thenReturn("/transition");
        when(applicationConfig.getConfigBusinessService()).thenReturn("THEME_CONFIG");
        when(applicationConfig.getConfigWorkflowModule()).thenReturn("MDMS");
        when(applicationConfig.getLegacyThemeBusinessService()).thenReturn("THEME_CONFIG");
    }

    /** Verifies successful workflow creation returns the workflow identifier. */
    @Test
    void createWorkflow_success_returnsWorkflowId() {
        Map<String, Object> response = Map.of(
                "ProcessInstances", List.of(Map.of("id", "wf-123")));
        when(restTemplate.postForObject(eq("http://workflow/transition"), any(), eq(Map.class)))
                .thenReturn(response);

        String workflowId = workflowService.createWorkflow(config(), RequestInfo.builder().build());

        assertThat(workflowId).isEqualTo("wf-123");
        ArgumentCaptor<Object> requestCaptor = ArgumentCaptor.forClass(Object.class);
        verify(restTemplate).postForObject(eq("http://workflow/transition"), requestCaptor.capture(), eq(Map.class));
        assertThat(requestCaptor.getValue()).isNotNull();
    }

    /** Verifies workflow creation fails when the response has no process instance. */
    @Test
    void createWorkflow_emptyResponse_throwsException() {
        when(restTemplate.postForObject(any(), any(), eq(Map.class))).thenReturn(new HashMap<>());

        assertThatThrownBy(() ->
                workflowService.createWorkflow(config(), RequestInfo.builder().build()))
                .isInstanceOf(org.egov.tracer.model.CustomException.class)
                .hasMessageContaining("did not return a workflow identifier");
    }

    /** Verifies workflow service errors are converted to configuration workflow exceptions. */
    @Test
    void createWorkflow_restFailure_throwsException() {
        when(restTemplate.postForObject(eq("http://workflow/transition"), any(), eq(Map.class)))
                .thenThrow(new RestClientException("down"));

        assertThatThrownBy(() ->
                workflowService.createWorkflow(config(), RequestInfo.builder().build()))
                .isInstanceOf(org.egov.tracer.model.CustomException.class)
                .hasMessageContaining("Unable to process the configuration workflow action");
    }

    /** Verifies successful workflow transitions return the resulting workflow identifier. */
    @Test
    void transitionWorkflow_success_returnsWorkflowId() {
        Map<String, Object> instance = new HashMap<>();
        instance.put("id", "wf-transition");
        Map<String, Object> response = new HashMap<>();
        response.put("ProcessInstances", List.of(instance));
        when(restTemplate.postForObject(eq("http://workflow/transition"), any(), eq(Map.class)))
                .thenReturn(response);

        String workflowId = workflowService.transitionWorkflow(
                config(), RequestInfo.builder().build(), "APPROVE");

        assertThat(workflowId).isEqualTo("wf-transition");
    }

    /** Verifies transitions fail when the response omits process instances. */
    @Test
    void transitionWorkflow_missingProcessInstances_throwsException() {
        when(restTemplate.postForObject(any(), any(), eq(Map.class))).thenReturn(Map.of("status", "ok"));

        assertThatThrownBy(() ->
                workflowService.transitionWorkflow(
                        config(), RequestInfo.builder().build(), "REJECT"))
                .isInstanceOf(org.egov.tracer.model.CustomException.class)
                .hasMessageContaining("did not return a workflow identifier");
    }

    @Test
    void createWorkflow_usesConfigBusinessServiceWhenPresent() {
        Map<String, Object> response = Map.of(
                "ProcessInstances", List.of(Map.of("id", "wf-456")));
        when(restTemplate.postForObject(eq("http://workflow/transition"), any(), eq(Map.class)))
                .thenReturn(response);
        Config config = Config.builder()
                .id("theme-1")
                .tenantId("pg.citya")
                .configType("FORM")
                .businessService("THEME_CONFIG")
                .build();

        assertThat(workflowService.createWorkflow(config, RequestInfo.builder().build()))
                .isEqualTo("wf-456");
    }

    @Test
    void createWorkflow_invalidBusinessService_throws() {
        Config config = Config.builder()
                .id("theme-1")
                .tenantId("pg.citya")
                .configType("FORM")
                .businessService("OTHER")
                .build();
        assertThatThrownBy(() ->
                workflowService.createWorkflow(config, RequestInfo.builder().build()))
                .isInstanceOf(org.egov.tracer.model.CustomException.class);
    }

    @Test
    void transitionWorkflow_restFailure_throws() {
        when(restTemplate.postForObject(any(), any(), eq(Map.class)))
                .thenThrow(new RestClientException("down"));
        assertThatThrownBy(() ->
                workflowService.transitionWorkflow(config(), RequestInfo.builder().build(), "REJECT"))
                .isInstanceOf(org.egov.tracer.model.CustomException.class);
    }

    @Test
    void transitionWorkflow_emptyInstances_throws() {
        when(restTemplate.postForObject(any(), any(), eq(Map.class)))
                .thenReturn(Map.of("ProcessInstances", List.of()));
        assertThatThrownBy(() ->
                workflowService.transitionWorkflow(config(), RequestInfo.builder().build(), "APPROVE"))
                .isInstanceOf(org.egov.tracer.model.CustomException.class);
    }

    private static Config config() {
        return Config.builder()
                .id("theme-1")
                .tenantId("pg.citya")
                .configType("THEME") // Enables legacy THEME workflow fallback.
                .build();
    }

}
