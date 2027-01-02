package org.upyog.family.domain.service;

import org.egov.common.contract.request.RequestInfo;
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
import org.upyog.family.domain.service.asset.FamilyMemberAssetService;
import org.upyog.family.domain.validator.AddMemberValidator;
import org.upyog.family.domain.validator.JoinFamilyValidator;
import org.upyog.family.domain.validator.LeaveFamilyValidator;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.web.contract.AddMemberRequest;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.JoinFamilyRequest;
import org.upyog.family.web.contract.LeaveFamilyRequest;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.upyog.family.web.contract.UserProperty;
import org.upyog.family.web.contract.UserVehicleDetail;
import org.upyog.family.domain.model.ExitReason;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FamilyMemberServiceImplBranchCoverageTest {

    @Mock private FamilyRepository familyRepository;
    @Mock private AddMemberValidator addMemberValidator;
    @Mock private JoinFamilyValidator joinFamilyValidator;
    @Mock private LeaveFamilyValidator leaveFamilyValidator;
    @Mock private UserClient userClient;
    @Mock private KafkaProducer kafkaProducer;
    @Mock private FamilyConfiguration configuration;
    @Mock private IdGenRepository idGenRepository;
    @Mock private FamilyMemberAssetService memberAssetService;

    private FamilyMemberServiceImpl memberService;
    private Family activeFamily;
    private RequestInfo requestInfo;

    @BeforeEach
    void setUp() {
        memberService = new FamilyMemberServiceImpl(
                familyRepository, addMemberValidator, joinFamilyValidator, leaveFamilyValidator,
                userClient, kafkaProducer, configuration, idGenRepository, memberAssetService);
        requestInfo = RequestInfo.builder().userInfo(User.builder().uuid("head-uuid-1").build()).build();
        activeFamily = Family.builder()
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .status(FamilyStatus.ACTIVE)
                .headUserUuid("head-uuid-1")
                .members(new ArrayList<>(List.of(FamilyMember.builder()
                        .userUuid("head-uuid-1").isHead(true).active(true).build())))
                .auditDetails(AuditDetails.builder().createdBy("system").createdTime(1L).lastModifiedTime(1L).build())
                .build();
        lenient().when(configuration.getUpdateFamilyTopic()).thenReturn("update-ug-family");
        lenient().when(familyRepository.findByFamilyIdAndTenantId(anyString(), anyString()))
                .thenReturn(Optional.of(activeFamily));
        lenient().when(userClient.searchUsersByUuids(anyList(), any())).thenReturn(Collections.emptyMap());
    }

    @Test
    void hasDeclaredAssets_andMaskOrHashConsentToken_privateBranches() {
        assertFalse(bool(ReflectionTestUtils.invokeMethod(memberService, "hasDeclaredAssets", new Object[]{null})));
        FamilyMember empty = FamilyMember.builder().build();
        assertFalse(bool(ReflectionTestUtils.invokeMethod(memberService, "hasDeclaredAssets", empty)));
        FamilyMember docs = FamilyMember.builder()
                .citizenDetails(CitizenProfile.builder().caste("OBC").build()).build();
        assertTrue(bool(ReflectionTestUtils.invokeMethod(memberService, "hasDeclaredAssets", docs)));
        FamilyMember incomes = FamilyMember.builder()
                .incomes(List.of(UserIncomeDetail.builder().sourceOfIncome("X").build())).build();
        assertTrue(bool(ReflectionTestUtils.invokeMethod(memberService, "hasDeclaredAssets", incomes)));

        assertNull(ReflectionTestUtils.invokeMethod(memberService, "maskOrHashConsentToken", ""));
        assertEquals("REF-123", ReflectionTestUtils.invokeMethod(memberService, "maskOrHashConsentToken", "REF-123"));
        String hashed = ReflectionTestUtils.invokeMethod(memberService, "maskOrHashConsentToken", "1234");
        assertTrue(hashed.startsWith("CONSENT-REF-"));
    }

    @Test
    void mergeRequestedMemberAssets_andBuildProfileForCreate() {
        AddMemberRequest req = AddMemberRequest.builder()
                .citizenDetails(CitizenProfile.builder().name("N").build())
                .properties(List.of(UserProperty.builder().localityType("RURAL").build()))
                .incomes(List.of(UserIncomeDetail.builder().sourceOfIncome("S").build()))
                .vehicles(List.of(UserVehicleDetail.builder().vehicleNumber("DL01").build()))
                .build();
        FamilyMember member = FamilyMember.builder().mobileNumber("9999999999").name("M").build();
        ReflectionTestUtils.invokeMethod(memberService, "mergeRequestedMemberAssets", member, req);
        assertNotNull(member.getCitizenDetails());
        assertEquals(1, member.getProperties().size());

        CitizenProfile built = ReflectionTestUtils.invokeMethod(memberService, "buildProfileForCreate", member, "pg.citya");
        assertEquals("pg.citya", built.getTenantId());
        assertEquals("9999999999", built.getMobileNumber());
    }

    @Test
    void generateMemberIdOrDefault_idGenAndFallback() {
        when(idGenRepository.generateMemberId(any(), anyString())).thenReturn("MEM-FMT");
        assertEquals("MEM-FMT", ReflectionTestUtils.invokeMethod(memberService, "generateMemberIdOrDefault", requestInfo, "pg.citya"));
        when(idGenRepository.generateMemberId(any(), anyString())).thenThrow(new RuntimeException("down"));
        String fallback = ReflectionTestUtils.invokeMethod(memberService, "generateMemberIdOrDefault", requestInfo, "pg.citya");
        assertNotNull(fallback);
    }

    @Test
    void addMember_persistsAssetsWhenServicePresent() {
        FamilyMember newMember = FamilyMember.builder()
                .userUuid("member-2")
                .incomes(List.of(UserIncomeDetail.builder().sourceOfIncome("SALARIED").build()))
                .build();
        AddMemberRequest request = AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .consentToken("VERIFIED-LONG-TOKEN-12345")
                .build();

        Family result = memberService.addMember(request);
        assertEquals(2, result.getMembers().size());
        verify(memberAssetService).persistMemberAssets(anyList(), eq("pg.citya"), eq(requestInfo));
        verify(kafkaProducer).push(eq("update-ug-family"), any());
    }

    @Test
    void addMember_createsRemoteProfileWhenMobileOnly() {
        FamilyMember newMember = FamilyMember.builder().mobileNumber("9876543210").name("New").build();
        AddMemberRequest request = AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .build();
        when(userClient.searchUsersByMobile(eq("9876543210"), anyString(), any())).thenReturn(Collections.emptyList());
        when(userClient.createCitizenProfile(any(), any())).thenReturn(CitizenProfile.builder().uuid("new-uuid").build());
        when(familyRepository.findActiveFamilyIdsByMemberUuid("new-uuid")).thenReturn(Collections.emptyList());

        Family result = memberService.addMember(request);
        assertTrue(result.getMembers().stream().anyMatch(m -> "new-uuid".equals(m.getUserUuid())));
        verify(userClient).createCitizenProfile(any(), eq(requestInfo));
    }

    @Test
    void joinFamily_withDeclaredAssets() {
        JoinFamilyRequest request = JoinFamilyRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .applicantUserUuid("applicant-1")
                .relationshipWithHead("SON")
                .txnId("TXN-12345678901234567890")
                .citizenDetails(CitizenProfile.builder().name("A").mobileNumber("9876500000").build())
                .properties(List.of(UserProperty.builder().localityType("URBAN").build()))
                .build();

        Family result = memberService.joinFamily(request);
        assertTrue(result.getMembers().stream().anyMatch(m -> "applicant-1".equals(m.getUserUuid())));
        verify(memberAssetService).persistMemberAssets(anyList(), eq("pg.citya"), eq(requestInfo));
    }

    @Test
    void leaveFamily_setsExitFields() {
        activeFamily.getMembers().add(FamilyMember.builder().userUuid("leaver").active(true).build());
        LeaveFamilyRequest request = LeaveFamilyRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .memberUserUuid("leaver")
                .build();

        Family result = memberService.leaveFamily(request);
        FamilyMember leaver = result.getMembers().stream().filter(m -> "leaver".equals(m.getUserUuid())).findFirst().orElseThrow();
        assertFalse(leaver.getActive());
        assertEquals(MemberStatus.EXITED, leaver.getStatus());
    }

    @Test
    void enrichCitizenDemographics_withAssetEnrichment() {
        activeFamily.getMembers().get(0).setUserUuid("head-uuid-1");
        Map<String, CitizenProfile> profiles = new HashMap<>();
        profiles.put("head-uuid-1", CitizenProfile.builder().uuid("head-uuid-1").name("Head").build());
        when(userClient.searchUsersByUuids(anyList(), any())).thenReturn(profiles);

        ReflectionTestUtils.invokeMethod(memberService, "enrichCitizenDemographics", List.of(activeFamily), requestInfo);
        verify(memberAssetService).enrichFamilyMemberAssets(anyList(), eq(requestInfo));
    }

    @Test
    void getFamilyByIdAndTenant_throwsWhenMissing() {
        when(familyRepository.findByFamilyIdAndTenantId("X", "pg.citya")).thenReturn(Optional.empty());
        AddMemberRequest missingFamilyRequest = AddMemberRequest.builder()
                .familyId("X").tenantId("pg.citya").member(FamilyMember.builder().userUuid("u").build())
                .requestInfo(requestInfo).build();
        CustomExceptionTestSupport.assertThrows( () -> memberService.addMember(missingFamilyRequest));
    }

  @Test
  void addMember_skipsAssetPersistWhenNoAssets() {
    FamilyMember newMember = FamilyMember.builder().userUuid("plain-member").build();
    AddMemberRequest request = AddMemberRequest.builder()
        .requestInfo(requestInfo)
        .familyId("FAM-1")
        .tenantId("pg.citya")
        .member(newMember)
        .build();
    memberService.addMember(request);
    verify(memberAssetService, never()).persistMemberAssets(anyList(), anyString(), any());
  }

    @Test
    void addMember_enrichesFieldsFromCitizenProfileAndRequest() {
        CitizenProfile profile = CitizenProfile.builder()
                .name("FromProfile")
                .mobileNumber("9000000001")
                .gender("FEMALE")
                .dob(1_700_000_000_000L)
                .photo("photo-url")
                .uuid("profile-uuid")
                .build();
        FamilyMember newMember = FamilyMember.builder()
                .citizenDetails(profile)
                .build();
        AddMemberRequest request = AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .userUuid("request-uuid")
                .relationshipWithHead("DAUGHTER")
                .member(newMember)
                .build();
        Family result = memberService.addMember(request);
        FamilyMember added = result.getMembers().get(1);
        assertEquals("FromProfile", added.getName());
        assertEquals("9000000001", added.getMobileNumber());
        assertEquals("FEMALE", added.getGender());
        assertEquals("profile-uuid", added.getUserUuid());
        assertEquals("DAUGHTER", added.getRelationshipWithHead());
    }

    @Test
    void addMember_linksExistingMobileProfileWithoutRemoteCreate() {
        FamilyMember newMember = FamilyMember.builder().mobileNumber("9876543210").name("Linked").build();
        AddMemberRequest request = AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .build();
        when(userClient.searchUsersByMobile(eq("9876543210"), anyString(), any()))
                .thenReturn(List.of(CitizenProfile.builder().uuid("existing-uuid").build()));
        when(familyRepository.findActiveFamilyIdsByMemberUuid("existing-uuid")).thenReturn(Collections.emptyList());
        memberService.addMember(request);
        verify(userClient, never()).createCitizenProfile(any(), any());
        verify(userClient).searchUsersByUuids(anyList(), eq(requestInfo));
    }

    @Test
    void addMember_rejectsDuplicateActiveMemberInSameFamily() {
        activeFamily.getMembers().add(FamilyMember.builder().userUuid("dup").active(true).build());
        FamilyMember newMember = FamilyMember.builder().mobileNumber("9876543210").build();
        when(userClient.searchUsersByMobile(anyString(), anyString(), any()))
                .thenReturn(List.of(CitizenProfile.builder().uuid("dup").build()));
        when(familyRepository.findActiveFamilyIdsByMemberUuid("dup")).thenReturn(Collections.emptyList());
        AddMemberRequest duplicateMemberRequest = AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .build();
        CustomExceptionTestSupport.assertThrows( () -> memberService.addMember(duplicateMemberRequest));
    }

    @Test
    void addMember_rejectsMemberActiveInOtherFamily() {
        FamilyMember newMember = FamilyMember.builder().mobileNumber("9876543210").build();
        when(userClient.searchUsersByMobile(anyString(), anyString(), any()))
                .thenReturn(List.of(CitizenProfile.builder().uuid("other-fam-user").build()));
        when(familyRepository.findActiveFamilyIdsByMemberUuid("other-fam-user")).thenReturn(List.of("FAM-OTHER"));
        AddMemberRequest otherFamilyRequest = AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .build();
        CustomExceptionTestSupport.assertThrows( () -> memberService.addMember(otherFamilyRequest));
    }

    @Test
    void addMember_createCitizenFailureThrows() {
        when(userClient.searchUsersByMobile(anyString(), anyString(), any())).thenReturn(Collections.emptyList());
        when(userClient.createCitizenProfile(any(), any())).thenReturn(CitizenProfile.builder().build());
        AddMemberRequest createFailureRequest = AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(FamilyMember.builder().mobileNumber("9876543210").build())
                .build();
        CustomExceptionTestSupport.assertThrows( () -> memberService.addMember(createFailureRequest));
    }

    @Test
    void addMember_verifiedViaMemberFlagWithoutConsentToken() {
        FamilyMember newMember = FamilyMember.builder()
                .userUuid("verified-member")
                .isVerified(true)
                .build();
        memberService.addMember(AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .build());
        assertTrue(activeFamily.getMembers().stream()
                .anyMatch(m -> "verified-member".equals(m.getUserUuid()) && Boolean.TRUE.equals(m.getIsVerified())));
    }

    @Test
    void joinFamily_buildJoinedMemberDetailBranches() {
        FamilyMember details = FamilyMember.builder()
                .residingInIndia(true)
                .maritalStatus("MARRIED")
                .isVoterInState(true)
                .voterIdNumber("V123")
                .bankDetails(List.of())
                .educationalDetails(List.of())
                .build();
        JoinFamilyRequest request = JoinFamilyRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .applicantUserUuid("joiner-1")
                .relationshipWithHead("SON")
                .txnId("DX-TOKEN-LONG-ENOUGH-123456")
                .member(details)
                .citizenDetails(CitizenProfile.builder().name("Joiner").build())
                .vehicles(List.of(UserVehicleDetail.builder().vehicleNumber("DL09XX9999").build()))
                .build();
        memberService.joinFamily(request);
        FamilyMember joined = activeFamily.getMembers().stream()
                .filter(m -> "joiner-1".equals(m.getUserUuid())).findFirst().orElseThrow();
        assertEquals("MARRIED", joined.getMaritalStatus());
        assertEquals(MemberStatus.JOINED, joined.getStatus());
        assertEquals(1, joined.getVehicles().size());
    }

    @Test
    void leaveFamily_appliesExitDateAndCreatesAuditDetails() {
        activeFamily.getMembers().add(FamilyMember.builder().userUuid("leaver2").active(true).build());
        Long exitDate = 9_999_999_999L;
        LeaveFamilyRequest request = LeaveFamilyRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .memberUserUuid("leaver2")
                .exitReason(ExitReason.RELOCATION)
                .exitDate(exitDate)
                .build();
        memberService.leaveFamily(request);
        FamilyMember leaver = activeFamily.getMembers().stream()
                .filter(m -> "leaver2".equals(m.getUserUuid())).findFirst().orElseThrow();
        assertEquals(exitDate, leaver.getExitDate());
        assertNotNull(leaver.getAuditDetails());
    }

    @Test
    void enrichCitizenDemographics_noOpForEmptyInput() {
        ReflectionTestUtils.invokeMethod(memberService, "enrichCitizenDemographics", (List<Family>) null, requestInfo);
        ReflectionTestUtils.invokeMethod(memberService, "enrichCitizenDemographics", Collections.emptyList(), requestInfo);
        Family blankMembers = Family.builder().familyId("F2").members(new ArrayList<>()).build();
        ReflectionTestUtils.invokeMethod(memberService, "enrichCitizenDemographics", List.of(blankMembers), requestInfo);
        verify(memberAssetService, never()).enrichFamilyMemberAssets(anyList(), any());
    }

    @Test
    void hasDeclaredAssets_coversVehiclesDocumentsAndSpecialAbility() {
        FamilyMember vehicles = FamilyMember.builder()
                .vehicles(List.of(UserVehicleDetail.builder().vehicleNumber("X").build()))
                .build();
        assertTrue(bool(ReflectionTestUtils.invokeMethod(memberService, "hasDeclaredAssets", vehicles)));
        FamilyMember docs = FamilyMember.builder()
                .citizenDetails(CitizenProfile.builder()
                        .documents(List.of(UserDocument.builder().filestoreId("f").build()))
                        .build())
                .build();
        assertTrue(bool(ReflectionTestUtils.invokeMethod(memberService, "hasDeclaredAssets", docs)));
        FamilyMember speciallyAbled = FamilyMember.builder()
                .citizenDetails(CitizenProfile.builder().isSpeciallyAbled(true).build())
                .build();
        assertTrue(bool(ReflectionTestUtils.invokeMethod(memberService, "hasDeclaredAssets", speciallyAbled)));
    }

    @Test
    void addMember_partialCitizenProfileOnlyFillsMissingDemographics() {
        CitizenProfile profile = CitizenProfile.builder()
                .name("OnlyName")
                .build();
        FamilyMember newMember = FamilyMember.builder()
                .userUuid("prefilled-uuid")
                .mobileNumber("9111111111")
                .gender("MALE")
                .citizenDetails(profile)
                .build();
        AddMemberRequest request = AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .build();
        memberService.addMember(request);
        FamilyMember added = activeFamily.getMembers().get(1);
        assertEquals("OnlyName", added.getName());
        assertEquals("9111111111", added.getMobileNumber());
    }

    @Test
    void addMember_usesSystemActorWhenRequestInfoMissing() {
        FamilyMember newMember = FamilyMember.builder().userUuid("sys-member").build();
        memberService.addMember(AddMemberRequest.builder()
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .build());
        assertEquals(FamilyConstants.SYSTEM_USER, activeFamily.getMembers().get(1).getAuditDetails().getCreatedBy());
    }

    @Test
    void addMember_initializesNullMemberListOnFamily() {
        activeFamily.setMembers(null);
        FamilyMember newMember = FamilyMember.builder().userUuid("first-member").build();
        memberService.addMember(AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .build());
        assertEquals(1, activeFamily.getMembers().size());
    }

    @Test
    void joinFamily_withoutAssetsSkipsAssetPersist() {
        activeFamily.setMembers(null);
        JoinFamilyRequest request = JoinFamilyRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .applicantUserUuid("join-light")
                .relationshipWithHead("SON")
                .txnId("TXN")
                .build();
        memberService.joinFamily(request);
        verify(memberAssetService, never()).persistMemberAssets(anyList(), anyString(), any());
        assertEquals(1, activeFamily.getMembers().size());
    }

    @Test
    void serviceWithoutAssetService_skipsAssetEnrichment() {
        FamilyMemberServiceImpl bare = new FamilyMemberServiceImpl(
                familyRepository, addMemberValidator, joinFamilyValidator, leaveFamilyValidator,
                userClient, kafkaProducer, configuration);
        FamilyMember newMember = FamilyMember.builder().userUuid("no-asset").build();
        bare.addMember(AddMemberRequest.builder()
                .requestInfo(requestInfo)
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .member(newMember)
                .build());
        verify(memberAssetService, never()).persistMemberAssets(anyList(), anyString(), any());
    }

    private static boolean bool(Object result) {
        return Boolean.TRUE.equals(result);
    }
}