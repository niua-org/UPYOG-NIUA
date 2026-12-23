package org.upyog.family.domain.validator;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.persistence.repository.RequesterDxClient;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.AddMemberRequest;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyRequest;
import org.upyog.family.web.contract.FamilySplitRequest;
import org.upyog.family.web.contract.JoinFamilyRequest;
import org.upyog.family.web.contract.RuralPropertyDetail;
import org.upyog.family.web.contract.UrbanPropertyDetail;
import org.upyog.family.web.contract.UserProperty;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cross-validator matrix for enforced urban property OTP consent on declared URBAN assets.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UrbanPropertyConsentEnforcementTest {

    private static final String PROPERTY_ID = "PG-PT-URBAN-001";
    private static final String TOKEN = "PROP-CONSENT-VALID-TOKEN";
    private static final String TOKEN_ON_DETAIL = "PROP-CONSENT-DETAIL-ONLY";

    @Mock private FamilyRepository familyRepository;
    @Mock private FamilyMasterDataService masterDataService;
    @Mock private RequesterDxClient requesterDxClient;
    @Mock private UserClient userClient;
    @Mock private FileStoreClient fileStoreClient;

    @InjectMocks private FamilyValidator familyValidator;
    @InjectMocks private AddMemberValidator addMemberValidator;
    @InjectMocks private JoinFamilyValidator joinFamilyValidator;

    private RequestInfo systemCaller;
    private Family activeFamily;

    @BeforeEach
    void baseSetup() {
        FamilyValidator.resetCachedWorkflowEnabled();
        systemCaller = RequestInfo.builder()
                .userInfo(User.builder().uuid(FamilyConstants.SYSTEM_USER).build())
                .build();
        FamilyMember head = FamilyMember.builder().userUuid("hof-uuid").isHead(true).active(true).build();
        activeFamily = Family.builder()
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .status(FamilyStatus.ACTIVE)
                .headUserUuid("hof-uuid")
                .members(new ArrayList<>(List.of(head)))
                .build();
        lenient().when(userClient.validateCallerIsVerified(any())).thenReturn(null);
        lenient().when(userClient.validateUserIsVerified(any(), any())).thenReturn(null);
    }

    private static UserProperty urbanPropertyOnDetailOnly() {
        return UserProperty.builder()
                .localityType(FamilyConstants.LOCALITY_TYPE_URBAN)
                .ownershipType("INDIVIDUAL")
                .urbanPropertyDetail(UrbanPropertyDetail.builder()
                        .upyogPropertyId(PROPERTY_ID)
                        .consentToken(TOKEN_ON_DETAIL)
                        .build())
                .build();
    }

    private static UserProperty urbanPropertyOnPropertyLevel() {
        return UserProperty.builder()
                .localityType(FamilyConstants.LOCALITY_TYPE_URBAN)
                .ownershipType("INDIVIDUAL")
                .consentToken(TOKEN)
                .urbanPropertyDetail(UrbanPropertyDetail.builder()
                        .upyogPropertyId(PROPERTY_ID)
                        .build())
                .build();
    }

    private static UserProperty urbanPropertyMissingConsent() {
        return UserProperty.builder()
                .localityType(FamilyConstants.LOCALITY_TYPE_URBAN)
                .ownershipType("INDIVIDUAL")
                .urbanPropertyDetail(UrbanPropertyDetail.builder()
                        .upyogPropertyId(PROPERTY_ID)
                        .build())
                .build();
    }

    private static UserProperty ruralPropertyOnly() {
        return UserProperty.builder()
                .localityType(FamilyConstants.LOCALITY_TYPE_RURAL)
                .ownershipType("INDIVIDUAL")
                .ruralPropertyDetail(RuralPropertyDetail.builder()
                        .gramPanchayat("GP-1")
                        .villageName("Village")
                        .build())
                .build();
    }

    @Nested
    @DisplayName("FamilyValidator (create)")
    class FamilyCreateConsent {

        private Family family;
        private FamilyRequest request;

        @BeforeEach
        void familyCreateSetup() {
            FamilyMember head = FamilyMember.builder()
                    .userUuid("user-head")
                    .relationshipWithHead(FamilyConstants.RELATIONSHIP_SELF)
                    .isHead(true)
                    .active(true)
                    .build();
            family = Family.builder()
                    .tenantId("pg.citya")
                    .headUserUuid("user-head")
                    .status(FamilyStatus.ACTIVE)
                    .members(new ArrayList<>(List.of(head)))
                    .build();
            request = FamilyRequest.builder().requestInfo(systemCaller).family(family).build();
            when(familyRepository.findActiveFamilyIdsByMemberUuid(any())).thenReturn(Collections.emptyList());
        }

        @Test
        void missingConsentToken_throwsPropertyConsentRequired() {
            family.getMembers().get(0).setProperties(Collections.singletonList(urbanPropertyMissingConsent()));
            family.setFamilyAddressPropertyId(PROPERTY_ID);
            CustomException ex = assertThrows(CustomException.class, () -> familyValidator.validateCreate(request));
            assertEquals(FamilyConstants.ERROR_PROPERTY_CONSENT_TOKEN_REQUIRED, ex.getCode());
            verify(userClient, never()).validatePropertyConsentToken(any(), any(), any());
        }

        @Test
        void invalidConsentToken_throwsInvalidPropertyConsent() {
            family.getMembers().get(0).setProperties(Collections.singletonList(urbanPropertyOnPropertyLevel()));
            family.setFamilyAddressPropertyId(PROPERTY_ID);
            when(userClient.validatePropertyConsentToken(eq(PROPERTY_ID), eq(TOKEN), any())).thenReturn(false);
            CustomException ex = assertThrows(CustomException.class, () -> familyValidator.validateCreate(request));
            assertEquals(FamilyConstants.ERROR_INVALID_PROPERTY_CONSENT_TOKEN, ex.getCode());
        }

        @Test
        void validTokenOnUrbanDetail_succeeds() {
            family.getMembers().get(0).setProperties(Collections.singletonList(urbanPropertyOnDetailOnly()));
            family.setFamilyAddressPropertyId(PROPERTY_ID);
            when(userClient.validatePropertyConsentToken(eq(PROPERTY_ID), eq(TOKEN_ON_DETAIL), any())).thenReturn(true);
            assertDoesNotThrow(() -> familyValidator.validateCreate(request));
        }

        @Test
        void ruralProperty_doesNotInvokeConsentValidation() {
            family.getMembers().get(0).setProperties(Collections.singletonList(ruralPropertyOnly()));
            family.setFamilyAddressPropertyId("KHASRA-1");
            assertDoesNotThrow(() -> familyValidator.validateCreate(request));
            verify(userClient, never()).validatePropertyConsentToken(any(), any(), any());
        }

        @Test
        void nullUserClient_throwsUnavailableBeforeConsentCheck() {
            FamilyValidator noClient = new FamilyValidator(familyRepository, fileStoreClient, masterDataService, null);
            family.getMembers().get(0).setProperties(Collections.singletonList(urbanPropertyOnPropertyLevel()));
            family.setFamilyAddressPropertyId(PROPERTY_ID);
            CustomException ex = assertThrows(CustomException.class, () -> noClient.validateCreate(request));
            assertEquals(FamilyConstants.ERROR_INVALID_REQUEST, ex.getCode());
            assertEquals(FamilyConstants.MSG_USER_CLIENT_UNAVAILABLE, ex.getMessage());
        }
    }

    @Nested
    @DisplayName("AddMemberValidator")
    class AddMemberConsent {

        private AddMemberRequest addRequest;

        @BeforeEach
        void addMemberSetup() {
            FamilyMember member = FamilyMember.builder()
                    .userUuid("member-uuid")
                    .relationshipWithHead("SPOUSE")
                    .properties(Collections.singletonList(urbanPropertyOnPropertyLevel()))
                    .build();
            addRequest = AddMemberRequest.builder()
                    .familyId("FAM-1")
                    .tenantId("pg.citya")
                    .requestInfo(systemCaller)
                    .member(member)
                    .consentToken("AADHAAR-CONSENT-OK-123456789")
                    .build();
            when(familyRepository.findActiveFamilyIdsByMemberUuid("member-uuid")).thenReturn(Collections.emptyList());
            when(requesterDxClient.verifyConsentToken(any(), any(), any(), any(), any())).thenReturn(true);
        }

        @Test
        void missingUrbanConsent_throwsPropertyConsentRequired() {
            addRequest.getMember().setProperties(Collections.singletonList(urbanPropertyMissingConsent()));
            CustomException ex = assertThrows(CustomException.class,
                    () -> addMemberValidator.validate(addRequest, activeFamily));
            assertEquals(FamilyConstants.ERROR_PROPERTY_CONSENT_TOKEN_REQUIRED, ex.getCode());
        }

        @Test
        void invalidUrbanConsent_throwsInvalidPropertyConsent() {
            when(userClient.validatePropertyConsentToken(eq(PROPERTY_ID), eq(TOKEN), any())).thenReturn(false);
            CustomException ex = assertThrows(CustomException.class,
                    () -> addMemberValidator.validate(addRequest, activeFamily));
            assertEquals(FamilyConstants.ERROR_INVALID_PROPERTY_CONSENT_TOKEN, ex.getCode());
        }

        @Test
        void validUrbanConsentOnDetail_succeeds() {
            addRequest.getMember().setProperties(Collections.singletonList(urbanPropertyOnDetailOnly()));
            when(userClient.validatePropertyConsentToken(eq(PROPERTY_ID), eq(TOKEN_ON_DETAIL), any())).thenReturn(true);
            assertDoesNotThrow(() -> addMemberValidator.validate(addRequest, activeFamily));
        }

        @Test
        void ruralOnly_skipsConsentValidation() {
            addRequest.getMember().setProperties(Collections.singletonList(ruralPropertyOnly()));
            assertDoesNotThrow(() -> addMemberValidator.validate(addRequest, activeFamily));
            verify(userClient, never()).validatePropertyConsentToken(any(), any(), any());
        }

        @Test
        void nullUserClientAtPropertyLayer_throwsConsentUnavailable() {
            AddMemberValidator noClient = new AddMemberValidator(
                    familyRepository, masterDataService, requesterDxClient, null, null, fileStoreClient);
            FamilyMember member = addRequest.getMember();
            CustomException ex = assertThrows(CustomException.class, () -> ReflectionTestUtils.invokeMethod(
                    noClient, "validateMemberProperties", member, systemCaller, "pg.citya"));
            assertEquals(FamilyConstants.ERROR_INVALID_REQUEST, ex.getCode());
            assertEquals(FamilyConstants.MSG_USER_CLIENT_UNAVAILABLE_FOR_CONSENT, ex.getMessage());
        }
    }

    @Nested
    @DisplayName("JoinFamilyValidator")
    class JoinConsent {

        private JoinFamilyRequest joinRequest;

        @BeforeEach
        void joinSetup() {
            joinRequest = JoinFamilyRequest.builder()
                    .requestInfo(systemCaller)
                    .familyId("FAM-1")
                    .tenantId("pg.citya")
                    .applicantUserUuid("applicant-uuid")
                    .relationshipWithHead("SON")
                    .txnId("OTP-TXN-1")
                    .properties(Collections.singletonList(urbanPropertyOnPropertyLevel()))
                    .build();
            when(familyRepository.findActiveFamilyIdsByMemberUuid("applicant-uuid")).thenReturn(Collections.emptyList());
        }

        @Test
        void missingUrbanConsent_throwsPropertyConsentRequired() {
            joinRequest.setProperties(Collections.singletonList(urbanPropertyMissingConsent()));
            CustomException ex = assertThrows(CustomException.class,
                    () -> joinFamilyValidator.validate(joinRequest, activeFamily));
            assertEquals(FamilyConstants.ERROR_PROPERTY_CONSENT_TOKEN_REQUIRED, ex.getCode());
        }

        @Test
        void invalidUrbanConsent_throwsInvalidPropertyConsent() {
            when(userClient.validatePropertyConsentToken(eq(PROPERTY_ID), eq(TOKEN), any())).thenReturn(false);
            CustomException ex = assertThrows(CustomException.class,
                    () -> joinFamilyValidator.validate(joinRequest, activeFamily));
            assertEquals(FamilyConstants.ERROR_INVALID_PROPERTY_CONSENT_TOKEN, ex.getCode());
        }

        @Test
        void validUrbanConsent_succeeds() {
            when(userClient.validatePropertyConsentToken(eq(PROPERTY_ID), eq(TOKEN), any())).thenReturn(true);
            assertDoesNotThrow(() -> joinFamilyValidator.validate(joinRequest, activeFamily));
        }

        @Test
        void ruralOnly_skipsConsentValidation() {
            joinRequest.setProperties(Collections.singletonList(ruralPropertyOnly()));
            assertDoesNotThrow(() -> joinFamilyValidator.validate(joinRequest, activeFamily));
            verify(userClient, never()).validatePropertyConsentToken(any(), any(), any());
        }

        @Test
        void nullUserClientAtPropertyLayer_throwsConsentUnavailable() {
            JoinFamilyValidator withoutClient = new JoinFamilyValidator(
                    familyRepository, masterDataService, requesterDxClient, null, null, fileStoreClient);
            CustomException ex = assertThrows(CustomException.class, () -> ReflectionTestUtils.invokeMethod(
                    withoutClient, "validateProperties", joinRequest, "pg.citya"));
            assertEquals(FamilyConstants.ERROR_INVALID_REQUEST, ex.getCode());
            assertEquals(FamilyConstants.MSG_USER_CLIENT_UNAVAILABLE_FOR_CONSENT, ex.getMessage());
        }
    }

    @Nested
    @DisplayName("Split flow")
    class SplitDoesNotRevalidatePropertyConsent {

        @Test
        void validateSplit_doesNotCallPropertyConsentValidation() {
            when(userClient.validateUserIsVerified(eq("hof-uuid"), any())).thenReturn(null);
            FamilyMember spouse = FamilyMember.builder().userUuid("spouse-uuid").isHead(false).active(true).build();
            activeFamily.getMembers().add(spouse);
            FamilySplitRequest split = FamilySplitRequest.builder()
                    .requestInfo(systemCaller)
                    .tenantId("pg.citya")
                    .parentFamilyId("FAM-1")
                    .newFamilyHeadUserUuid("spouse-uuid")
                    .splittingMemberUserUuids(List.of("spouse-uuid"))
                    .build();
            assertDoesNotThrow(() -> familyValidator.validateSplit(split, activeFamily));
            verify(userClient, never()).validatePropertyConsentToken(any(), any(), any());
        }
    }
}