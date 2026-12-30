package org.egov.infra.mdms.service.impl;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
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
        service.search(
                null, TENANT_ID_CITY, "FORM", "PROD", null, "CONFIG", "MDMS",
                null, false, 0, 25, RequestInfo.builder().build());

        verify(configRepository).search(
                null, TENANT_ID_CITY, "FORM", "PROD", null, "CONFIG", "MDMS",
                "DEPLOYED", false, 0, 25);
    }

    /** Verifies configuration administrators can search across all statuses. */
    @Test
    void search_allowsConfigAdminToSearchAllStatuses() {
        service.search(
                null, TENANT_ID_CITY, "FORM", "PROD", null, null, null,
                null, null, 0, 25, adminRequestInfo());

        verify(configRepository).search(
                null, TENANT_ID_CITY, "FORM", "PROD", null, null, null,
                null, null, 0, 25);
    }

    /** Verifies admins can list unpublished records across environments without an exact identifier. */
    @Test
    void search_adminCanListPendingWithoutAnId() {
        service.search(null, "pg", "THEME", null, "EMPLOYEE", null, null, "pending", null, 0, 25, adminRequestInfo());

        verify(configRepository).search(null, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING", null, 0, 25);
    }

    @Test
    void search_approvedRequiresAdminRole() {
        assertThatThrownBy(() -> service.search(null, "pg", "THEME", null, "EMPLOYEE", null, null, "approved",
                null, 0, 25, userRequestInfo("caller"), null))
                .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
    }

    @Test
    void search_approvedIsAccessibleToAdmin() {
        service.search(null, "pg", "THEME", "uat", "EMPLOYEE", null, null, "APPROVED", null,
                0, 25, adminRequestInfo(), null);

        verify(configRepository).search(null, "pg", "THEME", "UAT", "EMPLOYEE", null, null, "APPROVED", null, 0, 25);
    }

    @Test
    void search_draftListsOnlyCreatorAcrossEnvironmentsWithoutAnId() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost");
        Config draft = Config.builder().id(THEME_ID).createdBy("caller").environment("UAT").status("DRAFT").build();
        when(configRepository.searchByCreator("pg", "THEME", null, "EMPLOYEE", null, null, "DRAFT", null, 0, 25, "caller"))
                .thenReturn(List.of(draft));

        assertThat(service.search(null, "pg", "THEME", null, "EMPLOYEE", null, null, "draft", null,
                0, 25, userRequestInfo("caller"), "http://localhost:3001")).containsExactly(draft);
        verify(configRepository, never()).search(null, "pg", "THEME", null, "EMPLOYEE", null, null, "DRAFT", null, 0, 25);
    }

    @Test
    void search_draftCanFilterEnvironmentOrFindExactIdAcrossEnvironments() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost");
        service.search(null, "pg", "THEME", "uat", "EMPLOYEE", null, null, "DRAFT", null,
                0, 25, userRequestInfo("caller"), "http://localhost:3001");
        service.search(THEME_ID, "pg", "THEME", "PROD", "EMPLOYEE", null, null, "DRAFT", null,
                0, 25, userRequestInfo("caller"), "http://localhost:3001");

        verify(configRepository).searchByCreator("pg", "THEME", "UAT", "EMPLOYEE", null, null, "DRAFT", null, 0, 25, "caller");
        verify(configRepository).search(THEME_ID, "pg", "THEME", "PROD", "EMPLOYEE", null, null, "DRAFT", null, 0, 25);
    }

    @Test
    void search_adminCanListDraftsFromAllCreators() {
        service.search(null, "pg", "THEME", null, "EMPLOYEE", null, null, "DRAFT", null,
                0, 25, adminRequestInfo());

        verify(configRepository).search(null, "pg", "THEME", null, "EMPLOYEE", null, null, "DRAFT", null, 0, 25);
        verify(configRepository, never()).searchByCreator(any(), any(), any(), any(), any(), any(), any(), any(),
                any(Integer.class), any(Integer.class), any());
    }

    /** Verifies an authenticated caller can preview a known pending ID and still see published themes. */
    @Test
    void search_previewCanReadPendingThemeByIdWithoutAnOwnerRestriction() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost,https://niuatt.niua.in");
        when(configRepository.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, null, null, 0, 25))
                .thenReturn(List.of(Config.builder().id(THEME_ID).createdBy("creator").status("PENDING").build(),
                        Config.builder().id(THEME_ID).createdBy("other").status("PENDING").build(),
                        Config.builder().id(THEME_ID).createdBy("other").status("DEPLOYED").build()));

        List<Config> results = service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, null, null,
                0, 25, userRequestInfo("creator"), "https://niuatt.niua.in");

        assertThat(results).extracting(Config::getCreatedBy).containsExactly("creator", "other", "other");
        assertThat(results).extracting(Config::getStatus).containsExactly("PENDING", "PENDING", "DEPLOYED");
    }

    /** Verifies an explicit pending ID can be requested by an authenticated non-creator. */
    @Test
    void search_previewAllowsExplicitPendingForNonCreatorById() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");
        when(configRepository.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING", null, 0, 25))
                .thenReturn(List.of(Config.builder().id(THEME_ID).createdBy("other").status("PENDING").build()));

        List<Config> results = service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "pending",
                null, 0, 25, userRequestInfo("creator"), "https://niuatt.niua.in/upyog-ui/employee");

        assertThat(results).extracting(Config::getCreatedBy).containsExactly("other");
    }

    /** Verifies ownerless legacy records remain available by exact ID with authentication. */
    @Test
    void search_previewAllowsLegacyPendingIdWithoutOwnership() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost");
        when(configRepository.search(THEME_ID, "pg", "THEME", null, "CITIZEN", null, null, "PENDING", null, 0, 25))
                .thenReturn(List.of(Config.builder().id(THEME_ID).createdBy("").lastModifiedBy("")
                        .status("PENDING").build()));

        assertThat(service.search(THEME_ID, "pg", "THEME", null, "CITIZEN", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "http://localhost:3001")).hasSize(1);
        assertThatThrownBy(() -> service.search(THEME_ID, "pg", "THEME", null, "CITIZEN", null, null, "PENDING",
                null, 0, 25, RequestInfo.builder().build(), "http://localhost:3001"))
                .isInstanceOf(CustomException.class).hasMessageContaining("A valid login is required");
    }

    /** Verifies an exact ID is not limited by the creator or last modifier. */
    @Test
    void search_previewByExactIdDoesNotRequireMatchingLastModifier() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");
        when(configRepository.search(THEME_ID, "pg", "THEME", null, "CITIZEN", null, null, "PENDING", null, 0, 25))
                .thenReturn(List.of(Config.builder().id(THEME_ID).lastModifiedBy("other").status("PENDING").build(),
                        Config.builder().id(THEME_ID).createdBy("other").status("PENDING").build()));

        assertThat(service.search(THEME_ID, "pg", "THEME", null, "CITIZEN", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "https://niuatt.niua.in")).hasSize(2);
    }

    /** Verifies pending listings include all creators across environments when no ID is supplied. */
    @Test
    void search_previewListsAllPendingThemesWithoutAnId() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");
        Config own = Config.builder().id(THEME_ID).createdBy("creator").status("PENDING").build();
        Config other = Config.builder().id(DRAFT_ID).createdBy("other").environment("UAT").status("PENDING").build();
        when(configRepository.search(null, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING", null, 5, 25))
                .thenReturn(List.of(own, other));

        assertThat(service.search(null, "pg", "THEME", null, "EMPLOYEE", null, null, "pending",
                null, 5, 25, userRequestInfo("creator"), "https://niuatt.niua.in")).containsExactly(own, other);
        verify(configRepository, never()).searchByCreator(any(), any(), any(), any(), any(), any(), any(), any(),
                any(Integer.class), any(Integer.class), any());
    }

    @Test
    void search_validTokenAllowsPreviewWithoutBrowserOriginHeader() {
        Config pending = Config.builder().id(THEME_ID).status("PENDING").build();
        when(configRepository.search(THEME_ID, "pg", "THEME", "PROD", "CITIZEN", null, null, null, null, 0, 25))
                .thenReturn(List.of(pending));

        assertThat(service.search(THEME_ID, "pg", "THEME", "PROD", "CITIZEN", null, null, null, null,
                0, 25, userRequestInfo("creator"), null)).containsExactly(pending);
    }

    @Test
    void search_pendingCanStillFilterAnExplicitEnvironment() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost");
        service.search(null, "pg", "THEME", "uat", "EMPLOYEE", null, null, "PENDING", null,
                0, 25, userRequestInfo("caller"), "http://localhost:3001");

        verify(configRepository).search(null, "pg", "THEME", "UAT", "EMPLOYEE", null, null, "PENDING", null, 0, 25);
    }

    /** Verifies non-admin previews reject disallowed origins and missing authentication. */
    @Test
    void search_previewRejectsOtherHostsAndMissingAuthentication() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");

        assertThatThrownBy(() -> service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "https://production.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
        assertThatThrownBy(() -> service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, RequestInfo.builder().build(), "https://niuatt.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("A valid login is required");
    }

    @Test
    void search_rejectsForgedUserInfoAndInvalidToken() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");
        RequestInfo forged = RequestInfo.builder().userInfo(adminRequestInfo().getUserInfo()).build();
        RequestInfo invalid = RequestInfo.builder().authToken("invalid").userInfo(adminRequestInfo().getUserInfo()).build();

        assertThatThrownBy(() -> service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, forged, "https://niuatt.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("A valid login is required");
        assertThatThrownBy(() -> service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, invalid, "https://niuatt.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("A valid login is required");
    }

    @Test
    void search_deployedIdRemainsPublicWhenOriginIsDisallowed() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");
        service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, null, null,
                0, 25, RequestInfo.builder().build(), "https://production.niua.in");

        verify(configRepository).search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "DEPLOYED", null, 0, 25);
    }

    @Test
    void search_doesNotTrustAdminRoleFromBodyWhenTokenIsOrdinary() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in");
        RequestInfo forged = RequestInfo.builder().authToken("token-creator")
                .userInfo(adminRequestInfo().getUserInfo()).build();

        assertThatThrownBy(() -> service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, forged, "https://production.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
    }

    /** Verifies invalid IDs are rejected and explicit published IDs need no origin. */
    @Test
    void search_rejectsInvalidIdAndAllowsPublishedIdWithoutOrigin() {
        assertThatThrownBy(() -> service.search("invalid", "pg", "THEME", null, "EMPLOYEE", null, null, null,
                null, 0, 25, RequestInfo.builder().build()))
                .isInstanceOf(CustomException.class).hasMessageContaining("must be a UUID");

        service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "DEPLOYED", true,
                0, 25, RequestInfo.builder().build());

        verify(configRepository).search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "DEPLOYED", true, 0, 25);
    }

    /** Verifies an active published ID can be requested from any origin. */
    @Test
    void search_publishedActiveIdIsAvailableFromAnyOriginWithoutStatus() {
        service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, null, true,
                0, 25, RequestInfo.builder().build(), "https://production.niua.in");

        verify(configRepository).search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "DEPLOYED", true, 0, 25);
    }

    @Test
    void search_activeThemeWithoutIdOrEnvironmentDefaultsToProd() {
        service.search(null, "pg", "THEME", null, "CITIZEN", null, null, null, true,
                0, 25, RequestInfo.builder().build(), "https://niuatt.niua.in");

        verify(configRepository).search(null, "pg", "THEME", "PROD", "CITIZEN", null, null, "DEPLOYED", true, 0, 25);
    }

    @Test
    void search_activeThemeHonorsExplicitEnvironmentWithoutId() {
        service.search(null, "pg", "THEME", "uat", "CITIZEN", null, null, null, true,
                0, 25, RequestInfo.builder().build(), "https://niuatt.niua.in");

        verify(configRepository).search(null, "pg", "THEME", "UAT", "CITIZEN", null, null, "DEPLOYED", true, 0, 25);
    }

    /** Verifies an ID without status or origin is limited to published records. */
    @Test
    void search_publishedIdWithoutStatusOrOriginRemainsVisible() {
        service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, null, null,
                0, 25, RequestInfo.builder().build());

        verify(configRepository).search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "DEPLOYED", null, 0, 25);
    }

    @Test
    void search_exactIdHonorsExplicitEnvironmentAndSearchesAllWhenOmitted() {
        service.search(THEME_ID, "pg", "THEME", "PROD", "EMPLOYEE", null, null, "PENDING", null,
                0, 25, adminRequestInfo());
        service.search(THEME_ID, "pg", "THEME", "UAT", "EMPLOYEE", null, null, "PENDING", null,
                0, 25, adminRequestInfo());
        service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING", null,
                0, 25, adminRequestInfo());

        verify(configRepository).search(THEME_ID, "pg", "THEME", "PROD", "EMPLOYEE", null, null, "PENDING", null, 0, 25);
        verify(configRepository).search(THEME_ID, "pg", "THEME", "UAT", "EMPLOYEE", null, null, "PENDING", null, 0, 25);
        verify(configRepository).search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING", null, 0, 25);
    }

    /** Verifies configured external origins must match host, path and port rules. */
    @Test
    void search_previewOnlyAcceptsConfiguredOriginsNotPathsOrDifferentPorts() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("https://niuatt.niua.in/employee,https://niuatt.niua.in:8443");

        assertThatThrownBy(() -> service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "https://niuatt.niua.in"))
                .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
        service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "https://niuatt.niua.in:8443/upyog-ui/employee");
        verify(configRepository).search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING", null, 0, 25);
    }

    /** Verifies admins may search a pending ID without an allowlisted origin. */
    @Test
    void search_adminCanReadPendingIdFromAnUnlistedOrigin() {
        service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, adminRequestInfo(), "http://localhost:9000");

        verify(configRepository).search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING", null, 0, 25);
    }

    /** Verifies loopback origins accept arbitrary HTTP(S) ports and the IPv4 alias. */
    @Test
    void search_creatorCanReadPendingIdFromLocalMdmsOrigin() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost");
        when(configRepository.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING", null, 0, 25))
                .thenReturn(List.of(Config.builder().id(THEME_ID).createdBy("creator").status("PENDING").build()));

        assertThat(service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "http://localhost:3001")).hasSize(1);
        assertThat(service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "http://127.0.0.1:3001")).hasSize(1);
        assertThat(service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "http://localhost:9000")).hasSize(1);
        assertThat(service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "https://localhost:9443")).hasSize(1);
        assertThat(service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "http://localhost:8288")).hasSize(1);
        assertThat(service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "http://127.0.0.1:8288")).hasSize(1);
    }

    /** Verifies lookalike hosts, invalid ports and external port mismatches are rejected. */
    @Test
    void search_previewRejectsLookalikeHostsAndNonDefaultExternalPorts() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("http://localhost,https://niuatt.niua.in");

        for (String origin : List.of("http://localhost.example.com:3001", "https://niuatt.niua.in.evil.example",
                "https://niuatt.niua.in:8443", "http://niuatt.niua.in", "http://localhost:99999",
                "http://localhost:not-a-port")) {
            assertThatThrownBy(() -> service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                    null, 0, 25, userRequestInfo("creator"), origin))
                    .isInstanceOf(CustomException.class).hasMessageContaining("CONFIG_ADMIN role is required");
        }
    }

    /** Verifies an invalid non-HTTP configured origin cannot enable previews. */
    @Test
    void search_previewRejectsNonHttpConfiguredOrigins() {
        when(applicationConfig.getThemePreviewAllowedOrigins()).thenReturn("ftp://localhost");

        assertThatThrownBy(() -> service.search(THEME_ID, "pg", "THEME", null, "EMPLOYEE", null, null, "PENDING",
                null, 0, 25, userRequestInfo("creator"), "http://localhost:3001"))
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
