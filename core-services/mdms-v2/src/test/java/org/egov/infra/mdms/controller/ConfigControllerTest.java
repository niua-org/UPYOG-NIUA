package org.egov.infra.mdms.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigCriteria;
import org.egov.infra.mdms.model.ConfigResponse;
import org.egov.infra.mdms.model.ConfigWorkflowRequest;
import org.egov.infra.mdms.service.ConfigService;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestHeader;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** Covers configuration controller response, validation, and search behavior. */
@ExtendWith(MockitoExtension.class)
class ConfigControllerTest {

    @Mock
    private ConfigService configService;
    @Mock
    private ApplicationConfig applicationConfig;

    @InjectMocks
    private ConfigController controller;

    private static ConfigWorkflowRequest workflowRequest(Config config, RequestInfo requestInfo) {
        ConfigWorkflowRequest request = new ConfigWorkflowRequest();
        request.setConfig(config);
        request.setRequestInfo(requestInfo);
        return request;
    }

    /** Verifies creation returns the standard response envelope and configuration fields. */
    @Test
    void create_success_returnsStandardAndLegacyConfigFields() {
        Config config = Config.builder().tenantId("pg").configType("THEME").themeType("LOGIN").build();
        ConfigWorkflowRequest request = workflowRequest(config, RequestInfo.builder().build());
        Config created = Config.builder().id("theme-1").build();
        when(configService.create(config, request.getRequestInfo(), null)).thenReturn(created);

        ResponseEntity<?> response = controller.create(request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        ConfigResponse body = (ConfigResponse) response.getBody();
        assertThat(body.getConfig().getId()).isEqualTo("theme-1");
        assertThat(body.getConfigs()).containsExactly(created);
        assertThat(body.getResponseInfo()).isNotNull();
        JsonNode json = new ObjectMapper().valueToTree(body);
        assertThat(json.has("ResponseInfo")).isTrue();
        assertThat(json.has("Configs")).isTrue();
        assertThat(json.get("id").asText()).isEqualTo("theme-1");
        assertThat(json.get("Status").asText()).isEqualTo("Config created successfully");
    }

    /** Verifies create validation errors propagate through the controller's tracer handling. */
    @Test
    void create_validationFailureIsHandledByTracer() {
        Config config = Config.builder().tenantId("pg").configType("THEME").themeType("LOGIN").build();
        ConfigWorkflowRequest request = workflowRequest(config, RequestInfo.builder().build());
        when(configService.create(config, request.getRequestInfo(), null))
                .thenThrow(new CustomException("CONFIG_INVALID", "invalid"));

        assertThatThrownBy(() -> controller.create(request))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("invalid");
    }

    /** Verifies configuration search returns a paged response using configured defaults. */
    @Test
    void search_returnsPagedConfigResponse() {
        when(applicationConfig.getConfigSearchDefaultOffset()).thenReturn(0);
        when(applicationConfig.getConfigSearchDefaultLimit()).thenReturn(100);
        Config criteria = Config.builder()
                .tenantId("pg")
                .configType("THEME")
                .environment("PROD")
                .themeType("LOGIN")
                .isActive(false)
                .build();
        ConfigWorkflowRequest request = workflowRequest(criteria, RequestInfo.builder().build());
        Config result = Config.builder().id("theme-1").build();
        when(configService.search(
                argThat(c -> "pg".equals(c.getTenantId())
                        && "THEME".equals(c.getConfigType())
                        && "PROD".equals(c.getEnvironment())
                        && "LOGIN".equals(c.getThemeType())
                        && Boolean.FALSE.equals(c.getIsActive())
                        && c.getOffset() == 0
                        && c.getLimit() == 100),
                eq(request.getRequestInfo()),
                eq(null)))
                .thenReturn(List.of(result));

        ResponseEntity<?> response = controller.search(request, null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        ConfigResponse body = (ConfigResponse) response.getBody();
        assertThat(body.getConfigs()).containsExactly(result);
        assertThat(body.getResponseInfo()).isNotNull();
    }

    @Test
    void search_missingConfig_throws() {
        ConfigWorkflowRequest request = workflowRequest(null, RequestInfo.builder().build());
        assertThatThrownBy(() -> controller.search(request, null, null))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void search_customOffsetAndLimit_passedToService() {
        Config criteria = Config.builder().tenantId("pg").configType("THEME").build();
        ConfigWorkflowRequest request = workflowRequest(criteria, RequestInfo.builder().build());
        request.setOffset(5);
        request.setLimit(20);
        when(configService.search(any(ConfigCriteria.class), any(), any())).thenReturn(List.of());
        controller.search(request, null, null);
        org.mockito.Mockito.verify(configService).search(
                argThat(c -> c.getOffset() == 5 && c.getLimit() == 20),
                any(),
                eq(null));
    }

    /** Verifies search forwards the ID, status and Origin header to the service. */
    @Test
    void search_forwardsIdStatusAndBrowserOrigin() {
        Config criteria = Config.builder().id("theme-1").tenantId("pg").configType("THEME")
                .status("PENDING").build();
        ConfigWorkflowRequest request = workflowRequest(criteria, RequestInfo.builder().build());
        request.setOffset(0);
        request.setLimit(5);
        when(configService.search(
                argThat(c -> "theme-1".equals(c.getId()) && "PENDING".equals(c.getStatus())
                        && c.getOffset() == 0 && c.getLimit() == 5),
                eq(request.getRequestInfo()),
                eq("https://niuatt.niua.in"))).thenReturn(List.of());

        assertThat(controller.search(request, "https://niuatt.niua.in", "https://ignored.example").getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    /** Verifies Referer is used when the Origin header is absent. */
    @Test
    void search_fallsBackToRefererWhenOriginIsMissing() {
        Config criteria = Config.builder().id("theme-1").tenantId("pg").configType("THEME").build();
        ConfigWorkflowRequest request = workflowRequest(criteria, RequestInfo.builder().build());
        request.setOffset(0);
        request.setLimit(5);
        when(configService.search(
                argThat(c -> "theme-1".equals(c.getId()) && c.getOffset() == 0 && c.getLimit() == 5),
                eq(request.getRequestInfo()),
                eq("https://niuatt.niua.in/upyog-ui/employee"))).thenReturn(List.of());

        assertThat(controller.search(request, null, "https://niuatt.niua.in/upyog-ui/employee").getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void search_bindsOptionalOriginAndRefererHeaders() throws NoSuchMethodException {
        Method search = ConfigController.class.getMethod("search", ConfigWorkflowRequest.class, String.class, String.class);

        RequestHeader origin = (RequestHeader) search.getParameterAnnotations()[1][0];
        RequestHeader referer = (RequestHeader) search.getParameterAnnotations()[2][0];
        assertThat(origin.value()).isEqualTo("Origin");
        assertThat(origin.required()).isFalse();
        assertThat(referer.value()).isEqualTo("Referer");
        assertThat(referer.required()).isFalse();
    }

    @Test
    void update_andWorkflowAction_returnOk() {
        Config config = Config.builder().id("c1").tenantId("pg").build();
        ConfigWorkflowRequest request = workflowRequest(config, RequestInfo.builder().build());
        request.setAction("PUBLISH");
        when(configService.update(any(), any(), any())).thenReturn(config);
        when(configService.updateWorkflowStatus(any(), any(), any())).thenReturn(config);
        assertThat(controller.update(request).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.workflowUpdate(request).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

}