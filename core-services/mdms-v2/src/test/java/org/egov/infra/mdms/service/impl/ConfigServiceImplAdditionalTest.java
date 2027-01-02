package org.egov.infra.mdms.service.impl;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigCriteria;
import org.egov.infra.mdms.repository.ConfigRepository;
import org.egov.infra.mdms.service.ConfigAuthService;
import org.egov.infra.mdms.service.WorkflowService;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ConfigServiceImplAdditionalTest {

    private static final String ID = "11111111-1111-4111-8111-111111111111";

    @Mock
    private ConfigRepository configRepository;
    @Mock
    private WorkflowService workflowService;
    @Mock
    private ApplicationConfig applicationConfig;
    @Mock
    private ConfigAuthService configAuthService;

    private ConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ConfigServiceImpl(configRepository, workflowService, applicationConfig, configAuthService);
        when(applicationConfig.getConfigBusinessService()).thenReturn("CONFIG");
        when(applicationConfig.getConfigWorkflowModule()).thenReturn("MDMS");
    }

    @Test
    void create_asDraft_skipsWorkflow() {
        Config input = formConfig("pg");
        Config created = service.create(input, requestInfo(), "DRAFT");
        assertThat(created.getStatus()).isEqualTo("DRAFT");
        assertThat(created.getWorkflowId()).isNull();
        verify(workflowService, never()).createWorkflow(any(), any());
        verify(configRepository).createStaging(created);
    }

    @Test
    void create_invalidAction_throws() {
        Config config = formConfig("pg");
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.create(config, info, "SUBMIT"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void create_nullConfig_throws() {
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.create(null, info, "PUBLISH"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void create_themeWithoutThemeType_throws() {
        Config config = Config.builder().tenantId("pg").configType("THEME").build();
        when(configRepository.existsConfig(any(), any(), any(), any())).thenReturn(true);
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.create(config, info, "PUBLISH"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void create_reservedThemeName_throws() {
        Config config = Config.builder()
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .themeName("System Default")
                .build();
        when(configRepository.existsConfig("pg", "THEME", "PROD", "LOGIN")).thenReturn(true);
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.create(config, info, "PUBLISH"))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("reserved");
    }

    @Test
    void create_pendingExists_throws() {
        Config config = formConfig("pg");
        when(configRepository.existsPendingConfig(config)).thenReturn(true);
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.create(config, info, "PUBLISH"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void update_blankIdPublish_delegatesToCreate() {
        Config config = formConfig("pg");
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        Config result = service.update(config, requestInfo(), "PUBLISH");
        assertThat(result.getStatus()).isEqualTo("PENDING");
        verify(configRepository).createStaging(any());
    }

    @Test
    void update_blankIdDraft_throws() {
        Config config = formConfig("pg");
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.update(config, info, "DRAFT"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void update_draftSave_keepsDraftWithoutWorkflow() {
        Config stored = draftForm(ID);
        Config request = Config.builder().id(ID).tenantId("pg").configType("FORM").build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config updated = service.update(request, requestInfo(), "DRAFT");
        assertThat(updated.getStatus()).isEqualTo("DRAFT");
        assertThat(updated.getWorkflowId()).isNull();
        verify(configRepository).updateDraft(updated);
    }

    @Test
    void update_scopeMismatch_throws() {
        Config stored = draftForm(ID);
        Config request = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("THEME")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.update(request, info, "DRAFT"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void update_themeDraftMissingName_throws() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .environment("PROD")
                .status("DRAFT")
                .build();
        Config request = Config.builder().id(ID).tenantId("pg").configType("THEME").build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.update(request, info, "DRAFT"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void findStored_invalidUuid_throws() {
        Config config = Config.builder().id("not-uuid").tenantId("pg").build();
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.updateWorkflowStatus(config, "APPROVE", info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void findStored_notFound_throws() {
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(null);
        Config config = Config.builder().id(ID).tenantId("pg").build();
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.updateWorkflowStatus(config, "APPROVE", info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void updateWorkflowStatus_missingIdOrTenant_throws() {
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.updateWorkflowStatus(null, "APPROVE", info))
                .isInstanceOf(CustomException.class);
        Config missingId = Config.builder().tenantId("pg").build();
        assertThatThrownBy(() -> service.updateWorkflowStatus(missingId, "APPROVE", info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void updateWorkflowStatus_rejectPending_succeeds() {
        Config stored = pendingTheme(ID);
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        when(workflowService.transitionWorkflow(any(), any(), eq("REJECT"))).thenReturn("wf-r");
        Config result = service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(), "REJECT", requestInfo());
        assertThat(result.getStatus()).isEqualTo("REJECTED");
        assertThat(result.getIsActive()).isFalse();
        verify(configRepository).update(result, "REJECT");
    }

    @Test
    void updateWorkflowStatus_approveForm_deploysImmediately() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .status("PENDING")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        when(workflowService.transitionWorkflow(any(), any(), eq("APPROVE"))).thenReturn("wf-a");
        Config result = service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(), "APPROVE", requestInfo());
        assertThat(result.getStatus()).isEqualTo("DEPLOYED");
        assertThat(result.getIsActive()).isTrue();
    }

    @Test
    void updateWorkflowStatus_approveFirstTheme_deploysImmediately() {
        Config stored = pendingTheme(ID);
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        when(configRepository.isFirstConfig(ID)).thenReturn(true);
        when(workflowService.transitionWorkflow(any(), any(), eq("APPROVE"))).thenReturn("wf-a");
        Config result = service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(), "approve", requestInfo());
        assertThat(result.getStatus()).isEqualTo("DEPLOYED");
    }

    @Test
    void updateWorkflowStatus_invalidAction_throws() {
        Config stored = pendingTheme(ID);
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config config = Config.builder().id(ID).tenantId("pg").build();
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.updateWorkflowStatus(config, "HOLD", info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void updateWorkflowStatus_deployAsAdmin_deploysTheme() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .status("APPROVED")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config result = service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(),
                "DEPLOY",
                adminRequestInfo());
        assertThat(result.getStatus()).isEqualTo("DEPLOYED");
        verify(configRepository).deployConfig(stored);
    }

    @Test
    void updateWorkflowStatus_activateForm_setsActive() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .status("DEPLOYED")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config result = service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(),
                "ACTIVATE",
                adminRequestInfo());
        assertThat(result.getIsActive()).isTrue();
        verify(configRepository).setFormActive(stored, true);
    }

    @Test
    void updateWorkflowStatus_deactivateNonForm_throws() {
        Config stored = pendingTheme(ID);
        stored.setStatus("DEPLOYED");
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config config = Config.builder().id(ID).tenantId("pg").build();
        RequestInfo admin = adminRequestInfo();
        assertThatThrownBy(() -> service.updateWorkflowStatus(config, "DEACTIVATE", admin))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void updateWorkflowStatus_setDefault_notApproved_throws() {
        Config stored = pendingTheme(ID);
        stored.setStatus("PENDING");
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config config = Config.builder().id(ID).tenantId("pg").build();
        RequestInfo admin = adminRequestInfo();
        assertThatThrownBy(() -> service.updateWorkflowStatus(config, "SET_DEFAULT", admin))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void updateWorkflowStatus_setDefault_success() {
        Config stored = pendingTheme(ID);
        stored.setStatus("APPROVED");
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config result = service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(),
                "SET_DEFAULT",
                adminRequestInfo());
        assertThat(result.getStatus()).isEqualTo("DEPLOYED");
        verify(configRepository).setDefaultConfig(stored);
    }

    @Test
    void search_nullCriteria_throws() {
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.search(null, info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void search_invalidPaging_throws() {
        RequestInfo info = requestInfo();
        ConfigCriteria badOffset = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .offset(-1)
                .limit(10)
                .build();
        assertThatThrownBy(() -> service.search(badOffset, info))
                .isInstanceOf(CustomException.class);

        ConfigCriteria badLimit = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .offset(0)
                .limit(501)
                .build();
        assertThatThrownBy(() -> service.search(badLimit, info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void search_nonAdminUnpublishedStatus_throws() {
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .status("DRAFT")
                .offset(0)
                .limit(10)
                .build();
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.search(criteria, info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void create_overload_delegatesToPublish() {
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        Config created = service.create(formConfig("pg"), requestInfo());
        assertThat(created.getStatus()).isEqualTo("PENDING");
    }

    @Test
    void update_overload_delegatesToPublish() {
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        Config created = service.update(formConfig("pg"), requestInfo());
        assertThat(created.getStatus()).isEqualTo("PENDING");
    }

    @Test
    void create_normalizesEnvironment() {
        Config config = Config.builder()
                .tenantId("pg")
                .configType("FORM")
                .environment(" staging ")
                .build();
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        Config created = service.create(config, requestInfo(), "PUBLISH");
        assertThat(created.getEnvironment()).isEqualTo("STAGING");
    }

    @Test
    void initializeMetadata_preservesProvidedIdAndCreatedTime() {
        Config stored = draftForm(ID);
        Config request = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .createdTime(99L)
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config updated = service.update(request, requestInfo(), "DRAFT");
        assertThat(updated.getCreatedTime()).isEqualTo(1L);
    }

    @Test
    void updateWorkflowStatus_deactivateForm_deactivates() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .status("DEPLOYED")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config result = service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(),
                "DEACTIVATE",
                adminRequestInfo());
        assertThat(result.getIsActive()).isFalse();
        verify(configRepository).setFormActive(stored, false);
    }

    @Test
    void search_adminCanFilterByDraftStatus() {
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .status("DRAFT")
                .offset(0)
                .limit(10)
                .build();
        service.search(criteria, adminRequestInfo());
        verify(configRepository).search(org.mockito.ArgumentMatchers.argThat(c -> "DRAFT".equals(c.getStatus())));
    }

    @Test
    void actorId_nullRequestInfo_doesNotFailPrivilegedAction() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .status("DEPLOYED")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(),
                "ACTIVATE",
                adminRequestInfo());
        verify(configRepository).setFormActive(stored, true);
    }

    @Test
    void search_defaultsEnvironmentAndPaging() {
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .build();
        service.search(criteria, adminRequestInfo());
        verify(configRepository).search(org.mockito.ArgumentMatchers.argThat(c ->
                "PROD".equals(c.getEnvironment()) && c.getOffset() == 0 && c.getLimit() == 500));
    }

    private static Config formConfig(String tenantId) {
        return Config.builder().tenantId(tenantId).configType("FORM").build();
    }

    private static Config draftForm(String id) {
        return Config.builder()
                .id(id)
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .businessService("CONFIG")
                .module("MDMS")
                .status("DRAFT")
                .createdBy("c")
                .createdTime(1L)
                .build();
    }

    private static Config pendingTheme(String id) {
        return Config.builder()
                .id(id)
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .environment("PROD")
                .status("PENDING")
                .build();
    }

    private static RequestInfo requestInfo() {
        return RequestInfo.builder()
                .userInfo(User.builder().uuid("user").build())
                .build();
    }

    private static RequestInfo adminRequestInfo() {
        return RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("admin")
                        .roles(List.of(Role.builder().code("CONFIG_ADMIN").build()))
                        .build())
                .build();
    }
}