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
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.service.config.FamilyConfigurationService;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.persistence.repository.RequesterDxClient;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.web.contract.*;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AddMemberValidatorBranchCoverageTest {

    @Mock private FamilyRepository familyRepository;
    @Mock private FamilyMasterDataService masterDataService;
    @Mock private RequesterDxClient requesterDxClient;
    @Mock private UserClient userClient;
    @Mock private FamilyConfigurationService familyConfigurationService;
    @Mock private FileStoreClient fileStoreClient;

    private AddMemberValidator validator;
    private Family family;
    private RequestInfo hofRi;

    @BeforeEach
    void setUp() {
        validator = new AddMemberValidator(familyRepository, masterDataService, requesterDxClient, userClient,
                familyConfigurationService, fileStoreClient);
        when(fileStoreClient.validateFileExists(anyString(), anyString())).thenReturn(true);
        when(requesterDxClient.verifyConsentToken(anyString(), anyString(), anyString(), anyString(), any())).thenReturn(true);
        when(userClient.validatePropertyConsentToken(anyString(), anyString(), any())).thenReturn(true);
        family = Family.builder().familyId("F1").tenantId("pg").status(FamilyStatus.ACTIVE).headUserUuid("hof")
                .members(List.of(FamilyMember.builder().userUuid("hof").isHead(true).active(true).build())).build();
        hofRi = RequestInfo.builder().userInfo(User.builder().uuid("hof").build()).build();
    }

    @Test
    void legacyConstructors_compile() {
        assertNotNull(new AddMemberValidator(familyRepository, masterDataService, requesterDxClient, userClient,
                familyConfigurationService, fileStoreClient));
    }

    @Test
    void validate_earlyFailureBranches() {
        AddMemberRequest req = AddMemberRequest.builder().familyId("F1").tenantId("pg").requestInfo(hofRi).build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, null));
        Family mergedFamily = Family.builder().status(FamilyStatus.MERGED).build();
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, mergedFamily));
        RequestInfo nonHof = RequestInfo.builder().userInfo(User.builder().uuid("other").build()).build();
        req.setRequestInfo(nonHof);
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));
        req.setRequestInfo(hofRi);
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family)); // null member
    }

    @Test
    void validate_mergeAssetsFromRequestAndDemographics() {
        AddMemberRequest req = AddMemberRequest.builder()
                .familyId("F1").tenantId("pg").requestInfo(hofRi)
                .citizenDetails(CitizenProfile.builder().name("N").mobileNumber("9999999999").gender("M").dob(1L).photo("p").uuid("u-new").build())
                .properties(List.of(UserProperty.builder().localityType("RURAL").ownershipType("OWNED")
                        .ruralPropertyDetail(RuralPropertyDetail.builder().gramPanchayat("GP").villageName("V").propertyType("P").propertyUsage("U").build()).build()))
                .incomes(List.of(UserIncomeDetail.builder().sourceOfIncome("S").build()))
                .vehicles(List.of(UserVehicleDetail.builder().vehicleNumber("DL01").vehicleType("CAR").fuelType("PETROL").build()))
                .relationshipWithHead("SON")
                .consentToken("CONSENT-TOKEN-OK-1234567890")
                .member(FamilyMember.builder().build())
                .build();
        when(familyRepository.findActiveFamilyIdsByMemberUuid(anyString())).thenReturn(Collections.emptyList());
        assertDoesNotThrow(() -> validator.validate(req, family));
        assertEquals("N", req.getMember().getName());
    }

    @Test
    void validate_consentAndMembershipRules() {
        FamilyMember member = FamilyMember.builder().relationshipWithHead("CHILD").mobileNumber("9876543210").build();
        AddMemberRequest req = AddMemberRequest.builder().familyId("F1").tenantId("pg").requestInfo(hofRi).member(member).build();
        assertDoesNotThrow(() -> validator.validate(req, family));

        member.setRelationshipWithHead("SON");
        member.setUserUuid("dup");
        family.setMembers(new java.util.ArrayList<>(List.of(
                FamilyMember.builder().userUuid("hof").isHead(true).active(true).build(),
                FamilyMember.builder().userUuid("dup").active(true).build())));
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));

        family.setMembers(List.of(FamilyMember.builder().userUuid("hof").isHead(true).active(true).build()));
        member.setUserUuid("other");
        member.setIsHead(true);
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));

        when(familyRepository.findActiveFamilyIdsByMemberUuid("other")).thenReturn(List.of("F-OTHER"));
        member.setIsHead(false);
        member.setConsentToken("tok");
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));
    }

    @Test
    void validate_propertyIncomeVehicle_privateBranches() {
        FamilyMember member = FamilyMember.builder().userUuid("m1").relationshipWithHead("SON").consentToken("tok-long-12345").build();
        AddMemberRequest req = AddMemberRequest.builder().familyId("F1").tenantId("pg").requestInfo(hofRi).member(member).build();
        when(familyRepository.findActiveFamilyIdsByMemberUuid(anyString())).thenReturn(Collections.emptyList());

        member.setProperties(List.of(UserProperty.builder().localityType("").build()));
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));

        member.setProperties(List.of(UserProperty.builder().localityType("RURAL").ownershipType("OWNED")
                .ruralPropertyDetail(RuralPropertyDetail.builder().gramPanchayat("").villageName("V").build()).build()));
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));

        member.setProperties(List.of(UserProperty.builder().localityType("URBAN").ownershipType("OWNED")
                .urbanPropertyDetail(UrbanPropertyDetail.builder().upyogPropertyId("PT-1").build()).build()));
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));

        member.setProperties(List.of(UserProperty.builder().localityType("URBAN").ownershipType("OWNED")
                .consentToken("consent").urbanPropertyDetail(UrbanPropertyDetail.builder().upyogPropertyId("PT-1").consentToken("c2").build()).build()));
        when(userClient.validatePropertyConsentToken(eq("PT-1"), anyString(), any())).thenReturn(false);
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));

        member.setProperties(List.of(UserProperty.builder().localityType("INVALID").ownershipType("OWNED").build()));
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));

        member.setProperties(null);
        member.setVehicles(List.of(UserVehicleDetail.builder().vehicleNumber("").build()));
        CustomExceptionTestSupport.assertThrows( () -> validator.validate(req, family));

        ReflectionTestUtils.invokeMethod(validator, "validateUserDocument", "pg", UserDocument.builder().filestoreId("f").build());
        ReflectionTestUtils.invokeMethod(validator, "validateCitizenDetails",
                FamilyMember.builder().citizenDetails(CitizenProfile.builder().caste("OBC").build()).build(),
                hofRi, "pg");
        when(fileStoreClient.validateFileExists(anyString(), anyString())).thenReturn(false);
        UserDocument missingDocument = UserDocument.builder().filestoreId("missing").build();
        CustomExceptionTestSupport.assertThrows(() -> invokeValidateUserDocument("pg", missingDocument));
    }

    private void invokeValidateUserDocument(String tenantId, UserDocument document) {
        ReflectionTestUtils.invokeMethod(validator, "validateUserDocument", tenantId, document);
    }
}
