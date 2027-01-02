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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Covers configuration lifecycle, workflow authorization, and search filtering. */
@ExtendWith(MockitoExtension.class)
class ConfigServiceImplTest {

    private static final String THEME_ID = "11111111-1111-4111-8111-111111111111";
    private static final String DRAFT_ID = "22222222-2222-4222-8222-222222222222";
    private static final String TENANT_ID = "pg";
    private static final String TENANT_ID_CITY = "pg.citya";
    private static final String ALLOWED_ORIGIN_STAGING = "https://niuatt.niua.in";
    private static final String ALLOWED_ORIGIN_LOCAL = "http://localhost";
    private static final String ALLOWED_ORIGINS_BOTH = ALLOWED_ORIGIN_LOCAL + "," + ALLOWED_ORIGIN_STAGING;
    private static final String REQUEST_ORIGIN_LOCAL = "http://localhost:3001";
    private static final String REQUEST_ORIGIN_STAGING = "https://niuatt.niua.in";
    private static final String REQUEST_ORIGIN_STAGING_PATH = "https://niuatt.niua.in/upyog-ui/employee";
    private static final String REQUEST_ORIGIN_PRODUCTION = "https://production.niua.in";
    private static final String REQUEST_ORIGIN_EMPLOYEE = "https://niuatt.niua.in/upyog-ui/employee";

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
        lenient().when(configAuthService.authenticate(anyString())).thenAnswer(invocation -> {
            String token = invocation.getArgument(0);
            if ("token-admin".equals(token)) {
                return adminRequestInfo().getUserInfo();
            }
            if (token.startsWith("token-")) {
                return User.builder().uuid(token.substring(6)).build();
            }
            return null;
        });
    }

    /** Verifies the first theme receives defaults and is staged for workflow approval. */
    @Test
    void create_firstThemeForTenant_setsSystemDefaultAndPersists() {
        stubWorkflowDefaults();
        Config input = Config.builder()
                .tenantId(TENANT_ID_CITY)
                .configType("THEME")
                .themeType("LOGIN")
                .build();
        when(configRepository.existsConfig(TENANT_ID_CITY, "THEME", "PROD", "LOGIN")).thenReturn(false);
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf-1");

        Config created = service.create(input, RequestInfo.builder().build());

        assertThat(created.getThemeName()).isEqualTo("System Default");
        assertThat(created.getStatus()).isEqualTo("PENDING");
        assertThat(created.getIsActive()).isFalse();
        assertThat(created.getId()).isNotBlank();
        assertThat(created.getWorkflowId()).isEqualTo("wf-1");
        assertThat(created.getBusinessService()).isEqualTo("CONFIG");
        assertThat(created.getModule()).isEqualTo("MDMS");
        verify(configRepository).createStaging(created);
    }

    /** Verifies duplicate theme names are rejected. */
    @Test
    void create_duplicateThemeName_throwsCustomException() {
        stubWorkflowDefaults();
        Config input = Config.builder()
                .tenantId(TENANT_ID_CITY)
                .configType("THEME")
                .themeType("LOGIN")
                .themeName("City Theme")
                .build();
        when(configRepository.existsConfig(TENANT_ID_CITY, "THEME", "PROD", "LOGIN")).thenReturn(true);
        when(configRepository.existsConfigName(TENANT_ID_CITY, "THEME", "PROD", "LOGIN", "City Theme"))
                .thenReturn(true);

        assertThatThrownBy(() -> service.create(input, RequestInfo.builder().build()))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("Theme name already exists");
    }

    /** Verifies non-draft configurations cannot be edited or sent to workflow. */
    @Test
    void update_nonDraftRecordIsRejectedBeforeWorkflow() {
        Config request = Config.builder()
                .id(THEME_ID)
                .tenantId(TENANT_ID_CITY)
                .configType("THEME")
                .themeType("LOGIN")
                .themeName("City Theme")
                .build();
        when(configRepository.findByIdAndTenantId(THEME_ID, TENANT_ID_CITY))
                .thenReturn(Config.builder()
                        .id(THEME_ID)
                        .tenantId(TENANT_ID_CITY)
                        .configType("THEME")
                        .themeType("LOGIN")
                        .environment("PROD")
                        .status("PENDING")
                        .build());

        assertThatThrownBy(() -> service.update(request, RequestInfo.builder().build()))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("Only a DRAFT or APPROVED configuration can be updated");
        verify(workflowService, never()).createWorkflow(any(), any());
    }

    /** Verifies draft edits retain creator metadata and start the requested workflow. */
    @Test
    void update_existingDraftChecksScopeBeforeStartingWorkflow() {
        Config stored = Config.builder()
                .id(DRAFT_ID)
                .tenantId(TENANT_ID_CITY)
                .configType("FORM")
                .environment("PROD")
                .businessService("CONFIG")
                .module("MDMS")
                .status("DRAFT")
                .createdBy("creator")
                .createdTime(1L)
                .build();
        Config request = Config.builder()
                .id(DRAFT_ID)
                .tenantId(TENANT_ID_CITY)
                .configType("FORM")
                .build();
        when(configRepository.findByIdAndTenantId(DRAFT_ID, TENANT_ID_CITY)).thenReturn(stored);
        when(workflowService.createWorkflow(any(), any())).thenReturn("wf-2");

        Config updated = service.update(request, RequestInfo.builder().build(), "PUBLISH");

        assertThat(updated.getStatus()).isEqualTo("PENDING");
        assertThat(updated.getCreatedBy()).isEqualTo("creator");
        assertThat(updated.getCreatedTime()).isEqualTo(1L);
        verify(workflowService).createWorkflow(org.mockito.ArgumentMatchers.same(updated), any());
        verify(configRepository).updateDraft(updated);
    }

    /** Verifies workflow transitions use persisted configuration fields, not client values. */
    @Test
    void updateWorkflowStatus_usesStoredConfigInsteadOfRequestFields() {
        Config stored = Config.builder()
                .id(THEME_ID)
                .tenantId(TENANT_ID_CITY)
                .configType("THEME")
                .themeType("LOGIN")
                .environment("PROD")
                .businessService("THEME_CONFIG")
                .module("MDMS")
                .status("PENDING")
                .build();
        Config request = Config.builder()
                .id(THEME_ID)
                .tenantId(TENANT_ID_CITY)
                .configType("FORM")
                .themeType("SPOOFED")
                .environment("STAGING")
                .businessService("OTHER")
                .module("OTHER")
                .build();
        when(configRepository.findByIdAndTenantId(THEME_ID, TENANT_ID_CITY)).thenReturn(stored);
        when(workflowService.transitionWorkflow(any(), any(), any())).thenReturn("wf-3");

        Config result = service.updateWorkflowStatus(request, "APPROVE", RequestInfo.builder().build());

        ArgumentCaptor<Config> configCaptor = ArgumentCaptor.forClass(Config.class);
        verify(workflowService).transitionWorkflow(configCaptor.capture(), any(), org.mockito.ArgumentMatchers.eq("APPROVE"));
        assertThat(configCaptor.getValue().getConfigType()).isEqualTo("THEME");
        assertThat(configCaptor.getValue().getThemeType()).isEqualTo("LOGIN");
        assertThat(configCaptor.getValue().getEnvironment()).isEqualTo("PROD");
        assertThat(configCaptor.getValue().getBusinessService()).isEqualTo("THEME_CONFIG");
        assertThat(result.getStatus()).isEqualTo("APPROVED");
        verify(configRepository).update(result, "APPROVE");
    }

    /** Verifies workflow actions are rejected unless the configuration is pending. */
    @Test
    void updateWorkflowStatus_rejectsNonPendingWorkflowActions() {
        when(configRepository.findByIdAndTenantId(THEME_ID, TENANT_ID_CITY))
                .thenReturn(Config.builder()
                        .id(THEME_ID)
                        .tenantId(TENANT_ID_CITY)
                        .configType("THEME")
                        .status("APPROVED")
                        .build());

        assertThatThrownBy(() -> service.updateWorkflowStatus(
                Config.builder().id(THEME_ID).tenantId(TENANT_ID_CITY).build(),
                "REJECT",
                RequestInfo.builder().build()))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("Only a PENDING configuration");
        verify(workflowService, never()).transitionWorkflow(any(), any(), any());
    }

    /** Verifies deployment is restricted to users with the configuration-admin role. */
    @Test
    void updateWorkflowStatus_requiresConfigAdminForDeployment() {
        when(configRepository.findByIdAndTenantId(THEME_ID, TENANT_ID_CITY))
                .thenReturn(Config.builder()
                        .id(THEME_ID)
                        .tenantId(TENANT_ID_CITY)
                        .configType("THEME")
                        .status("APPROVED")
                        .build());

        assertThatThrownBy(() -> service.updateWorkflowStatus(
                Config.builder().id(THEME_ID).tenantId(TENANT_ID_CITY).build(),
                "DEPLOY",
                RequestInfo.builder().build()))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("CONFIG_ADMIN");
        verify(configRepository, never()).deployConfig(any());
    }

    /** Verifies non-admin searches are restricted to deployed configurations. */
    @Test
    void search_appliesDeployedOnlyFilterForNonAdmins() {
        service.search(ConfigCriteria.builder().id(null).tenantId(TENANT_ID_CITY).configType("FORM").environment("PROD").themeType(null).businessService("CONFIG").module("MDMS").status(null).isActive(false).offset(0).limit(25).build(), RequestInfo.builder().build());

        verify(configRepository).search(ConfigCriteria.builder().id(null).tenantId(TENANT_ID_CITY).configType("FORM").environment("PROD").themeType(null).businessService("CONFIG").module("MDMS").status("DEPLOYED").isActive(false).offset(0).limit(25).build());
    }

    /** Verifies configuration administrators can search across all statuses. */
    @Test
    void search_allowsConfigAdminToSearchAllStatuses() {
        service.search(ConfigCriteria.builder().id(null).tenantId(TENANT_ID_CITY).configType("FORM").environment("PROD").themeType(null).businessService(null).module(null).status(null).isActive(null).offset(0).limit(25).build(), adminRequestInfo());

        verify(configRepository).search(ConfigCriteria.builder().id(null).tenantId(TENANT_ID_CITY).configType("FORM").environment("PROD").themeType(null).businessService(null).module(null).status(null).isActive(null).offset(0).limit(25).build());
    }

    /** Verifies admins can list unpublished records across environments without an exact identifier. */
    @Test
    void search_adminCanListPendingWithoutAnId() {
        service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("pending").isActive(null).offset(0).limit(25).build(), adminRequestInfo());

        verify(configRepository).search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build());
    }

    @Test
    void search_approvedRequiresAdminRole() {
        assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("approved").isActive(null).offset(0).limit(25).build(), userRequestInfo("caller"), null))
                .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
    }

    @Test
    void search_approvedIsAccessibleToAdmin() {
        service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment("uat").themeType("EMPLOYEE").businessService(null).module(null).status("APPROVED").isActive(null).offset(0).limit(25).build(), adminRequestInfo(), null);

        verify(configRepository).search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment("UAT").themeType("EMPLOYEE").businessService(null).module(null).status("APPROVED").isActive(null).offset(0).limit(25).build());
    }

    @Test
    void search_draftListsOnlyCreatorAcrossEnvironmentsWithoutAnId() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost");
        Config draft = Config.builder().id(THEME_ID).createdBy("caller").environment("UAT").status("DRAFT").build();
        when(configRepository.search(ConfigCriteria.builder().tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("DRAFT").isActive(null).offset(0).limit(25).creator("caller").build()))
                .thenReturn(List.of(draft));

        assertThat(service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("draft").isActive(null).offset(0).limit(25).build(), userRequestInfo("caller"), "http://localhost:3001")).containsExactly(draft);
        verify(configRepository, never()).search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("DRAFT").isActive(null).offset(0).limit(25).build());
    }

    @Test
    void search_draftCanFilterEnvironmentOrFindExactIdAcrossEnvironments() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost");
        service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment("uat").themeType("EMPLOYEE").businessService(null).module(null).status("DRAFT").isActive(null).offset(0).limit(25).build(), userRequestInfo("caller"), "http://localhost:3001");
        service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment("PROD").themeType("EMPLOYEE").businessService(null).module(null).status("DRAFT").isActive(null).offset(0).limit(25).build(), userRequestInfo("caller"), "http://localhost:3001");

        verify(configRepository).search(ConfigCriteria.builder().tenantId("pg").configType("THEME").environment("UAT").themeType("EMPLOYEE").businessService(null).module(null).status("DRAFT").isActive(null).offset(0).limit(25).creator("caller").build());
        verify(configRepository).search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment("PROD").themeType("EMPLOYEE").businessService(null).module(null).status("DRAFT").isActive(null).offset(0).limit(25).build());
    }

    @Test
    void search_adminCanListDraftsFromAllCreators() {
        service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("DRAFT").isActive(null).offset(0).limit(25).build(), adminRequestInfo());

        verify(configRepository).search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("DRAFT").isActive(null).offset(0).limit(25).build());
        verify(configRepository, never()).search(argThat(c -> c.getCreator() != null));
    }

    @Test
    void search_previewCanReadPendingThemeByIdWithoutAnOwnerRestriction() {
        when(configRepository.findByIdAndTenantId(THEME_ID, "pg"))
                .thenReturn(Config.builder().id(THEME_ID).status("PENDING").build());
        when(configRepository.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build()))
                .thenReturn(List.of(Config.builder().id(THEME_ID).status("PENDING").build()));

        // id only — status resolved from DB, no token needed.
        assertThat(service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status(null).isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build(), null))
                .extracting(Config::getStatus).containsOnly("PENDING");

        // id + status both given — no token needed.
        when(configRepository.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build()))
                .thenReturn(List.of(Config.builder().id(THEME_ID).status("PENDING").build()));
        assertThat(service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build(), null))
                .extracting(Config::getStatus).containsOnly("PENDING");
    }

    /** Verifies an explicit pending ID can be requested by anyone when id is given. */
    @Test
    void search_previewAllowsExplicitPendingForNonCreatorById() {
        when(configRepository.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build()))
                .thenReturn(List.of(Config.builder().id(THEME_ID).createdBy("other").status("PENDING").build()));

        // id + status given — no token needed.
        List<Config> results = service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("pending").isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build(), null);
        assertThat(results).extracting(Config::getCreatedBy).containsExactly("other");
    }

    /** Verifies ownerless legacy records are available by exact ID without auth. */
    @Test
    void search_previewAllowsLegacyPendingIdWithoutOwnership() {
        when(configRepository.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("CITIZEN").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build()))
                .thenReturn(List.of(Config.builder().id(THEME_ID).createdBy("").lastModifiedBy("")
                        .status("PENDING").build()));

        // id + status — no token needed.
        assertThat(service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("CITIZEN").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build(), null)).hasSize(1);
    }

    /** Verifies an exact ID is not limited by the creator or last modifier. */
    @Test
    void search_previewByExactIdDoesNotRequireMatchingLastModifier() {
        when(configRepository.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("CITIZEN").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build()))
                .thenReturn(List.of(Config.builder().id(THEME_ID).lastModifiedBy("other").status("PENDING").build(),
                        Config.builder().id(THEME_ID).createdBy("other").status("PENDING").build()));

        // id + status — no token needed.
        assertThat(service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("CITIZEN").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build(), null)).hasSize(2);
    }

    /** Verifies pending listings include all creators across environments when no ID is supplied. */
    @Test
    void search_previewListsAllPendingThemesWithoutAnId() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");
        Config own = Config.builder().id(THEME_ID).createdBy("creator").status("PENDING").build();
        Config other = Config.builder().id(DRAFT_ID).createdBy("other").environment("UAT").status("PENDING").build();
        when(configRepository.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(5).limit(25).build()))
                .thenReturn(List.of(own, other));

        assertThat(service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("pending").isActive(null).offset(5).limit(25).build(), userRequestInfo("creator"), "https://niuatt.niua.in")).containsExactly(own, other);
        verify(configRepository, never()).search(argThat(c -> c.getCreator() != null));
    }

    @Test
    void search_validTokenAllowsPreviewWithoutBrowserOriginHeader() {
        when(configRepository.findByIdAndTenantId(THEME_ID, "pg"))
                .thenReturn(Config.builder().id(THEME_ID).status("PENDING").build());
        Config pending = Config.builder().id(THEME_ID).status("PENDING").build();
        when(configRepository.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment("PROD").themeType("CITIZEN").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build()))
                .thenReturn(List.of(pending));

        // No token, no origin — id-based search, API is whitelisted.
        assertThat(service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment("PROD").themeType("CITIZEN").businessService(null).module(null).status(null).isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build(), null)).containsExactly(pending);
    }

    @Test
    void search_pendingCanStillFilterAnExplicitEnvironment() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost");
        service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment("uat").themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), userRequestInfo("caller"), "http://localhost:3001");

        verify(configRepository).search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment("UAT").themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build());
    }

    /** Verifies non-admin previews without id still reject disallowed origins and missing authentication. */
    @Test
    void search_previewRejectsOtherHostsAndMissingAuthentication() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");

        // No id — status=PENDING without id still requires auth.
        assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), userRequestInfo("creator"), "https://production.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
        assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build(), "https://niuatt.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("A valid login is required");
    }

    @Test
    void search_rejectsForgedUserInfoAndInvalidToken() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");
        RequestInfo forged = RequestInfo.builder().userInfo(adminRequestInfo().getUserInfo()).build();
        RequestInfo invalid = RequestInfo.builder().authToken("invalid").userInfo(adminRequestInfo().getUserInfo()).build();

        // No id — status=PENDING without id still requires valid token.
        assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), forged, "https://niuatt.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("A valid login is required");
        assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), invalid, "https://niuatt.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("A valid login is required");
    }

    /**
     * Verifies that a DEPLOYED id from a disallowed origin is returned publicly without auth.
     */
    @Test
    void search_deployedIdRemainsPublicWhenOriginIsDisallowed() {
        when(configRepository.findByIdAndTenantId(THEME_ID, "pg"))
                .thenReturn(Config.builder().id(THEME_ID).status("DEPLOYED").build());

        service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status(null).isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build(), "https://production.niua.in");

        verify(configRepository).search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("DEPLOYED").isActive(null).offset(0).limit(25).build());
    }

    @Test
    void search_doesNotTrustAdminRoleFromBodyWhenTokenIsOrdinary() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");
        RequestInfo forged = RequestInfo.builder().authToken("token-creator")
                .userInfo(adminRequestInfo().getUserInfo()).build();

        // No id — status=PENDING without id still checks token role.
        assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), forged, "https://production.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
    }

    /** Verifies invalid IDs are rejected and explicit published IDs need no origin. */
    @Test
    void search_rejectsInvalidIdAndAllowsPublishedIdWithoutOrigin() {
        assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id("invalid").tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status(null).isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build()))
                .isInstanceOf(CustomException.class).hasMessageContaining("must be a UUID");

        service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("DEPLOYED").isActive(true).offset(0).limit(25).build(), RequestInfo.builder().build());

        verify(configRepository).search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("DEPLOYED").isActive(true).offset(0).limit(25).build());
    }

    /** Verifies an active published ID can be requested from any origin. */
    @Test
    void search_publishedActiveIdIsAvailableFromAnyOriginWithoutStatus() {
        when(configRepository.findByIdAndTenantId(THEME_ID, "pg"))
                .thenReturn(Config.builder().id(THEME_ID).status("DEPLOYED").build());

        service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status(null).isActive(true).offset(0).limit(25).build(), RequestInfo.builder().build(), "https://production.niua.in");

        verify(configRepository).search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("DEPLOYED").isActive(true).offset(0).limit(25).build());
    }

    @Test
    void search_activeThemeWithoutIdOrEnvironmentDefaultsToProd() {
        service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("CITIZEN").businessService(null).module(null).status(null).isActive(true).offset(0).limit(25).build(), RequestInfo.builder().build(), "https://niuatt.niua.in");

        verify(configRepository).search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment("PROD").themeType("CITIZEN").businessService(null).module(null).status("DEPLOYED").isActive(true).offset(0).limit(25).build());
    }

    @Test
    void search_activeThemeHonorsExplicitEnvironmentWithoutId() {
        service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment("uat").themeType("CITIZEN").businessService(null).module(null).status(null).isActive(true).offset(0).limit(25).build(), RequestInfo.builder().build(), "https://niuatt.niua.in");

        verify(configRepository).search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment("UAT").themeType("CITIZEN").businessService(null).module(null).status("DEPLOYED").isActive(true).offset(0).limit(25).build());
    }

    /** Verifies an ID without status or origin resolves status from DB and returns it publicly if DEPLOYED. */
    @Test
    void search_publishedIdWithoutStatusOrOriginRemainsVisible() {
        when(configRepository.findByIdAndTenantId(THEME_ID, "pg"))
                .thenReturn(Config.builder().id(THEME_ID).status("DEPLOYED").build());

        service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status(null).isActive(null).offset(0).limit(25).build(), RequestInfo.builder().build());

        verify(configRepository).search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("DEPLOYED").isActive(null).offset(0).limit(25).build());
    }

    @Test
    void search_exactIdHonorsExplicitEnvironmentAndSearchesAllWhenOmitted() {
        service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment("PROD").themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), adminRequestInfo());
        service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment("UAT").themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), adminRequestInfo());
        service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), adminRequestInfo());

        verify(configRepository).search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment("PROD").themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build());
        verify(configRepository).search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment("UAT").themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build());
        verify(configRepository).search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build());
    }

    /** Verifies configured external origins rules apply only when no id is given. */
    @Test
    void search_previewOnlyAcceptsConfiguredOriginsNotPathsOrDifferentPorts() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in/employee,https://niuatt.niua.in:8443");

        // No id — origin rules apply.
        assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), userRequestInfo("creator"), "https://niuatt.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
        service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), userRequestInfo("creator"), "https://niuatt.niua.in:8443/upyog-ui/employee");
        verify(configRepository).search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build());
    }

    /** Verifies admins may search a pending ID without an allowlisted origin. */
    @Test
    void search_adminCanReadPendingIdFromAnUnlistedOrigin() {
        service.search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), adminRequestInfo(), "http://localhost:9000");

        verify(configRepository).search(ConfigCriteria.builder().id(THEME_ID).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build());
    }

    /** Verifies loopback origins accept arbitrary HTTP(S) ports when no id is given. */
    @Test
    void search_creatorCanReadPendingIdFromLocalMdmsOrigin() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost");
        Config pending = Config.builder().id(THEME_ID).createdBy("creator").status("PENDING").build();
        when(configRepository.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build()))
                .thenReturn(List.of(pending));

        // No id — origin + token required.
        assertThat(service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), userRequestInfo("creator"), "http://localhost:3001")).hasSize(1);
        assertThat(service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), userRequestInfo("creator"), "http://127.0.0.1:3001")).hasSize(1);
        assertThat(service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), userRequestInfo("creator"), "http://localhost:9000")).hasSize(1);
    }

    /** Verifies lookalike hosts and non-default external ports are rejected when no id is given. */
    @Test
    void search_previewRejectsLookalikeHostsAndNonDefaultExternalPorts() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost,https://niuatt.niua.in");

        for (String origin : List.of("http://localhost.example.com:3001", "https://niuatt.niua.in.evil.example",
                "https://niuatt.niua.in:8443", "http://niuatt.niua.in", "http://localhost:99999",
                "http://localhost:not-a-port")) {
            assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), userRequestInfo("creator"), origin))
                    .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
        }
    }

    /** Verifies an invalid non-HTTP configured origin cannot enable previews when no id is given. */
    @Test
    void search_previewRejectsNonHttpConfiguredOrigins() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("ftp://localhost");

        assertThatThrownBy(() -> service.search(ConfigCriteria.builder().id(null).tenantId("pg").configType("THEME").environment(null).themeType("EMPLOYEE").businessService(null).module(null).status("PENDING").isActive(null).offset(0).limit(25).build(), userRequestInfo("creator"), "http://localhost:3001"))
                .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
    }

    private static RequestInfo userRequestInfo(String id) {
        return RequestInfo.builder().authToken("token-" + id).userInfo(User.builder().uuid(id).build()).build();
    }

    private static RequestInfo adminRequestInfo() {
        return RequestInfo.builder()
                .authToken("token-admin")
                .userInfo(User.builder()
                        .uuid("admin")
                        .roles(List.of(Role.builder().code("CONFIG_ADMIN").build()))
                        .build())
                .build();
    }

    private void stubWorkflowDefaults() {
        when(applicationConfig.getConfigBusinessService()).thenReturn("CONFIG");
        when(applicationConfig.getConfigWorkflowModule()).thenReturn("MDMS");
    }
}
