package org.upyog.family.domain.validator;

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
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.domain.service.config.FamilyConfigurationService;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMergeRequest;
import org.upyog.family.web.contract.FamilyRequest;
import org.upyog.family.web.contract.FamilySplitRequest;
import org.upyog.family.web.contract.RuralPropertyDetail;
import org.upyog.family.web.contract.UrbanPropertyDetail;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserProperty;
import org.upyog.family.web.contract.UserVehicleDetail;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.Workflow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FamilyValidatorBranchCoverageTest {

    @Mock private FamilyRepository familyRepository;
    @Mock private FileStoreClient fileStoreClient;
    @Mock private FamilyMasterDataService familyMasterDataService;
    @Mock private UserClient userClient;
    @Mock private FamilyConfiguration configuration;
    @Mock private FamilyConfigurationService familyConfigurationService;

    private FamilyValidator validator;
    private Family parentFamily;
    private RequestInfo hofRequestInfo;

    @BeforeEach
    void setUp() {
        FamilyValidator.resetCachedWorkflowEnabled();
        validator = new FamilyValidator(familyRepository, fileStoreClient, familyMasterDataService, userClient, null, configuration);
        lenient().when(fileStoreClient.validateFileExists(anyString(), anyString())).thenReturn(true);
        lenient().when(userClient.validatePropertyConsentToken(anyString(), anyString(), any())).thenReturn(true);
        lenient().when(userClient.validateCallerIsVerified(any())).thenReturn(null);
        lenient().when(userClient.validateUserIsVerified(anyString(), any())).thenReturn(null);

        FamilyMember head = FamilyMember.builder().userUuid("hof").isHead(true).active(true).build();
        FamilyMember spouse = FamilyMember.builder().userUuid("spouse").active(true).build();
        FamilyMember child = FamilyMember.builder().userUuid("child").active(true).build();
        parentFamily = Family.builder()
                .familyId("FAM-P")
                .tenantId("pg.citya")
                .headUserUuid("hof")
                .status(FamilyStatus.ACTIVE)
                .members(new ArrayList<>(List.of(head, spouse, child)))
                .build();

        hofRequestInfo = RequestInfo.builder().userInfo(User.builder().uuid("hof").build()).build();
    }

    @Test
    void isMinorOrDependent_reflectionBranches() {
        assertFalse(bool(ReflectionTestUtils.invokeMethod(validator, "isMinorOrDependent", new Object[]{null})));
        FamilyMember dependent = FamilyMember.builder().relationshipWithHead("DEPENDENT").build();
        assertTrue(bool(ReflectionTestUtils.invokeMethod(validator, "isMinorOrDependent", dependent)));
        FamilyMember minor = FamilyMember.builder()
                .dob(System.currentTimeMillis() - (5L * 365L * 24L * 60L * 60L * 1000L))
                .build();
        assertTrue(bool(ReflectionTestUtils.invokeMethod(validator, "isMinorOrDependent", minor)));
        FamilyMember withConsent = FamilyMember.builder().consentToken("tok").build();
        assertTrue(bool(ReflectionTestUtils.invokeMethod(validator, "isMinorOrDependent", withConsent)));
        FamilyMember adult = FamilyMember.builder()
                .relationshipWithHead("SPOUSE")
                .dob(System.currentTimeMillis() - (30L * 365L * 24L * 60L * 60L * 1000L))
                .build();
        assertFalse(bool(ReflectionTestUtils.invokeMethod(validator, "isMinorOrDependent", adult)));
    }

    @Test
    void validateSplit_unauthorizedCallerAndInactiveParent() {
        FamilySplitRequest split = FamilySplitRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("stranger").build()).build())
                .tenantId("pg.citya")
                .parentFamilyId("FAM-P")
                .newFamilyHeadUserUuid("spouse")
                .splittingMemberUserUuids(List.of("spouse"))
                .build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateSplit(split, parentFamily));

        parentFamily.setStatus(FamilyStatus.INACTIVE);
        FamilySplitRequest inactiveParentSplit = FamilySplitRequest.builder()
                .requestInfo(hofRequestInfo)
                .tenantId("pg.citya")
                .parentFamilyId("FAM-P")
                .newFamilyHeadUserUuid("spouse")
                .splittingMemberUserUuids(List.of("spouse"))
                .build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateSplit(inactiveParentSplit, parentFamily));
    }

    @Test
    void validateSplit_systemUserBypassesHofCheck() {
        parentFamily.setStatus(FamilyStatus.ACTIVE);
        FamilySplitRequest split = FamilySplitRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid(FamilyConstants.SYSTEM_USER).build()).build())
                .tenantId("pg.citya")
                .parentFamilyId("FAM-P")
                .newFamilyHeadUserUuid("spouse")
                .splittingMemberUserUuids(List.of("spouse"))
                .build();
        assertDoesNotThrow(() -> validator.validateSplit(split, parentFamily));
    }

    @Test
    void validateMerge_unauthorizedAndInvalidCommonHead() {
        Family merging = Family.builder()
                .familyId("FAM-M")
                .tenantId("pg.citya")
                .headUserUuid("other-hof")
                .status(FamilyStatus.ACTIVE)
                .members(List.of(FamilyMember.builder().userUuid("other-hof").active(true).build()))
                .build();
        FamilyMergeRequest unauthorizedMerge = FamilyMergeRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("nobody").build()).build())
                .tenantId("pg.citya")
                .survivingFamilyId("FAM-P")
                .mergingFamilyId("FAM-M")
                .commonHeadUserUuid("hof")
                .build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateMerge(unauthorizedMerge, parentFamily, merging));

        FamilyMergeRequest badHeadMerge = FamilyMergeRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("hof").build()).build())
                .tenantId("pg.citya")
                .survivingFamilyId("FAM-P")
                .mergingFamilyId("FAM-M")
                .commonHeadUserUuid("missing-head")
                .build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateMerge(badHeadMerge, parentFamily, merging));
    }

    @Test
    void validateMemberProperties_ruralUrbanAndInvalidLocality() {
        Set<String> seenPropertyIds = new HashSet<>();
        FamilyRequest req = FamilyRequest.builder().requestInfo(hofRequestInfo).build();
        FamilyMember member = FamilyMember.builder().userUuid("hof").build();

        UserProperty rural = UserProperty.builder()
                .localityType("RURAL")
                .ownershipType("INDIVIDUAL")
                .ruralPropertyDetail(RuralPropertyDetail.builder().gramPanchayat("GP").villageName("V").surveyNumber("S1").build())
                .build();
        member.setProperties(List.of(rural));
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(validator, "validateMemberProperties",
                member, req, "pg.citya", seenPropertyIds));

        UserProperty urbanMissingConsent = UserProperty.builder()
                .localityType("URBAN")
                .ownershipType("INDIVIDUAL")
                .urbanPropertyDetail(UrbanPropertyDetail.builder().upyogPropertyId("PT-1").build())
                .build();
        member.setProperties(List.of(urbanMissingConsent));
        CustomExceptionTestSupport.assertThrows( () -> ReflectionTestUtils.invokeMethod(validator, "validateMemberProperties",
                member, req, "pg.citya", seenPropertyIds));

        UserProperty badLocality = UserProperty.builder().localityType("SUBURB").ownershipType("X").build();
        member.setProperties(List.of(badLocality));
        CustomExceptionTestSupport.assertThrows( () -> ReflectionTestUtils.invokeMethod(validator, "validateMemberProperties",
                member, req, "pg.citya", seenPropertyIds));
    }

    @Test
    void validateCitizenDetails_andUserDocument_viaReflection() {
        FamilyRequest req = FamilyRequest.builder().requestInfo(hofRequestInfo).build();
        FamilyMember noDetails = FamilyMember.builder().build();
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(validator, "validateCitizenDetails", noDetails, req, "pg.citya"));

        FamilyMember withCaste = FamilyMember.builder()
                .citizenDetails(CitizenProfile.builder()
                        .caste("OBC")
                        .documents(List.of(UserDocument.builder().filestoreId("fs-1").build()))
                        .build())
                .build();
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(validator, "validateCitizenDetails", withCaste, req, "pg.citya"));

        when(fileStoreClient.validateFileExists("pg.citya", "bad")).thenReturn(false);
        UserDocument badDocument = UserDocument.builder().filestoreId("bad").build();
        CustomExceptionTestSupport.assertThrows(() -> invokeValidateUserDocument("pg.citya", badDocument));
    }

    @Test
    void validateCreate_residencePropertyLinkageMismatch() {
        FamilyMember head = FamilyMember.builder().userUuid("hof").isHead(true).relationshipWithHead("SELF").build();
        Family family = Family.builder()
                .tenantId("pg.citya")
                .headUserUuid("hof")
                .familyAddressPropertyId("UNKNOWN-PT")
                .members(new ArrayList<>(List.of(head)))
                .build();
        head.setProperties(List.of(UserProperty.builder()
                .localityType("RURAL")
                .ownershipType("INDIVIDUAL")
                .ruralPropertyDetail(RuralPropertyDetail.builder().gramPanchayat("G").villageName("V").propertyId("R-1").build())
                .build()));
        FamilyRequest createReq = FamilyRequest.builder().requestInfo(hofRequestInfo).family(family).build();
        when(familyRepository.findActiveFamilyIdsByMemberUuid(anyString())).thenReturn(Collections.emptyList());
        when(configuration.getMemberVerificationMandatoryForAll()).thenReturn(false);

        CustomExceptionTestSupport.assertThrows( () -> validator.validateCreate(createReq));
    }

    @Test
    void validateSplit_invalidSplittingMemberAndSplitAllMembers() {
        parentFamily.setStatus(FamilyStatus.ACTIVE);
        FamilySplitRequest unknownMember = FamilySplitRequest.builder()
                .requestInfo(hofRequestInfo)
                .tenantId("pg.citya")
                .parentFamilyId("FAM-P")
                .newFamilyHeadUserUuid("spouse")
                .splittingMemberUserUuids(List.of("ghost"))
                .build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateSplit(unknownMember, parentFamily));

        FamilySplitRequest headNotInList = FamilySplitRequest.builder()
                .requestInfo(hofRequestInfo)
                .tenantId("pg.citya")
                .parentFamilyId("FAM-P")
                .newFamilyHeadUserUuid("hof")
                .splittingMemberUserUuids(List.of("spouse"))
                .build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateSplit(headNotInList, parentFamily));

        FamilySplitRequest splitEveryone = FamilySplitRequest.builder()
                .requestInfo(hofRequestInfo)
                .tenantId("pg.citya")
                .parentFamilyId("FAM-P")
                .newFamilyHeadUserUuid("spouse")
                .splittingMemberUserUuids(List.of("hof", "spouse", "child"))
                .build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateSplit(splitEveryone, parentFamily));
    }

    @Test
    void validateSplit_successAsHof() {
        parentFamily.setStatus(FamilyStatus.ACTIVE);
        FamilySplitRequest split = FamilySplitRequest.builder()
                .requestInfo(hofRequestInfo)
                .tenantId("pg.citya")
                .parentFamilyId("FAM-P")
                .newFamilyHeadUserUuid("spouse")
                .splittingMemberUserUuids(List.of("spouse", "child"))
                .build();
        assertDoesNotThrow(() -> validator.validateSplit(split, parentFamily));
    }

    @Test
    void validateMerge_inactiveFamiliesAndAuthorizedSuccess() {
        Family merging = Family.builder()
                .familyId("FAM-M")
                .tenantId("pg.citya")
                .headUserUuid("other-hof")
                .status(FamilyStatus.INACTIVE)
                .members(List.of(FamilyMember.builder().userUuid("other-hof").active(true).build()))
                .build();
        FamilyMergeRequest merge = FamilyMergeRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("hof").build()).build())
                .tenantId("pg.citya")
                .survivingFamilyId("FAM-P")
                .mergingFamilyId("FAM-M")
                .commonHeadUserUuid("hof")
                .build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateMerge(merge, parentFamily, merging));

        merging.setStatus(FamilyStatus.ACTIVE);
        merging.setMembers(List.of(
                FamilyMember.builder().userUuid("other-hof").active(true).build(),
                FamilyMember.builder().userUuid("hof").active(true).build()));
        assertDoesNotThrow(() -> validator.validateMerge(merge, parentFamily, merging));
    }

    @Test
    void validateMerge_systemUserBypassesHofAuthorization() {
        Family merging = Family.builder()
                .familyId("FAM-M")
                .tenantId("pg.citya")
                .headUserUuid("other-hof")
                .status(FamilyStatus.ACTIVE)
                .members(List.of(FamilyMember.builder().userUuid("other-hof").active(true).build()))
                .build();
        FamilyMergeRequest merge = FamilyMergeRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid(FamilyConstants.SYSTEM_USER).build()).build())
                .tenantId("pg.citya")
                .survivingFamilyId("FAM-P")
                .mergingFamilyId("FAM-M")
                .commonHeadUserUuid("hof")
                .build();
        assertDoesNotThrow(() -> validator.validateMerge(merge, parentFamily, merging));
    }

    @Test
    void validateMemberProperties_urbanConsentAndPropertyDocument() {
        Set<String> seenPropertyIds = new HashSet<>();
        FamilyRequest req = FamilyRequest.builder().requestInfo(hofRequestInfo).build();
        FamilyMember member = FamilyMember.builder().userUuid("hof").build();
        UserProperty urbanOk = UserProperty.builder()
                .localityType("URBAN")
                .ownershipType("INDIVIDUAL")
                .consentToken("CONSENT-OK")
                .urbanPropertyDetail(UrbanPropertyDetail.builder().upyogPropertyId("PT-9").build())
                .document(UserDocument.builder().filestoreId("fs-prop").build())
                .propertyId("PID-1")
                .id("ID-1")
                .build();
        member.setProperties(List.of(urbanOk));
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(validator, "validateMemberProperties",
                member, req, "pg.citya", seenPropertyIds));

        UserProperty ruralMissingDetail = UserProperty.builder()
                .localityType("RURAL")
                .ownershipType("INDIVIDUAL")
                .build();
        member.setProperties(List.of(ruralMissingDetail));
        CustomExceptionTestSupport.assertThrows( () -> ReflectionTestUtils.invokeMethod(validator, "validateMemberProperties",
                member, req, "pg.citya", seenPropertyIds));
    }

    @Test
    void validateMemberVehicles_requiresNumberAndValidatesRc() {
        FamilyMember member = FamilyMember.builder()
                .vehicles(List.of(UserVehicleDetail.builder().vehicleNumber(" ").build()))
                .build();
        CustomExceptionTestSupport.assertThrows( () -> ReflectionTestUtils.invokeMethod(validator, "validateMemberVehicles",
                member, hofRequestInfo, "pg.citya"));

        member.setVehicles(List.of(UserVehicleDetail.builder()
                .vehicleNumber("DL01AB9999")
                .vehicleType("CAR")
                .fuelType("PETROL")
                .rcDocument(UserDocument.builder().filestoreId("rc-fs").build())
                .build()));
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(validator, "validateMemberVehicles",
                member, hofRequestInfo, "pg.citya"));
    }

    @Test
    void validateCreate_nullPayloadAndMatchingResidenceProperty() {
        CustomExceptionTestSupport.assertThrows( () -> validator.validateCreate(null));
        FamilyRequest missingFamilyPayload = FamilyRequest.builder().requestInfo(hofRequestInfo).family(null).build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateCreate(missingFamilyPayload));
        FamilyValidator noUserClient = new FamilyValidator(familyRepository, fileStoreClient, familyMasterDataService, null);
        FamilyRequest withoutUserClient = FamilyRequest.builder()
                .requestInfo(hofRequestInfo)
                .family(Family.builder().tenantId("pg.citya").members(List.of(FamilyMember.builder()
                        .userUuid("hof").isHead(true).build())).build())
                .build();
        CustomExceptionTestSupport.assertThrows( () -> noUserClient.validateCreate(withoutUserClient));

        FamilyMember head = FamilyMember.builder()
                .userUuid("hof")
                .isHead(true)
                .relationshipWithHead("SELF")
                .build();
        UserProperty rural = UserProperty.builder()
                .localityType("RURAL")
                .ownershipType("INDIVIDUAL")
                .ruralPropertyDetail(RuralPropertyDetail.builder()
                        .gramPanchayat("GP").villageName("V").propertyId("RES-1").build())
                .build();
        head.setProperties(List.of(rural));
        Family family = Family.builder()
                .tenantId("pg.citya")
                .headUserUuid("hof")
                .familyAddressPropertyId("RES-1")
                .members(new ArrayList<>(List.of(head)))
                .documents(List.of(FamilyDocument.builder().filestoreId("fam-doc").build()))
                .build();
        when(familyRepository.findActiveFamilyIdsByMemberUuid("hof")).thenReturn(Collections.emptyList());
        when(configuration.getMemberVerificationMandatoryForAll()).thenReturn(false);
        FamilyRequest ok = FamilyRequest.builder().requestInfo(hofRequestInfo).family(family).build();
        assertDoesNotThrow(() -> validator.validateCreate(ok));
    }

    @Test
    void validateUpdate_inactiveFamilyAndMemberExclusivity() {
        when(configuration.getIsWorkflowEnabled()).thenReturn(false);
        Family existing = Family.builder()
                .familyId("FAM-P")
                .tenantId("pg.citya")
                .headUserUuid("hof")
                .status(FamilyStatus.INACTIVE)
                .build();
        Family update = Family.builder()
                .familyId("FAM-P")
                .tenantId("pg.citya")
                .members(List.of(FamilyMember.builder().userUuid("hof").isHead(true).active(true).relationshipWithHead("SELF").build()))
                .build();
        FamilyRequest req = FamilyRequest.builder().requestInfo(hofRequestInfo).family(update).build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateUpdate(req, existing));

        existing.setStatus(FamilyStatus.ACTIVE);
        when(familyRepository.findActiveFamilyIdsByMemberUuid("hof")).thenReturn(List.of("FAM-OTHER"));
        CustomExceptionTestSupport.assertThrows( () -> validator.validateUpdate(req, existing));
    }

    @Test
    void validateUpdate_workflowEnabledNormalizesLegacyHead() {
        when(configuration.getIsWorkflowEnabled()).thenReturn(false);
        Family existing = Family.builder()
                .familyId("FAM-P")
                .tenantId("pg.citya")
                .headUserUuid("hof")
                .status(FamilyStatus.ACTIVE)
                .build();
        FamilyMember head = FamilyMember.builder().userUuid("hof").isHead(true).active(true).relationshipWithHead("HEAD").build();
        Family updatePayload = Family.builder()
                .familyId("FAM-P")
                .category("GENERAL")
                .occupation("FARMER")
                .members(List.of(head))
                .build();
        when(familyRepository.findActiveFamilyIdsByMemberUuid("hof")).thenReturn(List.of("FAM-P"));
        FamilyRequest req = FamilyRequest.builder().requestInfo(hofRequestInfo).family(updatePayload).build();
        assertDoesNotThrow(() -> validator.validateUpdate(req, existing));
        assertEquals(FamilyConstants.RELATIONSHIP_SELF, head.getRelationshipWithHead());
    }

    @Test
    void isMinorOrDependent_childRelationshipBranch() {
        FamilyMember child = FamilyMember.builder().relationshipWithHead("CHILD").build();
        assertTrue(bool(ReflectionTestUtils.invokeMethod(validator, "isMinorOrDependent", child)));
    }

    @Test
    void validateSplit_nullParentThrows() {
        FamilySplitRequest split = FamilySplitRequest.builder().parentFamilyId("FAM-X").build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateSplit(split, null));
    }

    @Test
    void validateCreate_workflowBlankActionAndEmptyMembers() {
        when(configuration.getIsWorkflowEnabled()).thenReturn(true);
        Family workflowFamily = Family.builder().tenantId("pg.citya").workflow(new Workflow()).build();
        FamilyRequest workflowRequest = FamilyRequest.builder().requestInfo(hofRequestInfo).family(workflowFamily).build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateCreate(workflowRequest));
        Family emptyMembersFamily = Family.builder().tenantId("pg.citya").members(Collections.emptyList()).build();
        FamilyRequest emptyMembersRequest = FamilyRequest.builder().requestInfo(hofRequestInfo).family(emptyMembersFamily).build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateCreate(emptyMembersRequest));
    }

    @Test
    void validateCreate_duplicateMemberUuidAndHeadMismatch() {
        FamilyMember head = FamilyMember.builder().userUuid("hof").isHead(true).relationshipWithHead("SELF").build();
        FamilyMember duplicate = FamilyMember.builder().userUuid("hof").isHead(false).build();
        Family family = Family.builder()
                .tenantId("pg.citya")
                .headUserUuid("wrong-hof")
                .members(new ArrayList<>(List.of(head, duplicate)))
                .build();
        when(familyRepository.findActiveFamilyIdsByMemberUuid("hof")).thenReturn(Collections.emptyList());
        FamilyRequest headMismatchRequest = FamilyRequest.builder().requestInfo(hofRequestInfo).family(family).build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateCreate(headMismatchRequest));
    }

    @Test
    void validateCreate_blankMemberUuidAndCategoryOccupation() {
        FamilyMember head = FamilyMember.builder().userUuid("hof").isHead(true).relationshipWithHead("HEAD").build();
        Family family = Family.builder()
                .tenantId("pg.citya")
                .category("GENERAL")
                .occupation("FARMER")
                .members(new ArrayList<>(List.of(head)))
                .build();
        when(familyRepository.findActiveFamilyIdsByMemberUuid("hof")).thenReturn(Collections.emptyList());
        when(configuration.getMemberVerificationMandatoryForAll()).thenReturn(false);
        assertDoesNotThrow(() -> validator.validateCreate(
                FamilyRequest.builder().requestInfo(hofRequestInfo).family(family).build()));

        Family blankUuidFamily = Family.builder()
                .tenantId("pg.citya")
                .members(new ArrayList<>(List.of(
                        FamilyMember.builder().userUuid("hof").isHead(true).relationshipWithHead("SELF").build(),
                        FamilyMember.builder().isHead(false).build())))
                .build();
        FamilyRequest blankUuidRequest = FamilyRequest.builder().requestInfo(hofRequestInfo).family(blankUuidFamily).build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validateCreate(blankUuidRequest));
    }

    @Test
    void validateMemberProperties_missingRuralIdentifiers() {
        Set<String> seenPropertyIds = new HashSet<>();
        FamilyRequest req = FamilyRequest.builder().requestInfo(hofRequestInfo).build();
        FamilyMember member = FamilyMember.builder().userUuid("hof").build();
        UserProperty rural = UserProperty.builder()
                .localityType("RURAL")
                .ownershipType("INDIVIDUAL")
                .ruralPropertyDetail(RuralPropertyDetail.builder().gramPanchayat(" ").villageName("V").build())
                .build();
        member.setProperties(List.of(rural));
        CustomExceptionTestSupport.assertThrows( () -> ReflectionTestUtils.invokeMethod(validator, "validateMemberProperties",
                member, req, "pg.citya", seenPropertyIds));
    }

    @Test
    void validateUpdate_workflowActionSkipsInactiveCheck() {
        when(configuration.getIsWorkflowEnabled()).thenReturn(true);
        Family existing = Family.builder()
                .familyId("FAM-P")
                .tenantId("pg.citya")
                .headUserUuid("hof")
                .status(FamilyStatus.INACTIVE)
                .build();
        Family update = Family.builder()
                .familyId("FAM-P")
                .workflow(Workflow.builder().action(FamilyConstants.ACTION_APPROVE).build())
                .build();
        FamilyRequest req = FamilyRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("officer").build()).build())
                .family(update)
                .build();
        assertDoesNotThrow(() -> validator.validateUpdate(req, existing));
    }

    @Test
    void validateUpdate_inactiveMemberSkippedForExclusivity() {
        when(configuration.getIsWorkflowEnabled()).thenReturn(false);
        Family existing = Family.builder()
                .familyId("FAM-P")
                .tenantId("pg.citya")
                .headUserUuid("hof")
                .status(FamilyStatus.ACTIVE)
                .build();
        FamilyMember inactive = FamilyMember.builder().userUuid("gone").isHead(false).active(false).relationshipWithHead("SON").build();
        FamilyMember activeHead = FamilyMember.builder().userUuid("hof").isHead(true).active(true).relationshipWithHead("SELF").build();
        Family update = Family.builder().familyId("FAM-P").members(List.of(activeHead, inactive)).build();
        when(familyRepository.findActiveFamilyIdsByMemberUuid("hof")).thenReturn(List.of("FAM-P"));
        when(familyRepository.findActiveFamilyIdsByMemberUuid("gone")).thenReturn(List.of("FAM-OTHER"));
        FamilyRequest req = FamilyRequest.builder().requestInfo(hofRequestInfo).family(update).build();
        assertDoesNotThrow(() -> validator.validateUpdate(req, existing));
    }

    @Test
    void validateSplit_withConfigurationServiceHook() {
        FamilyValidator withCfg = new FamilyValidator(
                familyRepository, fileStoreClient, familyMasterDataService, userClient, familyConfigurationService, configuration);
        parentFamily.setStatus(FamilyStatus.ACTIVE);
        FamilySplitRequest split = FamilySplitRequest.builder()
                .requestInfo(hofRequestInfo)
                .tenantId("pg.citya")
                .parentFamilyId("FAM-P")
                .newFamilyHeadUserUuid("spouse")
                .splittingMemberUserUuids(List.of("spouse"))
                .build();
        assertDoesNotThrow(() -> withCfg.validateSplit(split, parentFamily));
        verify(familyConfigurationService).validateUpyogNativeFamily(hofRequestInfo, "pg.citya");
    }

    private void invokeValidateUserDocument(String tenantId, UserDocument document) {
        ReflectionTestUtils.invokeMethod(validator, "validateUserDocument", tenantId, document);
    }

    private static boolean bool(Object result) {
        return Boolean.TRUE.equals(result);
    }
}