package org.egov.infra.mdms.service.impl;

import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.repository.ConfigRepository;
import org.egov.infra.mdms.service.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfigServiceImplTest {

    @Mock
    private ConfigRepository configRepository;
    @Mock
    private WorkflowService workflowService;

    private ConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ConfigServiceImpl(configRepository, workflowService);
    }

    @Test
    void create_firstThemeForTenant_setsSystemDefaultAndPersists() {
        Config input = Config.builder()
                .tenantId("pg.citya")
                .configType("THEME")
                .themeType("LOGIN")
                .build();

        when(configRepository.existsConfig("pg.citya", "THEME", "PROD", "LOGIN"))
                .thenReturn(false);
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf-1");

        Config created = service.create(input, RequestInfo.builder().build());

        assertThat(created.getThemeName()).isEqualTo("System Default");
        assertThat(created.getStatus()).isEqualTo("PENDING");
        assertThat(created.getIsActive()).isFalse();
        assertThat(created.getId()).isNotBlank();
        assertThat(created.getWorkflowId()).isEqualTo("wf-1");

        verify(configRepository).createStaging(created);
        verify(configRepository, never())
                .deactivateAllConfigs("pg.citya", "THEME", "PROD", "LOGIN");
    }

    @Test
    void create_duplicateThemeName_throwsRuntimeException() {
        Config input = Config.builder()
                .tenantId("pg.citya")
                .configType("THEME")
                .themeType("LOGIN")
                .themeName("City Theme")
                .build();
        when(configRepository.existsConfig("pg.citya", "THEME", "PROD", "LOGIN")).thenReturn(true);
        when(configRepository.existsConfigName("pg.citya", "THEME", "PROD", "LOGIN", "City Theme")).thenReturn(true);

        assertThatThrownBy(() -> service.create(input, RequestInfo.builder().build()))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void update_missingThemeName_throwsRuntimeException() {
        Config input = Config.builder()
                .id("theme-1")
                .tenantId("pg.citya")
                .configType("THEME")
                .themeType("LOGIN")
                .build();

        assertThatThrownBy(() -> service.update(input, RequestInfo.builder().build()))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Theme name is mandatory");
    }

    @Test
    void update_validRequest_createsPendingStagingRow() {
        Config input = Config.builder()
                .tenantId("pg.citya")
                .configType("THEME")
                .themeType("LOGIN")
                .themeName("City Theme")
                .build();

        when(configRepository.existsConfig("pg.citya", "THEME", "PROD", "LOGIN"))
                .thenReturn(false);
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf-1");

        Config updated = service.update(input, RequestInfo.builder().build());

        assertThat(updated.getStatus()).isEqualTo("PENDING");
        assertThat(updated.getWorkflowId()).isEqualTo("wf-1");

        verify(configRepository).createStaging(updated);
    }

    @Test
    void updateWorkflowStatus_setDefault_activatesTheme() {
        Config input = Config.builder()
                .id("theme-1")
                .tenantId("pg.citya")
                .configType("THEME")
                .themeType("LOGIN")
                .build();

        Config result = service.updateWorkflowStatus(
                input, "SET_DEFAULT", RequestInfo.builder().build());

        assertThat(result.getIsActive()).isTrue();
        verify(configRepository).deployConfig(input);
    }

    @Test
    void search_delegatesToRepository() {
        when(configRepository.search("pg.citya", "THEME", "PROD", "LOGIN", true))
                .thenReturn(java.util.List.of(Config.builder().id("t1").build()));

        assertThat(service.search("pg.citya", "THEME", "PROD", "LOGIN", true)).hasSize(1);
    }
}
