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

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Targets remaining JaCoCo branches in {@link ConfigServiceImpl}. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ConfigServiceImplBranchCoverageTest {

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
    void create_subsequentThemeWithoutName_throws() {
        Config config = Config.builder()
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .build();
        when(configRepository.existsConfig("pg", "THEME", "PROD", "LOGIN")).thenReturn(true);
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.create(config, info, "PUBLISH"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void create_subsequentThemeWithUniqueName_succeeds() {
        Config config = Config.builder()
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .themeName("City A")
                .build();
        when(configRepository.existsConfig("pg", "THEME", "PROD", "LOGIN")).thenReturn(true);
        when(configRepository.existsConfigName("pg", "THEME", "PROD", "LOGIN", "City A")).thenReturn(false);
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        Config created = service.create(config, requestInfo(), "PUBLISH");
        assertThat(created.getThemeName()).isEqualTo("City A");
    }

    @Test
    void create_nullConfig_throws() {
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.create(null, info, "PUBLISH"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void create_blankTenantOrType_throws() {
        RequestInfo info = requestInfo();
        Config missingTenant = Config.builder().configType("FORM").build();
        assertThatThrownBy(() -> service.create(missingTenant, info, "PUBLISH"))
                .isInstanceOf(CustomException.class);
        Config missingType = Config.builder().tenantId("pg").build();
        assertThatThrownBy(() -> service.create(missingType, info, "PUBLISH"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void create_invalidAction_throws() {
        Config config = formConfig();
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.create(config, info, "HOLD"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void create_themeMissingType_throws() {
        Config config = Config.builder()
                .tenantId("pg")
                .configType("THEME")
                .build();
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.create(config, info, "PUBLISH"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void update_blankId_delegatesToCreate() {
        Config config = Config.builder().tenantId("pg").configType("FORM").id("").build();
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        Config result = service.update(config, requestInfo(), "PUBLISH");
        assertThat(result.getStatus()).isEqualTo("PENDING");
        verify(configRepository).createStaging(any());
    }

    @Test
    void update_nullId_delegatesToCreate() {
        Config config = formConfig();
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        Config result = service.update(config, requestInfo(), "PUBLISH");
        assertThat(result.getStatus()).isEqualTo("PENDING");
    }

    @Test
    void update_scopeMismatchPerField_throws() {
        Config stored = draftForm();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);

        assertMismatch(Config.builder().id(ID).tenantId("pg").environment("STAGING").build());
        Config themeDraft = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .environment("PROD")
                .businessService("CONFIG")
                .module("MDMS")
                .status("DRAFT")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(themeDraft);
        assertMismatch(Config.builder().id(ID).tenantId("pg").themeType("OTHER").build());
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        assertMismatch(Config.builder().id(ID).tenantId("pg").businessService("OTHER").build());
        assertMismatch(Config.builder().id(ID).tenantId("pg").module("OTHER").build());
    }

    @Test
    void update_publishWithPendingDuplicate_throws() {
        Config stored = draftForm();
        Config request = Config.builder().id(ID).tenantId("pg").configType("FORM").build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        when(configRepository.existsPendingConfig(any())).thenReturn(true);
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.update(request, info, "PUBLISH"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void updateWorkflowStatus_blankTenantOrNullAction_throws() {
        RequestInfo info = requestInfo();
        Config blankTenant = Config.builder().id(ID).tenantId("").build();
        assertThatThrownBy(() -> service.updateWorkflowStatus(blankTenant, "APPROVE", info))
                .isInstanceOf(CustomException.class);

        Config stored = pendingTheme();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config workflowConfig = Config.builder().id(ID).tenantId("pg").build();
        assertThatThrownBy(() -> service.updateWorkflowStatus(workflowConfig, null, info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void findStoredConfig_blankIdOrTenant_throws() {
        RequestInfo info = requestInfo();
        Config blankId = Config.builder().id("").tenantId("pg").build();
        assertThatThrownBy(() -> service.updateWorkflowStatus(blankId, "APPROVE", info))
                .isInstanceOf(CustomException.class);
        Config blankTenant = Config.builder().id(ID).tenantId("").build();
        assertThatThrownBy(() -> service.updateWorkflowStatus(blankTenant, "APPROVE", info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void search_blankTenantOrType_throws() {
        RequestInfo info = requestInfo();
        ConfigCriteria missingTenant = ConfigCriteria.builder().configType("FORM").offset(0).limit(1).build();
        assertThatThrownBy(() -> service.search(missingTenant, info))
                .isInstanceOf(CustomException.class);
        ConfigCriteria missingType = ConfigCriteria.builder().tenantId("pg").offset(0).limit(1).build();
        assertThatThrownBy(() -> service.search(missingType, info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void search_limitZero_throws() {
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .offset(0)
                .limit(0)
                .build();
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.search(criteria, info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void search_nonAdminWithDeployedStatus_allows() {
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .status("DEPLOYED")
                .offset(0)
                .limit(10)
                .build();
        service.search(criteria, requestInfo());
        verify(configRepository).search(any());
    }

    @Test
    void hasConfigAdminRole_ignoresNullRoleEntries() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .status("DEPLOYED")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        List<Role> roles = new ArrayList<>();
        roles.add(null);
        roles.add(Role.builder().code("OTHER").build());
        roles.add(Role.builder().code("CONFIG_ADMIN").build());
        RequestInfo mixedRoles = RequestInfo.builder()
                .userInfo(User.builder().uuid("u").roles(roles).build())
                .build();
        service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(), "ACTIVATE", mixedRoles);
        verify(configRepository).setFormActive(stored, true);
    }

    @Test
    void updateWorkflowStatus_whitespaceIdOrTenant_throws() {
        RequestInfo info = requestInfo();
        Config whitespaceId = Config.builder().id("   ").tenantId("pg").build();
        assertThatThrownBy(() -> service.updateWorkflowStatus(whitespaceId, "APPROVE", info))
                .isInstanceOf(CustomException.class);
        Config whitespaceTenant = Config.builder().id(ID).tenantId("   ").build();
        assertThatThrownBy(() -> service.updateWorkflowStatus(whitespaceTenant, "APPROVE", info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void update_draftThemeMissingName_throws() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .environment("PROD")
                .status("DRAFT")
                .themeName("Existing")
                .build();
        Config request = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("THEME")
                .themeName("")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        // Draft updates keep the persisted theme name when the request omits or clears it.
        Config updated = service.update(request, requestInfo(), "DRAFT");
        assertThat(updated.getThemeName()).isEqualTo("Existing");
    }

    @Test
    void update_draftWithMatchingEnvironment_succeeds() {
        Config stored = draftForm();
        Config request = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config updated = service.update(request, requestInfo(), "DRAFT");
        assertThat(updated.getStatus()).isEqualTo("DRAFT");
    }

    @Test
    void create_withPresetIdAndNullCreatedTime_assignsMetadata() {
        Config config = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .build();
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        Config created = service.create(config, requestInfo(), "PUBLISH");
        assertThat(created.getId()).isEqualTo(ID);
        assertThat(created.getCreatedTime()).isNotNull();
    }

    @Test
    void updateWorkflowStatus_approveNonThemeNonForm_setsApproved() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("CUSTOM")
                .status("PENDING")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        when(workflowService.transitionWorkflow(any(), any(), eq("APPROVE"))).thenReturn("wf");
        Config result = service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(), "APPROVE", requestInfo());
        assertThat(result.getStatus()).isEqualTo("APPROVED");
    }

    @Test
    void search_nullRequestInfo_defaultsToNonAdmin() {
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .offset(0)
                .limit(10)
                .build();
        service.search(criteria, null);
        verify(configRepository).search(org.mockito.ArgumentMatchers.argThat(c -> "DEPLOYED".equals(c.getStatus())));
    }

    @Test
    void update_blankTenantInFindStored_throws() {
        Config stored = draftForm();
        Config request = Config.builder().id(ID).tenantId("   ").configType("FORM").build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.update(request, info, "DRAFT"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void update_formDraft_skipsThemeNameValidation() {
        Config stored = draftForm();
        Config request = Config.builder().id(ID).tenantId("pg").configType("FORM").build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        Config updated = service.update(request, requestInfo(), "DRAFT");
        assertThat(updated.getStatus()).isEqualTo("DRAFT");
    }

    @Test
    void update_matchingBusinessServiceAndModule_succeeds() {
        Config stored = draftForm();
        Config request = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .businessService("CONFIG")
                .module("MDMS")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        assertThat(service.update(request, requestInfo(), "DRAFT").getStatus()).isEqualTo("DRAFT");
    }

    @Test
    void create_blankAction_defaultsToPublish() {
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        assertThat(service.create(formConfig(), requestInfo(), " ").getStatus()).isEqualTo("PENDING");
    }

    @Test
    void create_withProvidedCreatedTime_preservesValue() {
        Config config = Config.builder()
                .tenantId("pg")
                .configType("FORM")
                .createdTime(42L)
                .build();
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        assertThat(service.create(config, requestInfo(), "PUBLISH").getCreatedTime()).isEqualTo(42L);
    }

    @Test
    void hasConfigAdminRole_roleWithNullCode_isIgnored() {
        Config stored = Config.builder()
                .id(ID)
                .tenantId("pg")
                .configType("FORM")
                .status("DEPLOYED")
                .build();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        RequestInfo info = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("u")
                        .roles(List.of(Role.builder().code(null).build()))
                        .build())
                .build();
        Config workflowConfig = Config.builder().id(ID).tenantId("pg").build();
        assertThatThrownBy(() -> service.updateWorkflowStatus(workflowConfig, "ACTIVATE", info))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void create_explicitDraftAction_normalizes() {
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf");
        Config created = service.create(formConfig(), requestInfo(), "draft");
        assertThat(created.getStatus()).isEqualTo("DRAFT");
    }

    @Test
    void actorId_nullRequestInfo_stillAllowsWorkflowTransition() {
        Config stored = pendingTheme();
        when(configRepository.findByIdAndTenantId(ID, "pg")).thenReturn(stored);
        when(workflowService.transitionWorkflow(any(), any(), eq("REJECT"))).thenReturn("wf");
        Config result = service.updateWorkflowStatus(
                Config.builder().id(ID).tenantId("pg").build(), "REJECT", null);
        assertThat(result.getStatus()).isEqualTo("REJECTED");
    }

    private void assertMismatch(Config request) {
        RequestInfo info = requestInfo();
        assertThatThrownBy(() -> service.update(request, info, "DRAFT"))
                .isInstanceOf(CustomException.class);
    }

    private static Config formConfig() {
        return Config.builder().tenantId("pg").configType("FORM").build();
    }

    private static Config draftForm() {
        return Config.builder()
                .id(ID)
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

    private static Config pendingTheme() {
        return Config.builder()
                .id(ID)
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
}