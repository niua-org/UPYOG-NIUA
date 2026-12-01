package org.egov.infra.mdms.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigResponse;
import org.egov.infra.mdms.model.ConfigWorkflowRequest;
import org.egov.infra.mdms.service.ConfigService;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class ConfigControllerTest {

    @Mock
    private ConfigService configService;

    @InjectMocks
    private ConfigController controller;

    private static ConfigWorkflowRequest workflowRequest(Config config, RequestInfo requestInfo) {
        ConfigWorkflowRequest request = new ConfigWorkflowRequest();
        request.setConfig(config);
        request.setRequestInfo(requestInfo);
        return request;
    }

    @Test
    void create_success_returnsStandardAndLegacyConfigFields() {
        Config config = Config.builder().tenantId("pg").configType("THEME").themeType("LOGIN").build();
        ConfigWorkflowRequest request = workflowRequest(config, RequestInfo.builder().build());
        Config created = Config.builder().id("theme-1").build();
        when(configService.create(config, request.getRequestInfo(), null)).thenReturn(created);

        ResponseEntity<?> response = controller.create(request, null);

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

    @Test
    void create_validationFailureIsHandledByTracer() {
        Config config = Config.builder().tenantId("pg").configType("THEME").themeType("LOGIN").build();
        ConfigWorkflowRequest request = workflowRequest(config, RequestInfo.builder().build());
        when(configService.create(config, request.getRequestInfo(), null))
                .thenThrow(new CustomException("CONFIG_INVALID", "invalid"));

        assertThatThrownBy(() -> controller.create(request, null))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("invalid");
    }

    @Test
    void search_returnsPagedConfigResponse() {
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
                "pg", "THEME", "PROD", "LOGIN", null, null, null, false, 0, 100, request.getRequestInfo()))
                .thenReturn(List.of(result));

        ResponseEntity<?> response = controller.search(request, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        ConfigResponse body = (ConfigResponse) response.getBody();
        assertThat(body.getConfigs()).containsExactly(result);
        assertThat(body.getResponseInfo()).isNotNull();
    }

    @Test
    void legacyThemeSearchKeepsListResponseShape() {
        Config criteria = Config.builder().tenantId("pg").configType("THEME").build();
        ConfigWorkflowRequest request = workflowRequest(criteria, RequestInfo.builder().build());
        when(configService.search(
                "pg", "THEME", null, null, null, null, null, null, 0, 100, request.getRequestInfo()))
                .thenReturn(List.of(Config.builder().id("theme-1").build()));
        HttpServletRequest servletRequest = mock(HttpServletRequest.class);
        when(servletRequest.getRequestURI()).thenReturn("/mdms-v2/v1/theme-config/_search");

        ResponseEntity<?> response = controller.search(request, servletRequest);

        assertThat(response.getBody()).isInstanceOf(List.class);
        assertThat((List<?>) response.getBody()).hasSize(1);
    }
}
