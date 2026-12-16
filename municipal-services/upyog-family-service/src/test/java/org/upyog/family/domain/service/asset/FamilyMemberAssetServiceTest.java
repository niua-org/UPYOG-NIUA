package org.upyog.family.domain.service.asset;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.family.domain.model.asset.PropertyOwner;
import org.upyog.family.domain.model.asset.RuralPropertyDetail;
import org.upyog.family.domain.model.asset.UrbanPropertyDetail;
import org.upyog.family.domain.model.asset.UserIncome;
import org.upyog.family.domain.model.asset.UserProperty;
import org.upyog.family.domain.model.asset.UserVehicle;
import org.upyog.family.persistence.repository.FamilyDocumentRepository;
import org.upyog.family.persistence.repository.FamilyMemberDetailRepository;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.persistence.repository.UserIncomeRepository;
import org.upyog.family.persistence.repository.UserPropertyRepository;
import org.upyog.family.persistence.repository.UserVehicleRepository;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.upyog.family.web.contract.UserVehicleDetail;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests verifying local asset persistence and batch family member enrichment
 * in {@link FamilyMemberAssetService}.
 */
@ExtendWith(MockitoExtension.class)
class FamilyMemberAssetServiceTest {

    @Mock
    private UserPropertyRepository propertyRepository;

    @Mock
    private UserIncomeRepository incomeRepository;

    @Mock
    private UserVehicleRepository vehicleRepository;

    @Mock
    private IdGenRepository idGenRepository;

    @Mock
    private UrbanPropertyService urbanPropertyService;

    @Mock
    private UserClient userClient;

    @Mock
    private FamilyRepository familyRepository;

    @Mock
    private FamilyMemberDetailRepository memberDetailRepository;

    @Mock
    private FamilyDocumentRepository familyDocumentRepository;

    private FamilyMemberAssetService service;
    private RequestInfo requestInfo;

