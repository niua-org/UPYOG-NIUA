package org.upyog.family.domain.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.domain.service.asset.AssetAuthorizationService;
import org.upyog.family.domain.service.asset.FamilyMemberAssetService;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.ResponseInfoFactory;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.upyog.family.web.contract.family.FamilyDetail;
import org.upyog.family.web.contract.family.FamilyMemberDetail;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FamilyProfileServiceImplBranchCoverageTest {

    @Mock private FamilyRepository familyRepository;
    @Mock private UserClient userClient;
    @Mock private FamilyMemberAssetService familyMemberAssetService;
    @Mock private AssetAuthorizationService assetAuthorizationService;

    private FamilyProfileServiceImpl service;
    private FamilyConfiguration configuration;

    @BeforeEach
    void setUp() {
        configuration = FamilyConfiguration.builder()
                .stateLevelTenantId("pg")
                .familyPrivilegedRoles("FAMILY_VIEWER,SYSTEM")
                .build();
        service = new FamilyProfileServiceImpl(
                familyRepository, userClient, familyMemberAssetService, assetAuthorizationService,
                configuration, new ResponseInfoFactory());
    }

    @Test
    void resolveCallerUuid_andAadhaarHelpers() {
        RequestInfo missing = RequestInfo.builder().build();
        CustomExceptionTestSupport.assertThrows(
                () -> ReflectionTestUtils.invokeMethod(service, "resolveCallerUuid", missing));
        RequestInfo ok = RequestInfo.builder().userInfo(User.builder().uuid("u1").build()).build();
        assertEquals("u1", ReflectionTestUtils.invokeMethod(service, "resolveCallerUuid", ok));

        CustomExceptionTestSupport.assertThrows(
                () -> ReflectionTestUtils.invokeMethod(service, "requireNormalizedAadhaar", "bad"));
        assertNotNull(ReflectionTestUtils.invokeMethod(service, "requireNormalizedAadhaar", "234567890124"));

        assertEquals("pg", ReflectionTestUtils.invokeMethod(service, "resolveStateLevelTenant"));
        FamilyConfiguration noState = FamilyConfiguration.builder().build();
        ReflectionTestUtils.setField(service, "configuration", noState);
        assertEquals(FamilyConstants.DEFAULT_STATE_LEVEL_TENANT,
                ReflectionTestUtils.invokeMethod(service, "resolveStateLevelTenant"));
        ReflectionTestUtils.setField(service, "configuration", configuration);

        assertEquals("pg.citya", ReflectionTestUtils.invokeMethod(service, "resolveRequestedTenant", " pg.citya ", "pg"));
        assertEquals("pg", ReflectionTestUtils.invokeMethod(service, "resolveRequestedTenant", "", "pg"));
    }

    @Test
    void resolveActiveCitizenByAadhaar_branches() {
        RequestInfo ri = RequestInfo.builder().build();
        ReflectionTestUtils.setField(service, "userClient", null);
        CustomExceptionTestSupport.assertThrows(
                () -> ReflectionTestUtils.invokeMethod(service, "resolveActiveCitizenByAadhaar", "234567890124", "pg", ri));
        ReflectionTestUtils.setField(service, "userClient", userClient);
        when(userClient.searchUserByAadhaar(anyString(), anyString(), any())).thenReturn(null);
        CustomExceptionTestSupport.assertThrows(
                () -> ReflectionTestUtils.invokeMethod(service, "resolveActiveCitizenByAadhaar", "234567890124", "pg", ri));
        when(userClient.searchUserByAadhaar(anyString(), anyString(), any()))
                .thenReturn(CitizenProfile.builder().uuid("u").active(false).build());
        CustomExceptionTestSupport.assertThrows(
                () -> ReflectionTestUtils.invokeMethod(service, "resolveActiveCitizenByAadhaar", "234567890124", "pg", ri));
        when(userClient.searchUserByAadhaar(anyString(), anyString(), any()))
                .thenReturn(CitizenProfile.builder().uuid("u").active(true).build());
        CitizenProfile ok = ReflectionTestUtils.invokeMethod(service, "resolveActiveCitizenByAadhaar", "234567890124", "pg", ri);
        assertEquals("u", ok.getUuid());
    }

    @Test
    void rejectCallerAlreadyInActiveFamily_andEffectiveTenant() {
        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp").type(FamilyConstants.USER_TYPE_EMPLOYEE).build())
                .build();
        ReflectionTestUtils.invokeMethod(service, "rejectCallerAlreadyInActiveFamily", "emp", employee, false);

        when(familyRepository.findActiveFamilyIdsByMemberUuid("caller")).thenReturn(List.of("FAM-X"));
        RequestInfo callerRequestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("caller").build()).build();
        CustomExceptionTestSupport.assertThrows(
                () -> invokeRejectCallerAlreadyInActiveFamily("caller", callerRequestInfo, false));

        Family fam = Family.builder().tenantId("pg.citya").build();
        CitizenProfile citizen = CitizenProfile.builder().tenantId("pg.other").build();
        assertEquals("pg.citya", ReflectionTestUtils.invokeMethod(FamilyProfileServiceImpl.class,
                "resolveEffectiveTenant", fam, citizen, "pg.fallback"));
        assertEquals("pg.other", ReflectionTestUtils.invokeMethod(FamilyProfileServiceImpl.class,
                "resolveEffectiveTenant", Family.builder().build(), citizen, "pg.fallback"));
        assertEquals("pg.fallback", ReflectionTestUtils.invokeMethod(FamilyProfileServiceImpl.class,
                "resolveEffectiveTenant", Family.builder().build(), CitizenProfile.builder().build(), "pg.fallback"));
    }

    @Test
    void findFamily_byTenantOrSearch() {
        when(familyRepository.findByFamilyIdAndTenantId("F1", "pg")).thenReturn(Optional.of(Family.builder().familyId("F1").build()));
        Family byTenant = ReflectionTestUtils.invokeMethod(service, "findFamily", "F1", "pg");
        assertEquals("F1", byTenant.getFamilyId());

        when(familyRepository.findByFamilyIdAndTenantId("F2", "pg")).thenReturn(Optional.empty());
        CustomExceptionTestSupport.assertThrows( () -> ReflectionTestUtils.invokeMethod(service, "findFamily", "F2", "pg"));

        when(familyRepository.search(any(FamilySearchCriteria.class))).thenReturn(List.of(Family.builder().familyId("F3").build()));
        Family bySearch = ReflectionTestUtils.invokeMethod(service, "findFamily", "F3", null);
        assertEquals("F3", bySearch.getFamilyId());
    }

    @Test
    void resolveAccessContext_employeeAndMemberPaths() {
        Family family = Family.builder()
                .familyId("F1")
                .tenantId("pg.citya")
                .headUserUuid("hof")
                .members(List.of(
                        FamilyMember.builder().userUuid("hof").isHead(true).active(true).status(MemberStatus.ACTIVE).build(),
                        FamilyMember.builder().userUuid("member").active(true).status(MemberStatus.JOINED).build()))
                .build();
        RequestInfo privileged = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp").type(FamilyConstants.USER_TYPE_EMPLOYEE)
                        .tenantId("pg")
                        .roles(List.of(Role.builder().code("FAMILY_VIEWER").build()))
                        .build())
                .build();
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "resolveAccessContext", family, "emp", privileged));

        RequestInfo memberRi = RequestInfo.builder().userInfo(User.builder().uuid("member").build()).build();
        assertNotEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "resolveAccessContext", family, "member", memberRi));

        RequestInfo outsider = RequestInfo.builder().userInfo(User.builder().uuid("x").build()).build();
        CustomExceptionTestSupport.assertThrows(
                () -> ReflectionTestUtils.invokeMethod(service, "resolveAccessContext", family, "x", outsider));
    }

    @Test
    void roleTenantAndMemberHelpers() {
        assertNotEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "isEmployeeOrSystem", new Object[]{null}));
        RequestInfo sys = RequestInfo.builder().userInfo(User.builder().type("SYSTEM").build()).build();
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "isEmployeeOrSystem", sys));

        assertNotEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "hasAnyRole",
                RequestInfo.builder().build(), Set.of("A")));
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "hasAnyRole",
                RequestInfo.builder().userInfo(User.builder()
                        .roles(List.of(Role.builder().code("family_viewer").build())).build()).build(),
                Set.of("FAMILY_VIEWER")));
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "hasAnyRole",
                RequestInfo.builder().userInfo(User.builder()
                        .roles(List.of(Role.builder().code("ANY").build())).build()).build(),
                Collections.emptySet()));

        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "isTenantAllowed",
                RequestInfo.builder().userInfo(User.builder().tenantId("").build()).build(), "pg.citya"));
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "isTenantAllowed",
                RequestInfo.builder().userInfo(User.builder().tenantId("pg").build()).build(), "pg.citya"));

        assertNotEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "isActiveMember",
                FamilyMember.builder().active(false).build()));
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "isActiveMember",
                FamilyMember.builder().active(true).status(MemberStatus.ACTIVE).build()));

        assertEquals(1, ((List<?>) ReflectionTestUtils.invokeMethod(service, "extractMemberUuids",
                Family.builder().members(List.of(FamilyMember.builder().userUuid("a").build(),
                        FamilyMember.builder().userUuid("a").build())).build())).size());
    }

    @Test
    void buildFamilyDetail_andMemberDetailBranches() {
        Map<String, CitizenProfile> profiles = new HashMap<>();
        profiles.put("hof", CitizenProfile.builder().name("Head").build());
        Family family = Family.builder()
                .familyId("F1")
                .tenantId("pg")
                .headUserUuid("hof")
                .status(FamilyStatus.ACTIVE)
                .members(new ArrayList<>(List.of(
                        FamilyMember.builder().userUuid("hof").isHead(true).active(true).name("H").build(),
                        FamilyMember.builder().userUuid("m2").active(true).name("M2").build())))
                .build();
        FamilyDetail full = ReflectionTestUtils.invokeMethod(service, "buildFamilyDetail", family, profiles, "hof", true);
        assertEquals("Head", full.getHeadName());
        assertNotNull(full.getMembers().get(0).getProfile());

        FamilyMemberDetail summary = ReflectionTestUtils.invokeMethod(service, "toMemberDetail",
                family.getMembers().get(1), profiles, "hof", false);
        assertNotNull(summary.getProfile());

        CitizenProfile summaryProfile = ReflectionTestUtils.invokeMethod(service, "buildSummaryProfile",
                (CitizenProfile) null, FamilyMember.builder().name("OnlyName").build());
        assertEquals("OnlyName", summaryProfile.getName());
        assertNull(ReflectionTestUtils.invokeMethod(service, "buildSummaryProfile", null,
                FamilyMember.builder().build()));
    }

    @Test
    void findHofFamilyForCitizen_andFlags() {
        Family activeHof = Family.builder()
                .familyId("F1")
                .status(FamilyStatus.ACTIVE)
                .headUserUuid("u1")
                .members(List.of(FamilyMember.builder().userUuid("u1").isHead(true).active(true).build()))
                .build();
        when(familyRepository.search(any(FamilySearchCriteria.class)))
                .thenReturn(List.of(activeHof));
        Family found = ReflectionTestUtils.invokeMethod(service, "findHofFamilyForCitizen", "u1", "pg.citya", "pg");
        assertEquals("F1", found.getFamilyId());

        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "isFamilyActive", activeHof));
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "isCitizenHofInFamily", activeHof, "u1"));
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "isCitizenHofInFamily",
                Family.builder().members(List.of(FamilyMember.builder().userUuid("u2").isHead(true).active(true).build())).build(),
                "u2"));
    }

    @Test
    void buildResponseInfo_factoryAndFallback() {
        RequestInfo ri = RequestInfo.builder().apiId("api").ts(1L).build();
        assertNotNull(ReflectionTestUtils.invokeMethod(service, "buildResponseInfo", ri));
        ReflectionTestUtils.setField(service, "responseInfoFactory", null);
        assertEquals("successful", ((org.egov.common.contract.response.ResponseInfo)
                ReflectionTestUtils.invokeMethod(service, "buildResponseInfo", ri)).getStatus());
    }

    private void invokeRejectCallerAlreadyInActiveFamily(String callerUuid, RequestInfo requestInfo, boolean employeeFlow) {
        ReflectionTestUtils.invokeMethod(service, "rejectCallerAlreadyInActiveFamily", callerUuid, requestInfo, employeeFlow);
    }
}