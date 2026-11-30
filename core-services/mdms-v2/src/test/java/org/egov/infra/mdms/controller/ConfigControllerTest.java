package org.egov.infra.mdms.controller;

import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigWorkflowRequest;
import org.egov.infra.mdms.service.ConfigService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfigControllerTest {

    @Mock
    private ConfigService configService;

    @InjectMocks
    private ConfigController controller;

    private static ConfigWorkflowRequest workflowRequest(Config theme, RequestInfo requestInfo) {
        ConfigWorkflowRequest request = new ConfigWorkflowRequest();
        request.setConfig(theme);
        request.setRequestInfo(requestInfo);
        return request;
    }

    @Test
    void create_success_returnsOkWithId() {
        Config theme = Config.builder().tenantId("pg").configType("THEME").themeType("LOGIN").build();
        ConfigWorkflowRequest request = workflowRequest(theme, RequestInfo.builder().build());
        Config created = Config.builder().id("theme-1").build();
        when(configService.create(theme, request.getRequestInfo(), null)).thenReturn(created);

        ResponseEntity<?> response = controller.create(request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((Map<?, ?>) response.getBody()).get("id")).isEqualTo("theme-1");
    }

    @Test
    void create_failure_returnsInternalServerError() {
        Config theme = Config.builder().tenantId("pg").configType("THEME").themeType("LOGIN").build();
        ConfigWorkflowRequest request = workflowRequest(theme, RequestInfo.builder().build());
        when(configService.create(theme, request.getRequestInfo(), null))
                .thenThrow(new RuntimeException("boom"));

        ResponseEntity<?> response = controller.create(request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    void search_returnsThemeList() {
        Config theme = Config.builder().tenantId("pg").configType("THEME").environment("PROD").themeType("LOGIN").isActive(true).build();
        ConfigWorkflowRequest request = workflowRequest(theme, null);
        when(configService.search("pg", "THEME", "PROD", "LOGIN", true))
                .thenReturn(List.of(Config.builder().id("t1").build()));

        ResponseEntity<?> response = controller.search(request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List<?>) response.getBody()).hasSize(1);
    }
}
