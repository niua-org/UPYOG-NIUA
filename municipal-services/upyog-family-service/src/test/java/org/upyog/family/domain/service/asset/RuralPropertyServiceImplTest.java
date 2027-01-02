package org.upyog.family.domain.service.asset;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.upyog.family.domain.model.asset.PropertyOwner;
import org.upyog.family.domain.model.asset.RuralPropertyDetail;
import org.upyog.family.domain.model.asset.UserProperty;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.UserPropertyRepository;
import org.upyog.family.persistence.repository.FamilyDocumentRepository;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.web.contract.asset.RuralPropertyRequest;
import org.upyog.family.web.contract.asset.RuralPropertySearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

/**
 * Unit tests verifying business validations, security boundaries, and persistence workflows in {@link RuralPropertyServiceImpl}.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
class RuralPropertyServiceImplTest {

    private UserPropertyRepository propertyRepository;
    private UserClient userClient;
    private IdGenRepository idGenRepository;
    private FamilyRepository familyRepository;
    private FamilyDocumentRepository familyDocumentRepository;
    private AssetAuthorizationService assetAuthorizationService;
    private RuralPropertyServiceImpl ruralPropertyService;

    private static final String TEST_USER_UUID = "citizen-uuid-001";
    private static final String TEST_MEMBER_UUID = "member-uuid-002";
    private static final String TEST_PROPERTY_ID = "prop-rural-001";
    private static final String TEST_TENANT_ID = "pg.citya";
    private static final String TEST_OPERATOR_UUID = "operator-uuid-555";
    private static final Long TEST_OPERATOR_ID = 50L;

    @BeforeEach
    void setUp() {
        propertyRepository = mock(UserPropertyRepository.class);
        userClient = mock(UserClient.class);
        idGenRepository = mock(IdGenRepository.class);
        familyRepository = mock(FamilyRepository.class);
        familyDocumentRepository = mock(FamilyDocumentRepository.class);

        assetAuthorizationService = new AssetAuthorizationService(userClient, familyRepository,
                org.upyog.family.config.FamilyConfiguration.builder()
                        .assetPrivilegedRoles("EMPLOYEE")
                        .stateLevelTenantId("pg")
                        .build(),
                familyDocumentRepository);

        ruralPropertyService = new RuralPropertyServiceImpl(
                propertyRepository,
                idGenRepository,
                assetAuthorizationService
        );
    }


    private void stubCitizenExists(String uuid) {
        when(userClient.searchUsersByUuids(any(), any()))
                .thenReturn(Collections.singletonMap(uuid, CitizenProfile.builder().uuid(uuid).build()));
    }

    private void stubHeadOfFamily(String headUuid, String memberUuid, boolean isHof) {
        if (isHof) {
            Family fam = Family.builder()
                    .headUserUuid(headUuid)
                    .members(Collections.singletonList(FamilyMember.builder().userUuid(memberUuid).active(true).build()))
                    .build();
            when(familyRepository.search(any(FamilySearchCriteria.class))).thenReturn(Collections.singletonList(fam));
        } else {
            when(familyRepository.search(any(FamilySearchCriteria.class))).thenReturn(Collections.emptyList());
        }
    }

    private RequestInfo createTestRequestInfo() {
        org.egov.common.contract.request.User userInfo = org.egov.common.contract.request.User.builder()
                .uuid(TEST_OPERATOR_UUID)
                .id(TEST_OPERATOR_ID)
                .type("EMPLOYEE")
                .roles(Collections.singletonList(org.egov.common.contract.request.Role.builder().code("EMPLOYEE").name("Employee").build()))
                .build();
        return RequestInfo.builder()
                .userInfo(userInfo)
                .build();
    }

    private RequestInfo createCitizenRequestInfo(String citizenUuid) {
        org.egov.common.contract.request.User userInfo = org.egov.common.contract.request.User.builder()
                .uuid(citizenUuid)
                .id(101L)
                .type("CITIZEN")
                .roles(Collections.singletonList(org.egov.common.contract.request.Role.builder().code("CITIZEN").name("Citizen").build()))
                .build();
        return RequestInfo.builder()
                .userInfo(userInfo)
                .build();
    }

    @Test
    @DisplayName("Should create rural property successfully when valid request is provided")
    void testCreateRuralProperty_Success() {
        stubCitizenExists(TEST_USER_UUID);

        RuralPropertyDetail ruralDetail = RuralPropertyDetail.builder()
                .gramPanchayat("Rampur")
                .villageName("Fatehpur")
                .surveyNumber("KHASRA-102")
                .propertyType("RESIDENTIAL")
                .propertyUsage("SELF_OCCUPIED")
                .build();

        PropertyOwner jointOwner = PropertyOwner.builder()
                .ownerType("JOINT_OWNER")
                .userUuid("joint-user-002")
                .build();

        UserDocument doc = UserDocument.builder()
                .filestoreId("file-uuid-123")
                .documentType("LAND_TITLE")
                .build();

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(ruralDetail)
                .document(doc)
                .owners(Collections.singletonList(jointOwner))
                .build();

        when(idGenRepository.generateRuralPropertyId(any(RequestInfo.class), eq(TEST_TENANT_ID)))
                .thenReturn("PG-RP-2026-11-16-000001");

        UserProperty created = ruralPropertyService.createRuralProperty(request);

        assertNotNull(created);
        assertNotNull(created.getId());
        assertEquals(TEST_USER_UUID, created.getUserUuid());
        assertEquals(AssetConstants.STATUS_ACTIVE_UPPERCASE, created.getStatus());

        ArgumentCaptor<UserProperty> propCaptor = ArgumentCaptor.forClass(UserProperty.class);
        verify(propertyRepository, times(1)).saveProperty(propCaptor.capture());
        UserProperty savedProp = propCaptor.getValue();
        assertNotNull(savedProp.getRuralPropertyDetail());
        assertEquals("PG-RP-2026-11-16-000001", savedProp.getRuralPropertyDetail().getPropertyId());
        assertEquals(1, savedProp.getOwners().size());
        assertNotNull(savedProp.getDocumentId());
        assertNotNull(savedProp.getDocument());
        assertEquals(TEST_OPERATOR_UUID, savedProp.getDocument().getCreatedBy());
        assertEquals(TEST_OPERATOR_UUID, savedProp.getDocument().getLastModifiedBy());
        assertEquals(AssetConstants.DOC_REF_TYPE_PROPERTY, savedProp.getDocument().getReferenceType());
    }

    @Test
    @DisplayName("Should generate rural property ID via IdGen when IdGenRepository is available")
    void testCreateRuralProperty_WithIdGen_GeneratesPropertyId() {
        IdGenRepository idGenRepositoryMock = mock(IdGenRepository.class);
        RuralPropertyServiceImpl serviceWithIdGen = new RuralPropertyServiceImpl(
                propertyRepository,
                idGenRepositoryMock,
                assetAuthorizationService
        );

        stubCitizenExists(TEST_USER_UUID);
        when(idGenRepositoryMock.generateRuralPropertyId(any(RequestInfo.class), eq(TEST_TENANT_ID)))
                .thenReturn("PG-RP-2026-11-16-000001");

        RuralPropertyDetail ruralDetail = RuralPropertyDetail.builder()
                .gramPanchayat("Rampur")
                .villageName("Fatehpur")
                .surveyNumber("KHASRA-102")
                .build();

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(ruralDetail)
                .build();

        UserProperty created = serviceWithIdGen.createRuralProperty(request);

        assertNotNull(created);
        ArgumentCaptor<UserProperty> propCaptor = ArgumentCaptor.forClass(UserProperty.class);
        verify(propertyRepository).saveProperty(propCaptor.capture());
        assertEquals("PG-RP-2026-11-16-000001", propCaptor.getValue().getRuralPropertyDetail().getPropertyId());
    }

    @Test
    @DisplayName("Should throw CustomException when IdGen fails during property creation")
    void testCreateRuralProperty_IdGenFailure_ThrowsCustomException() {
        stubCitizenExists(TEST_USER_UUID);
        when(idGenRepository.generateRuralPropertyId(any(RequestInfo.class), eq(TEST_TENANT_ID)))
                .thenThrow(new CustomException("IDGEN_ERROR", "IdGen connection refused"));

        RuralPropertyDetail ruralDetail = RuralPropertyDetail.builder()
                .gramPanchayat("Rampur")
                .villageName("Fatehpur")
                .surveyNumber("KHASRA-102")
                .build();

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(ruralDetail)
                .build();

        CustomExceptionTestSupport.assertThrows( () -> ruralPropertyService.createRuralProperty(request));
    }

    @Test
    @DisplayName("Should deduplicate by existing propertyId when propertyId is explicitly provided")
    void testCreateRuralProperty_DeduplicationByPropertyId() {
        stubCitizenExists(TEST_USER_UUID);

        String existingRecordId = "existing-prop-uuid-999";
        when(propertyRepository.findRuralPropertyIdByPropertyId(TEST_USER_UUID, "PG-RP-2026-11-16-000001"))
                .thenReturn(existingRecordId);

        RuralPropertyDetail ruralDetail = RuralPropertyDetail.builder()
                .propertyId("PG-RP-2026-11-16-000001")
                .gramPanchayat("Rampur")
                .villageName("Fatehpur")
                .surveyNumber("KHASRA-102")
                .build();

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(ruralDetail)
                .build();

        UserProperty hydratedReturn = UserProperty.builder()
                .id(existingRecordId)
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralPropertyDetail(ruralDetail)
                .build();
        when(propertyRepository.findRuralPropertyById(existingRecordId)).thenReturn(hydratedReturn);

        UserProperty created = ruralPropertyService.createRuralProperty(request);

        assertNotNull(created);
        ArgumentCaptor<UserProperty> propCaptor = ArgumentCaptor.forClass(UserProperty.class);
        verify(propertyRepository).saveProperty(propCaptor.capture());
        assertEquals(existingRecordId, propCaptor.getValue().getId());
    }

    @Test
    @DisplayName("Should throw CustomException when userUuid is missing during creation")
    void testCreateRuralProperty_MissingUserUuid() {
        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(RuralPropertyDetail.builder().gramPanchayat("GP").villageName("V").build())
                .build();

        CustomException ex = CustomExceptionTestSupport.assertThrows( () -> ruralPropertyService.createRuralProperty(request));
        assertEquals(AssetConstants.ERROR_USER_UUID_REQUIRED, ex.getCode());
    }

    @Test
    @DisplayName("Should throw CustomException when citizen does not exist in eg_user")
    void testCreateRuralProperty_CitizenNotFound() {
        when(userClient.searchUsersByUuids(any(), any())).thenReturn(Collections.emptyMap());

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .userUuid("unknown-uuid")
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(RuralPropertyDetail.builder().gramPanchayat("GP").villageName("V").build())
                .build();

        CustomException ex = CustomExceptionTestSupport.assertThrows( () -> ruralPropertyService.createRuralProperty(request));
        assertEquals(AssetConstants.ERROR_USER_NOT_FOUND, ex.getCode());
    }

    @Test
    @DisplayName("Should throw CustomException when Gram Panchayat or Village Name is missing")
    void testCreateRuralProperty_MissingMandatoryRuralFields() {
        stubCitizenExists(TEST_USER_UUID);

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(RuralPropertyDetail.builder().gramPanchayat("GP").villageName(null).build())
                .build();

        CustomException ex = CustomExceptionTestSupport.assertThrows( () -> ruralPropertyService.createRuralProperty(request));
        assertEquals(AssetConstants.ERROR_RURAL_PROPERTY_MANDATORY_FIELDS, ex.getCode());
    }

    @Test
    @DisplayName("Should update existing rural property and enforce ownership boundary")
    void testUpdateRuralProperty_Success() {
        UserProperty existing = UserProperty.builder()
                .id(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .localityType(AssetConstants.LOCALITY_TYPE_RURAL)
                .status(AssetConstants.STATUS_ACTIVE_UPPERCASE)
                .ruralPropertyDetail(RuralPropertyDetail.builder()
                        .propertyRecordId(TEST_PROPERTY_ID)
                        .propertyId("PG-RP-2026-11-17-000001")
                        .gramPanchayat("Old GP")
                        .villageName("Old Village")
                        .build())
                .build();

        when(propertyRepository.findRuralPropertyById(TEST_PROPERTY_ID)).thenReturn(existing);

        RuralPropertyRequest updateRequest = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .propertyId(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .ruralProperty(RuralPropertyDetail.builder()
                        .gramPanchayat("New GP")
                        .villageName("New Village")
                        .surveyNumber("KHASRA-UPDATED")
                        .build())
                .build();

        UserProperty updated = ruralPropertyService.updateRuralProperty(updateRequest);

        assertNotNull(updated);
        ArgumentCaptor<UserProperty> propCaptor = ArgumentCaptor.forClass(UserProperty.class);
        verify(propertyRepository, times(1)).saveProperty(propCaptor.capture());
        assertEquals("KHASRA-UPDATED", propCaptor.getValue().getRuralPropertyDetail().getSurveyNumber());
    }

    @Test
    @DisplayName("Should reject update if property belongs to a different citizen")
    void testUpdateRuralProperty_UnauthorizedCrossUserAccess() {
        UserProperty existing = UserProperty.builder()
                .id(TEST_PROPERTY_ID)
                .userUuid("different-citizen-uuid")
                .build();

        when(propertyRepository.findRuralPropertyById(TEST_PROPERTY_ID)).thenReturn(existing);

        RuralPropertyRequest updateRequest = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .propertyId(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .ruralProperty(RuralPropertyDetail.builder().gramPanchayat("GP").villageName("V").build())
                .build();

        CustomException ex = CustomExceptionTestSupport.assertThrows( () -> ruralPropertyService.updateRuralProperty(updateRequest));
        assertEquals(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, ex.getCode());
        verify(propertyRepository, never()).saveProperty(any());
    }

    @Test
    @DisplayName("Should search rural properties matching query filters")
    void testSearchRuralProperties_Success() {
        RuralPropertySearchCriteria criteria = RuralPropertySearchCriteria.builder()
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .build();

        UserProperty mockProp = UserProperty.builder()
                .id(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .status(AssetConstants.STATUS_ACTIVE_UPPERCASE)
                .build();

        when(propertyRepository.searchRuralProperties(any(RuralPropertySearchCriteria.class)))
                .thenReturn(Collections.singletonList(mockProp));

        List<UserProperty> results = ruralPropertyService.searchRuralProperties(criteria, createTestRequestInfo());

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals(TEST_PROPERTY_ID, results.get(0).getId());
    }

    @Test
    @DisplayName("Should reject search when no query filters are specified")
    void testSearchRuralProperties_EmptyCriteria() {
        RuralPropertySearchCriteria criteria = new RuralPropertySearchCriteria();

        RequestInfo requestInfo = createTestRequestInfo();
        CustomException ex = CustomExceptionTestSupport.assertThrows(
                () -> ruralPropertyService.searchRuralProperties(criteria, requestInfo));
        assertEquals(AssetConstants.ERROR_INVALID_SEARCH_CRITERIA, ex.getCode());
    }

    @Test
    @DisplayName("Should soft-deactivate rural property and mark status as INACTIVE")
    void testDeleteRuralProperty_Success() {
        UserProperty existing = UserProperty.builder()
                .id(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .status(AssetConstants.STATUS_ACTIVE_UPPERCASE)
                .build();

        UserProperty deactivated = UserProperty.builder()
                .id(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .status(AssetConstants.STATUS_INACTIVE_UPPERCASE)
                .build();

        when(propertyRepository.findRuralPropertyById(TEST_PROPERTY_ID))
                .thenReturn(existing)
                .thenReturn(deactivated);

        when(propertyRepository.updatePropertyStatus(eq(TEST_PROPERTY_ID), eq(TEST_USER_UUID),
                eq(AssetConstants.STATUS_INACTIVE_UPPERCASE), any(String.class))).thenReturn(true);

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createTestRequestInfo())
                .propertyId(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .build();

        UserProperty result = ruralPropertyService.deleteRuralProperty(request);

        assertNotNull(result);
        assertEquals(AssetConstants.STATUS_INACTIVE_UPPERCASE, result.getStatus());

        ArgumentCaptor<String> statusCaptor = ArgumentCaptor.forClass(String.class);
        verify(propertyRepository, times(1)).updatePropertyStatus(
                eq(TEST_PROPERTY_ID),
                eq(TEST_USER_UUID),
                statusCaptor.capture(),
                any(String.class)
        );
        assertEquals(AssetConstants.STATUS_INACTIVE_UPPERCASE, statusCaptor.getValue());
    }

    @Test
    @DisplayName("Should reject deactivation when property belongs to a different citizen")
    void testDeactivateRuralProperty_UnauthorizedCrossUserAccess() {
        UserProperty existing = UserProperty.builder()
                .id(TEST_PROPERTY_ID)
                .userUuid("other-user-uuid")
                .build();

        when(propertyRepository.findRuralPropertyById(TEST_PROPERTY_ID)).thenReturn(existing);

        RequestInfo requestInfo = createTestRequestInfo();
        CustomException ex = CustomExceptionTestSupport.assertThrows(
                () -> ruralPropertyService.deactivateRuralProperty(TEST_PROPERTY_ID, TEST_USER_UUID, requestInfo));
        assertEquals(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, ex.getCode());
        verify(propertyRepository, never()).updatePropertyStatus(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Should throw CustomException when userInfo is absent during creation")
    void testCreateRuralProperty_CallerMissing() {
        stubCitizenExists(TEST_USER_UUID);

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(new RequestInfo()) // Missing userInfo
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(RuralPropertyDetail.builder()
                        .gramPanchayat("GP")
                        .villageName("Village")
                        .build())
                .build();

        CustomException ex = CustomExceptionTestSupport.assertThrows( () -> ruralPropertyService.createRuralProperty(request));
        assertEquals(AssetConstants.ERROR_CALLER_INFO_REQUIRED, ex.getCode());
    }

    @Test
    @DisplayName("Should throw CustomException when userInfo is absent during update")
    void testUpdateRuralProperty_CallerMissing() {
        UserProperty existing = UserProperty.builder()
                .id(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .build();
        when(propertyRepository.findRuralPropertyById(TEST_PROPERTY_ID)).thenReturn(existing);

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(new RequestInfo())
                .propertyId(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .ruralProperty(RuralPropertyDetail.builder().gramPanchayat("GP").villageName("V").build())
                .build();

        CustomException ex = CustomExceptionTestSupport.assertThrows( () -> ruralPropertyService.updateRuralProperty(request));
        assertEquals(AssetConstants.ERROR_CALLER_INFO_REQUIRED, ex.getCode());
    }

    @Test
    @DisplayName("Should throw CustomException when userInfo is absent during deactivation")
    void testDeactivateRuralProperty_CallerMissing() {
        UserProperty existing = UserProperty.builder()
                .id(TEST_PROPERTY_ID)
                .userUuid(TEST_USER_UUID)
                .build();
        when(propertyRepository.findRuralPropertyById(TEST_PROPERTY_ID)).thenReturn(existing);

        RequestInfo callerInfo = new RequestInfo();
        CustomException ex = CustomExceptionTestSupport.assertThrows(
                () -> ruralPropertyService.deactivateRuralProperty(TEST_PROPERTY_ID, TEST_USER_UUID, callerInfo));
        assertEquals(AssetConstants.ERROR_CALLER_INFO_REQUIRED, ex.getCode());
    }

    @Test
    @DisplayName("Should permit citizen to create own rural property")
    void testCreateRuralProperty_CitizenSelfAccess_Success() {
        stubCitizenExists(TEST_USER_UUID);
        when(idGenRepository.generateRuralPropertyId(any(), any())).thenReturn("PG-RP-2026-11-17-000001");

        RuralPropertyDetail ruralDetail = RuralPropertyDetail.builder()
                .gramPanchayat("Rampur").villageName("Fatehpur").build();

        UserProperty hydratedReturn = UserProperty.builder()
                .id(TEST_PROPERTY_ID).userUuid(TEST_USER_UUID).tenantId(TEST_TENANT_ID)
                .status(AssetConstants.STATUS_ACTIVE_UPPERCASE).build();
        when(propertyRepository.findRuralPropertyById(any(String.class))).thenReturn(hydratedReturn);

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createCitizenRequestInfo(TEST_USER_UUID))
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(ruralDetail)
                .build();

        UserProperty created = ruralPropertyService.createRuralProperty(request);
        assertNotNull(created);
        assertEquals(TEST_USER_UUID, created.getUserUuid());
    }

    @Test
    @DisplayName("Should permit Head of Family to create rural property for household member")
    void testCreateRuralProperty_HeadOfFamily_Success() {
        stubCitizenExists(TEST_MEMBER_UUID);
        stubHeadOfFamily(TEST_USER_UUID, TEST_MEMBER_UUID, true);
        when(idGenRepository.generateRuralPropertyId(any(), any())).thenReturn("PG-RP-2026-11-17-000002");

        RuralPropertyDetail ruralDetail = RuralPropertyDetail.builder()
                .gramPanchayat("Rampur").villageName("Fatehpur").build();

        UserProperty hydratedReturn = UserProperty.builder()
                .id(TEST_PROPERTY_ID).userUuid(TEST_MEMBER_UUID).tenantId(TEST_TENANT_ID)
                .status(AssetConstants.STATUS_ACTIVE_UPPERCASE).build();
        when(propertyRepository.findRuralPropertyById(any(String.class))).thenReturn(hydratedReturn);

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createCitizenRequestInfo(TEST_USER_UUID))
                .userUuid(TEST_MEMBER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(ruralDetail)
                .build();

        UserProperty created = ruralPropertyService.createRuralProperty(request);
        assertNotNull(created);
        assertEquals(TEST_MEMBER_UUID, created.getUserUuid());
    }

    @Test
    @DisplayName("Should reject rural property creation when citizen caller is NOT Head of Family")
    void testCreateRuralProperty_UnauthorizedCitizen_ThrowsException() {
        stubHeadOfFamily(TEST_USER_UUID, "stranger-uuid", false);

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createCitizenRequestInfo(TEST_USER_UUID))
                .userUuid("stranger-uuid")
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(RuralPropertyDetail.builder().gramPanchayat("GP").villageName("V").build())
                .build();

        CustomException ex = CustomExceptionTestSupport.assertThrows( () -> ruralPropertyService.createRuralProperty(request));
        assertEquals(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, ex.getCode());
    }

    @Test
    @DisplayName("Should auto-scope unconstrained citizen rural property search to caller UUID")
    void testSearchRuralProperties_CitizenSelfSearch_AutoScoped() {
        RuralPropertySearchCriteria criteria = RuralPropertySearchCriteria.builder()
                .tenantId(TEST_TENANT_ID)
                .build();

        when(propertyRepository.searchRuralProperties(any(RuralPropertySearchCriteria.class)))
                .thenAnswer(invocation -> {
                    RuralPropertySearchCriteria passed = invocation.getArgument(0);
                    assertEquals(TEST_USER_UUID, passed.getUserUuid());
                    return Collections.singletonList(UserProperty.builder().id(TEST_PROPERTY_ID).userUuid(TEST_USER_UUID).build());
                });

        List<UserProperty> results = ruralPropertyService.searchRuralProperties(criteria, createCitizenRequestInfo(TEST_USER_UUID));
        assertNotNull(results);
        assertEquals(1, results.size());
    }

    @Test
    @DisplayName("Should pass pagination limit and offset parameters to repository during rural property search")
    void testSearchRuralProperties_PaginationParametersPassed() {
        RuralPropertySearchCriteria criteria = RuralPropertySearchCriteria.builder()
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .limit(25)
                .offset(10)
                .build();

        when(propertyRepository.searchRuralProperties(any(RuralPropertySearchCriteria.class)))
                .thenAnswer(invocation -> {
                    RuralPropertySearchCriteria passed = invocation.getArgument(0);
                    assertEquals(25, passed.getLimit());
                    assertEquals(10, passed.getOffset());
                    return Collections.emptyList();
                });

        List<UserProperty> results = ruralPropertyService.searchRuralProperties(criteria, createCitizenRequestInfo(TEST_USER_UUID));
        assertNotNull(results);
        verify(propertyRepository).searchRuralProperties(any(RuralPropertySearchCriteria.class));
    }

    @Test
    @DisplayName("Should allow privileged employee caller to search rural properties without citizen userUuid scoping")
    void testSearchRuralProperties_EmployeeCaller_AllowedWithoutUserUuid() {
        RuralPropertySearchCriteria criteria = RuralPropertySearchCriteria.builder()
                .tenantId(TEST_TENANT_ID)
                .gramPanchayat("Rampur")
                .limit(50)
                .offset(0)
                .build();

        when(propertyRepository.searchRuralProperties(any(RuralPropertySearchCriteria.class)))
                .thenReturn(Collections.emptyList());

        List<UserProperty> results = ruralPropertyService.searchRuralProperties(criteria, createTestRequestInfo());
        assertNotNull(results);
        verify(propertyRepository).searchRuralProperties(criteria);
    }

    @Test
    @DisplayName("Should ignore client-supplied property record ID during create to prevent hijacking foreign records")
    void testCreateRuralProperty_IgnoresClientSuppliedId() {
        stubCitizenExists(TEST_USER_UUID);
        when(idGenRepository.generateRuralPropertyId(any(), any())).thenReturn("PG-RP-2026-11-17-000099");

        RuralPropertyDetail ruralDetail = RuralPropertyDetail.builder()
                .id("foreign-prop-id-attacker-supplied")
                .propertyRecordId("foreign-prop-id-attacker-supplied")
                .gramPanchayat("GP")
                .villageName("Village")
                .build();

        RuralPropertyRequest request = RuralPropertyRequest.builder()
                .requestInfo(createCitizenRequestInfo(TEST_USER_UUID))
                .propertyId("foreign-prop-id-attacker-supplied")
                .userUuid(TEST_USER_UUID)
                .tenantId(TEST_TENANT_ID)
                .ruralProperty(ruralDetail)
                .build();

        ruralPropertyService.createRuralProperty(request);

        ArgumentCaptor<UserProperty> propCaptor = ArgumentCaptor.forClass(UserProperty.class);
        verify(propertyRepository).saveProperty(propCaptor.capture());
        assertNotEquals("foreign-prop-id-attacker-supplied", propCaptor.getValue().getId());
        assertNotEquals("foreign-prop-id-attacker-supplied", propCaptor.getValue().getRuralPropertyDetail().resolvePropertyRecordId());
        assertEquals(TEST_USER_UUID, propCaptor.getValue().getRuralPropertyDetail().getUserUuid());
    }
}
