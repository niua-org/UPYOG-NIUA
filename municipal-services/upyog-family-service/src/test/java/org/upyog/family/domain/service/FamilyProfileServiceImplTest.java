package org.upyog.family.domain.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.domain.service.asset.AssetAuthorizationService;
import org.upyog.family.domain.service.asset.FamilyMemberAssetService;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.ResponseInfoFactory;
import org.upyog.family.web.contract.AadhaarHofCheckRequest;
import org.upyog.family.web.contract.AadhaarHofCheckResponse;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.upyog.family.web.contract.UserProperty;
import org.upyog.family.web.contract.family.FamilyDetail;
import org.upyog.family.web.contract.family.FamilyMemberDetail;
import org.upyog.family.web.contract.family.FamilyProfileResponse;
import org.upyog.family.web.contract.family.FamilyProfileSearchRequest;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests verifying {@link FamilyProfileServiceImpl} family profile aggregation
 * (including {@code egov-user} enrichment, local asset enrichment, role/tenant security,
 * data minimization) and Aadhaar HoF verification.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FamilyProfileServiceImplTest {

    @Mock
    private FamilyRepository familyRepository;

    @Mock
    private UserClient userClient;

    @Mock
    private FamilyMemberAssetService familyMemberAssetService;

    @Mock
    private AssetAuthorizationService assetAuthorizationService;

    private FamilyConfiguration configuration;
    private FamilyProfileServiceImpl familyProfileService;
    private RequestInfo citizenRequestInfo;

    @BeforeEach
    void setUp() {
        configuration = FamilyConfiguration.builder()
                .stateLevelTenantId("pg")
                .familyPrivilegedRoles("FAMILY_APPROVER,FAMILY_VIEWER,SUPERUSER,SYSTEM,INTERNAL_MICROSERVICE_ROLE")
                .build();

        familyProfileService = new FamilyProfileServiceImpl(
                familyRepository,
                userClient,
                familyMemberAssetService,
                assetAuthorizationService,
                configuration,
                new ResponseInfoFactory()
        );

        citizenRequestInfo = RequestInfo.builder()
                .apiId("rainmaker")
                .userInfo(User.builder()
                        .uuid("citizen-caller-uuid")
                        .type("CITIZEN")
                        .roles(Collections.singletonList(Role.builder().code("CITIZEN").build()))
                        .build())
                .build();
    }

    @Test
    @DisplayName("searchFamilyProfile: Ordinary member receives full profile for self and summary for other members")
    void searchFamilyProfile_OrdinaryMember_DataMinimizationApplied() {
        String familyId = "FAM-2026-001";
        String tenantId = "pg.citya";

        FamilyMember headMember = FamilyMember.builder()
                .id("mem-head")
                .familyId(familyId)
                .tenantId(tenantId)
                .userUuid("head-uuid-1")
                .relationshipWithHead("SELF")
                .isHead(true)
                .active(true)
                .status(MemberStatus.ACTIVE)
                .properties(List.of(UserProperty.builder().id("prop-head").localityType("URBAN").build()))
                .build();
        FamilyMember callerMember = FamilyMember.builder()
                .id("mem-caller")
                .familyId(familyId)
                .tenantId(tenantId)
                .userUuid("citizen-caller-uuid")
                .relationshipWithHead("SPOUSE")
                .isHead(false)
                .active(true)
                .status(MemberStatus.ACTIVE)
                .incomes(List.of(UserIncomeDetail.builder().id("inc-caller").annualIncome(new BigDecimal("450000")).build()))
                .build();

        Family family = Family.builder()
                .id("fam-uuid-1")
                .familyId(familyId)
                .tenantId(tenantId)
                .headUserUuid("head-uuid-1")
                .status(FamilyStatus.ACTIVE)
                .members(List.of(headMember, callerMember))
                .build();

        when(assetAuthorizationService.resolveCallerUuid(citizenRequestInfo)).thenReturn("citizen-caller-uuid");
        when(familyRepository.findByFamilyIdAndTenantId(familyId, tenantId)).thenReturn(Optional.of(family));

        CitizenProfile headProfile = CitizenProfile.builder()
                .uuid("head-uuid-1")
                .name("Rajesh Kumar")
                .gender("MALE")
                .mobileNumber("9876543210")
                .addresses(List.of(Map.of("city", "citya")))
                .documents(List.of(UserDocument.builder().id("doc-head").filestoreId("fs-head").build()))
                .isIdentityVerified(true)
                .active(true)
                .build();
        CitizenProfile callerProfile = CitizenProfile.builder()
                .uuid("citizen-caller-uuid")
                .name("Sunita Kumar")
                .gender("FEMALE")
                .mobileNumber("9876543211")
                .addresses(List.of(Map.of("city", "citya")))
                .documents(List.of(UserDocument.builder().id("doc-1").filestoreId("file-uuid-1").build()))
                .isIdentityVerified(true)
                .active(true)
                .build();

        when(userClient.searchFullProfilesByUuids(anyList(), eq(tenantId), eq(citizenRequestInfo)))
                .thenReturn(Map.of("head-uuid-1", headProfile, "citizen-caller-uuid", callerProfile));

        FamilyProfileResponse response = familyProfileService.searchFamilyProfile(
                FamilyProfileSearchRequest.builder()
                        .requestInfo(citizenRequestInfo)
                        .familyId(familyId)
                        .tenantId(tenantId)
                        .build());

        assertNotNull(response);
        assertEquals("successful", response.getResponseInfo().getStatus());
        FamilyDetail detail = response.getFamily();
        assertNotNull(detail);
        assertEquals("Rajesh Kumar", detail.getHeadName());
        assertEquals(2, detail.getMembers().size());

        FamilyMemberDetail headDetail = detail.getMembers().get(0);
        assertEquals("Rajesh Kumar", headDetail.getProfile().getName());
        assertNull(headDetail.getProfile().getAddresses());
        assertNull(headDetail.getProfile().getDocuments());
        assertNull(headDetail.getProfile().getMobileNumber());
        assertNull(headDetail.getProperties());

        FamilyMemberDetail callerDetail = detail.getMembers().get(1);
        assertEquals("Sunita Kumar", callerDetail.getProfile().getName());
        assertNotNull(callerDetail.getProfile().getAddresses());
        assertEquals(1, callerDetail.getProfile().getDocuments().size());
        assertNotNull(callerDetail.getIncomes());
        assertEquals(1, callerDetail.getIncomes().size());

        verify(familyMemberAssetService).enrichFamilyMemberAssets(anyList(), eq(citizenRequestInfo));
    }

    @Test
    @DisplayName("searchFamilyProfile: Head of Family receives full profiles and assets for all members")
    void searchFamilyProfile_HofCaller_GetsFullView() {
        RequestInfo hofReq = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("head-uuid-1")
                        .type("CITIZEN")
                        .roles(Collections.singletonList(Role.builder().code("CITIZEN").build()))
                        .build())
                .build();

        Family family = Family.builder()
                .familyId("FAM-2026-HOF")
                .tenantId("pg.citya")
                .headUserUuid("head-uuid-1")
                .members(List.of(
                        FamilyMember.builder().userUuid("head-uuid-1").isHead(true).active(true).status(MemberStatus.ACTIVE).build(),
                        FamilyMember.builder().userUuid("member-uuid-2").isHead(false).active(true).status(MemberStatus.ACTIVE)
                                .properties(List.of(UserProperty.builder().id("p2").build()))
                                .build()
                ))
                .build();

        when(assetAuthorizationService.resolveCallerUuid(hofReq)).thenReturn("head-uuid-1");
        when(familyRepository.findByFamilyIdAndTenantId("FAM-2026-HOF", "pg.citya")).thenReturn(Optional.of(family));
        when(userClient.searchFullProfilesByUuids(anyList(), eq("pg.citya"), eq(hofReq))).thenReturn(Map.of(
                "head-uuid-1", CitizenProfile.builder().uuid("head-uuid-1").name("Head Name").build(),
                "member-uuid-2", CitizenProfile.builder().uuid("member-uuid-2").name("Member Two")
                        .addresses(List.of(Map.of("city", "citya")))
                        .documents(List.of(UserDocument.builder().id("d2").build()))
                        .build()
        ));

        FamilyProfileResponse response = familyProfileService.searchFamilyProfile(
                FamilyProfileSearchRequest.builder()
                        .requestInfo(hofReq)
                        .familyId("FAM-2026-HOF")
                        .tenantId("pg.citya")
                        .build());

        FamilyMemberDetail m2 = response.getFamily().getMembers().get(1);
        assertEquals("Member Two", m2.getProfile().getName());
        assertNotNull(m2.getProfile().getAddresses());
        assertEquals(1, m2.getProfile().getDocuments().size());
        assertEquals(1, m2.getProperties().size());
    }

    @Test
    @DisplayName("searchFamilyProfile: Employee with privileged role & mismatched tenant throws UNAUTHORIZED_ACCESS")
    void searchFamilyProfile_EmployeeTenantMismatch_ThrowsUnauthorized() {
        RequestInfo empReq = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-uuid")
                        .type("EMPLOYEE")
                        .tenantId("pg.cityb")
                        .roles(Collections.singletonList(Role.builder().code("FAMILY_APPROVER").build()))
                        .build())
                .build();

        Family family = Family.builder()
                .familyId("FAM-2026-001")
                .tenantId("pg.citya")
                .headUserUuid("head-uuid-1")
                .members(Collections.emptyList())
                .build();

        when(assetAuthorizationService.resolveCallerUuid(empReq)).thenReturn("emp-uuid");
        when(familyRepository.findByFamilyIdAndTenantId("FAM-2026-001", "pg.citya")).thenReturn(Optional.of(family));

        FamilyProfileSearchRequest searchRequest = FamilyProfileSearchRequest.builder()
                .requestInfo(empReq)
                .familyId("FAM-2026-001")
                .tenantId("pg.citya")
                .build();
        CustomException ex = assertThrows(CustomException.class, () -> familyProfileService.searchFamilyProfile(searchRequest));

        assertEquals(FamilyConstants.ERROR_UNAUTHORIZED_ACCESS, ex.getCode());
    }

    @Test
    @DisplayName("searchFamilyProfile: Inactive member caller throws UNAUTHORIZED_ACCESS")
    void searchFamilyProfile_InactiveMember_ThrowsUnauthorized() {
        Family family = Family.builder()
                .familyId("FAM-2026-001")
                .tenantId("pg.citya")
                .headUserUuid("head-uuid-1")
                .members(List.of(FamilyMember.builder()
                        .userUuid("citizen-caller-uuid")
                        .active(false)
                        .status(MemberStatus.EXITED)
                        .build()))
                .build();

        when(assetAuthorizationService.resolveCallerUuid(citizenRequestInfo)).thenReturn("citizen-caller-uuid");
        when(familyRepository.findByFamilyIdAndTenantId("FAM-2026-001", "pg.citya")).thenReturn(Optional.of(family));

        FamilyProfileSearchRequest searchRequest = FamilyProfileSearchRequest.builder()
                .requestInfo(citizenRequestInfo)
                .familyId("FAM-2026-001")
                .tenantId("pg.citya")
                .build();
        CustomException ex = assertThrows(CustomException.class, () -> familyProfileService.searchFamilyProfile(searchRequest));

        assertEquals(FamilyConstants.ERROR_UNAUTHORIZED_ACCESS, ex.getCode());
    }

    @Test
    @DisplayName("checkAadhaarHof: Returns full details when caller is self HoF")
    void checkAadhaarHof_CallerIsSelfHof_ReturnsFullDetails() {
        RequestInfo selfReq = RequestInfo.builder()
                .userInfo(User.builder().uuid("head-uuid-1").build())
                .build();

        when(userClient.searchUserByAadhaar("234567890124", "pg.citya", selfReq))
                .thenReturn(CitizenProfile.builder()
                        .uuid("head-uuid-1")
                        .name("Ramesh Kumar")
                        .tenantId("pg.citya")
                        .active(true)
                        .build());

        when(familyRepository.search(any(FamilySearchCriteria.class)))
                .thenReturn(List.of(Family.builder()
                        .familyId("FAM-2026-0001")
                        .tenantId("pg.citya")
                        .headUserUuid("head-uuid-1")
                        .status(FamilyStatus.ACTIVE)
                        .members(List.of(FamilyMember.builder()
                                .userUuid("head-uuid-1")
                                .isHead(true)
                                .active(true)
                                .build()))
                        .build()));

        AadhaarHofCheckResponse response = familyProfileService.checkAadhaarHof(AadhaarHofCheckRequest.builder()
                .requestInfo(selfReq)
                .aadhaarNumber("234567890124")
                .tenantId("pg.citya")
                .build());

        assertTrue(response.isHof());
        assertEquals("head-uuid-1", response.getUserUuid());
        assertEquals("Ramesh Kumar", response.getUserName());
        assertEquals("FAM-2026-0001", response.getFamilyId());
        assertEquals("XXXXXXXX0124", response.getMaskedAadhaar());
    }

    @Test
    @DisplayName("checkAadhaarHof: Masks PII when caller is another user/employee")
    void checkAadhaarHof_CallerIsNotSelf_MasksPii() {
        RequestInfo empReq = RequestInfo.builder()
                .userInfo(User.builder().uuid("admin-uuid").type("EMPLOYEE").build())
                .build();

        when(userClient.searchUserByAadhaar("234567890124", "pg.citya", empReq))
                .thenReturn(CitizenProfile.builder()
                        .uuid("head-uuid-1")
                        .name("Ramesh Kumar")
                        .tenantId("pg.citya")
                        .active(true)
                        .build());

        when(familyRepository.search(any(FamilySearchCriteria.class)))
                .thenReturn(List.of(Family.builder()
                        .familyId("FAM-2026-0001")
                        .tenantId("pg.citya")
                        .headUserUuid("head-uuid-1")
                        .status(FamilyStatus.ACTIVE)
                        .build()));

        AadhaarHofCheckResponse response = familyProfileService.checkAadhaarHof(AadhaarHofCheckRequest.builder()
                .requestInfo(empReq)
                .aadhaarNumber("2345-6789-0124")
                .tenantId("pg.citya")
                .build());

        assertTrue(response.isHof());
        assertNull(response.getUserUuid());
        assertNull(response.getUserName());
        assertNull(response.getFamilyId());
        assertEquals("XXXXXXXX0124", response.getMaskedAadhaar());
    }

    @Test
    @DisplayName("checkAadhaarHof: Throws NOT_HEAD_OF_FAMILY when citizen is not HoF or inactive")
    void checkAadhaarHof_NotHof_ThrowsNotHeadOfFamily() {
        when(userClient.searchUserByAadhaar("234567890124", "pg.citya", citizenRequestInfo))
                .thenReturn(CitizenProfile.builder()
                        .uuid("member-uuid")
                        .name("Member")
                        .active(true)
                        .build());

        when(familyRepository.search(any(FamilySearchCriteria.class)))
                .thenReturn(List.of(Family.builder()
                        .familyId("FAM-2026-0001")
                        .tenantId("pg.citya")
                        .headUserUuid("someone-else")
                        .status(FamilyStatus.ACTIVE)
                        .members(List.of(FamilyMember.builder()
                                .userUuid("member-uuid")
                                .isHead(false)
                                .active(true)
                                .build()))
                        .build()));

        AadhaarHofCheckRequest aadhaarRequest = AadhaarHofCheckRequest.builder()
                .requestInfo(citizenRequestInfo)
                .aadhaarNumber("234567890124")
                .tenantId("pg.citya")
                .build();
        CustomException ex = assertThrows(CustomException.class, () -> familyProfileService.checkAadhaarHof(aadhaarRequest));

        assertEquals(FamilyConstants.ERROR_NOT_HEAD_OF_FAMILY, ex.getCode());
    }

    @Test
    @DisplayName("checkAadhaarHof: Rejects invalid Aadhaar format")
    void checkAadhaarHof_InvalidFormat_ThrowsInvalidRequest() {
        AadhaarHofCheckRequest aadhaarRequest = AadhaarHofCheckRequest.builder()
                .requestInfo(citizenRequestInfo)
                .aadhaarNumber("12345")
                .build();
        CustomException ex = assertThrows(CustomException.class, () -> familyProfileService.checkAadhaarHof(aadhaarRequest));

        assertEquals(FamilyConstants.ERROR_INVALID_REQUEST, ex.getCode());
    }

    @Test
    @DisplayName("checkAadhaarHof: Rejects non-self citizen caller who already belongs to an active family")
    void checkAadhaarHof_CallerAlreadyInActiveFamily_ThrowsMemberAlreadyExists() {
        when(userClient.searchUserByAadhaar("955132249459", "pg.citya", citizenRequestInfo))
                .thenReturn(CitizenProfile.builder()
                        .uuid("head-uuid-other")
                        .name("Other Head")
                        .tenantId("pg.citya")
                        .active(true)
                        .build());

        when(familyRepository.search(any(FamilySearchCriteria.class)))
                .thenReturn(List.of(Family.builder()
                        .familyId("FAM-2026-000168")
                        .tenantId("pg.citya")
                        .headUserUuid("head-uuid-other")
                        .status(FamilyStatus.ACTIVE)
                        .members(List.of(FamilyMember.builder()
                                .userUuid("head-uuid-other")
                                .isHead(true)
                                .active(true)
                                .build()))
                        .build()));

        when(familyRepository.findActiveFamilyIdsByMemberUuid("citizen-caller-uuid"))
                .thenReturn(List.of("FAM-2026-000094"));

        AadhaarHofCheckRequest aadhaarRequest = AadhaarHofCheckRequest.builder()
                .requestInfo(citizenRequestInfo)
                .aadhaarNumber("955132249459")
                .tenantId("pg.citya")
                .build();
        CustomException ex = assertThrows(CustomException.class, () -> familyProfileService.checkAadhaarHof(aadhaarRequest));

        assertEquals(FamilyConstants.ERROR_MEMBER_ALREADY_EXISTS, ex.getCode());
        assertEquals("Applicant already belongs to active family: FAM-2026-000094", ex.getMessage());
    }

    @Test
    @DisplayName("checkAadhaarHof: Rejects unauthenticated caller without userInfo.uuid")
    void checkAadhaarHof_MissingCallerInfo_ThrowsUnauthorized() {
        AadhaarHofCheckRequest aadhaarRequest = AadhaarHofCheckRequest.builder()
                .requestInfo(RequestInfo.builder().build())
                .aadhaarNumber("123456789012")
                .tenantId("pg.citya")
                .build();
        CustomException ex = assertThrows(CustomException.class, () -> familyProfileService.checkAadhaarHof(aadhaarRequest));

        assertEquals(FamilyConstants.ERROR_UNAUTHORIZED_ACCESS, ex.getCode());
    }
}