    @BeforeEach
    void setUp() {
        AssetAuthorizationService authService = new AssetAuthorizationService(userClient, familyRepository, null, familyDocumentRepository);
        service = new FamilyMemberAssetService(
                propertyRepository,
                incomeRepository,
                vehicleRepository,
                authService,
                idGenRepository,
                urbanPropertyService,
                userClient,
                memberDetailRepository
        );
        requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("actor-uuid-1").type("EMPLOYEE").build())
                .build();
    }

    @Test
    @DisplayName("persistMemberAssets should save rural property, income, and vehicle declarations locally")
    void persistMemberAssets_Success() {
        when(idGenRepository.generateRuralPropertyId(any(), eq("pg.citya"))).thenReturn("RP-2026-0001");
        when(vehicleRepository.findVehicleIdByUserAndNumber("member-uuid-1", "DL01AB1234")).thenReturn(null);

        org.upyog.family.web.contract.UserProperty ruralProp = org.upyog.family.web.contract.UserProperty.builder()
                .localityType(AssetConstants.LOCALITY_TYPE_RURAL)
                .ownershipType("INDIVIDUAL")
                .ruralPropertyDetail(org.upyog.family.web.contract.RuralPropertyDetail.builder()
                        .gramPanchayat("Rampur")
                        .villageName("Fatehpur")
                        .surveyNumber("KHASRA-42")
                        .build())
                .owners(Collections.singletonList(org.upyog.family.web.contract.PropertyOwner.builder()
                        .userUuid("member-uuid-1")
                        .build()))
                .document(UserDocument.builder().filestoreId("fs-prop-1").documentType("PATTA").build())
                .build();

        UserIncomeDetail income = UserIncomeDetail.builder()
                .sourceOfIncome("FARMER")
                .annualIncome(new BigDecimal("180000"))
                .identifierType("PAN")
                .identifierValue("ABCDE1234F")
                .build();

        UserVehicleDetail vehicle = UserVehicleDetail.builder()
                .vehicleNumber("DL01AB1234")
                .vehicleType("2_WHEELER")
                .makerModel("Honda")
                .build();

        FamilyMember member = FamilyMember.builder()
                .userUuid("member-uuid-1")
                .tenantId("pg.citya")
                .properties(Collections.singletonList(ruralProp))
                .incomes(Collections.singletonList(income))
                .vehicles(Collections.singletonList(vehicle))
                .build();

        service.persistMemberAssets(Collections.singletonList(member), "pg.citya", requestInfo);

        org.mockito.ArgumentCaptor<UserProperty> propCaptor = org.mockito.ArgumentCaptor.forClass(UserProperty.class);
        verify(propertyRepository).saveProperty(propCaptor.capture());
        assertEquals("RP-2026-0001", propCaptor.getValue().getRuralPropertyDetail().getPropertyId());
        assertEquals(1, propCaptor.getValue().getOwners().size());
        verify(incomeRepository).saveIncome(any(UserIncome.class));
        verify(vehicleRepository).saveVehicle(any(UserVehicle.class));
        assertNotNull(propCaptor.getValue().getDocumentId());
        assertEquals(AssetConstants.DOC_REF_TYPE_PROPERTY, propCaptor.getValue().getDocument().getReferenceType());
        assertEquals(propCaptor.getValue().getId(), propCaptor.getValue().getDocument().getReferenceId());
        verifyNoInteractions(userClient);
    }

    @Test
    @DisplayName("enrichFamilyMemberAssets should hydrate properties, income, and vehicles onto family members")
    void enrichFamilyMemberAssets_Success() {
        UserProperty prop = UserProperty.builder()
                .id("prop-1")
                .userUuid("member-uuid-1")
                .tenantId("pg.citya")
                .localityType(AssetConstants.LOCALITY_TYPE_URBAN)
                .ownershipType("INDIVIDUAL")
                .documentId("doc-1")
                .urbanPropertyDetail(UrbanPropertyDetail.builder()
                        .propertyRecordId("prop-1")
                        .upyogPropertyId("PT-101")
                        .urbanAddress("Sector 10")
                        .build())
                .build();

        UserIncome income = UserIncome.builder()
                .id("inc-1")
                .userUuid("member-uuid-1")
                .tenantId("pg.citya")
                .sourceOfIncome("ENGINEER")
                .annualIncome(new BigDecimal("750000"))
                .identifierType("PAN")
                .identifierValue("ABCDE1234F")
                .build();

        UserVehicle vehicle = UserVehicle.builder()
                .id("veh-1")
                .userUuid("member-uuid-1")
                .tenantId("pg.citya")
                .vehicleNumber("PB02CD5678")
                .vehicleType("4_WHEELER")
                .build();

        when(propertyRepository.findPropertiesByUserUuids(anyList(), anyBoolean()))
                .thenReturn(Collections.singletonMap("member-uuid-1", Collections.singletonList(prop)));
        when(incomeRepository.findActiveIncomeListsByUserUuids(anyList(), anyBoolean()))
                .thenReturn(Collections.singletonMap("member-uuid-1", Collections.singletonList(income)));
        when(vehicleRepository.findVehiclesByUserUuids(anyList(), anyBoolean()))
                .thenReturn(Collections.singletonMap("member-uuid-1", Collections.singletonList(vehicle)));

        UserDocument hydratedDoc = UserDocument.builder()
                .id("doc-1")
                .filestoreId("fs-1")
                .documentType("SALE_DEED")
                .build();
        when(familyDocumentRepository.findDocumentsByIds(anyList()))
                .thenReturn(Map.of("doc-1", hydratedDoc));

        FamilyMember member = FamilyMember.builder().id("m-1").memberId("MEM-1").userUuid("member-uuid-1").build();
        Family family = Family.builder()
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .members(List.of(member))
                .build();

        service.enrichFamilyMemberAssets(List.of(family), requestInfo);

        assertNotNull(member.getProperties());
        assertEquals(1, member.getProperties().size());
        assertEquals("PT-101", member.getProperties().get(0).getUrbanPropertyDetail().getUpyogPropertyId());
        assertEquals("fs-1", member.getProperties().get(0).getDocument().getFilestoreId());

        assertNotNull(member.getIncomes());
        assertEquals(1, member.getIncomes().size());
        assertEquals("ENGINEER", member.getIncomes().get(0).getSourceOfIncome());

        assertNotNull(member.getVehicles());
        assertEquals(1, member.getVehicles().size());
        assertEquals("PB02CD5678", member.getVehicles().get(0).getVehicleNumber());
    }

    @Test
    @DisplayName("persistMemberAssets should ignore empty member lists safely")
    void persistMemberAssets_EmptyList_NoInteractions() {
        service.persistMemberAssets(Collections.emptyList(), "pg.citya", requestInfo);
        verifyNoInteractions(propertyRepository, incomeRepository, vehicleRepository);
    }
}
