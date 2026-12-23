package org.upyog.family.domain.service.asset;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.upyog.family.web.contract.UserVehicleDetail;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FamilyMemberAssetServiceBranchCoverageTest {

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
    @Mock
    private AssetAuthorizationService assetAuthorizationService;

    private FamilyMemberAssetService service;
    private RequestInfo requestInfo;

    @BeforeEach
    void setUp() {
        service = new FamilyMemberAssetService(
                propertyRepository,
                incomeRepository,
                vehicleRepository,
                assetAuthorizationService,
                idGenRepository,
                urbanPropertyService,
                userClient,
                memberDetailRepository
        );
        requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid(" actor-1 ").type("EMPLOYEE").build())
                .build();
        lenient().when(assetAuthorizationService.persistAssetDocument(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn("doc-generated");
        lenient().when(assetAuthorizationService.searchAssetDocumentsByIds(anyList()))
                .thenReturn(Map.of("doc-1", UserDocument.builder().id("doc-1").filestoreId("fs-1").build()));
    }

    @Test
    void persistMemberAssets_skipsNullMembersAndUsesSystemActorWhenRequestInfoAbsent() {
        List<FamilyMember> members = new ArrayList<>();
        members.add(null);
        members.add(FamilyMember.builder().userUuid("  ").build());
        members.add(FamilyMember.builder().userUuid("u-1").tenantId("pg.t").properties(List.of()).build());
        service.persistMemberAssets(members, "pg.citya", null);
        verifyNoInteractions(propertyRepository, incomeRepository, vehicleRepository);
    }

    @Test
    void persistProperties_urbanExistingLinkAndConsentConsumption() {
        when(propertyRepository.findUrbanPropertyId("u-1", "PT-9")).thenReturn(null);
        when(urbanPropertyService.consumeConsentToken(eq("PT-9"), eq("tok"), any(), any())).thenReturn(true);

        org.upyog.family.web.contract.UserProperty urban = org.upyog.family.web.contract.UserProperty.builder()
                .localityType(AssetConstants.LOCALITY_TYPE_URBAN)
                .consentToken("tok")
                .urbanPropertyDetail(org.upyog.family.web.contract.UrbanPropertyDetail.builder()
                        .upyogPropertyId("PT-9")
                        .build())
                .owners(List.of(org.upyog.family.web.contract.PropertyOwner.builder().userUuid("u-1").build()))
                .build();

        FamilyMember member = FamilyMember.builder().userUuid("u-1").properties(List.of(urban)).build();
        service.persistMemberAssets(List.of(member), "pg.citya", requestInfo);
        verify(propertyRepository).saveProperty(any(UserProperty.class));
        verify(urbanPropertyService).consumeConsentToken("PT-9", "tok", "actor-1", "pg.citya");
    }

    @Test
    void persistProperties_urbanConsentFailureThrows() {
        when(urbanPropertyService.consumeConsentToken(any(), any(), any(), any())).thenReturn(false);
        org.upyog.family.web.contract.UserProperty urban = org.upyog.family.web.contract.UserProperty.builder()
                .localityType(AssetConstants.LOCALITY_TYPE_URBAN)
                .consentToken("bad")
                .urbanPropertyDetail(org.upyog.family.web.contract.UrbanPropertyDetail.builder()
                        .upyogPropertyId("PT-X")
                        .build())
                .build();
        FamilyMember member = FamilyMember.builder().userUuid("u-1").properties(List.of(urban)).build();
        assertThrows(CustomException.class,
                () -> service.persistMemberAssets(List.of(member), "pg.citya", requestInfo));
    }

    @Test
    void persistProperties_crossUserPropertyIdRegenerates() {
        when(propertyRepository.findUserUuidByPropertyId("prop-other")).thenReturn("other-user");
        org.upyog.family.web.contract.UserProperty cp = org.upyog.family.web.contract.UserProperty.builder()
                .id("prop-other")
                .localityType(AssetConstants.LOCALITY_TYPE_URBAN)
                .urbanPropertyDetail(org.upyog.family.web.contract.UrbanPropertyDetail.builder().upyogPropertyId("PT-1").build())
                .build();
        List<org.upyog.family.web.contract.UserProperty> props = new ArrayList<>();
        props.add(cp);
        props.add(null);
        FamilyMember member = FamilyMember.builder().userUuid("u-1").properties(props).build();
        service.persistMemberAssets(List.of(member), "pg.citya", requestInfo);
        verify(propertyRepository).saveProperty(any(UserProperty.class));
    }

    @Test
    void persistProperties_ruralBranchesAndIdGenFailure() {
        when(propertyRepository.findRuralPropertyIdByPropertyId("u-1", "RID-1")).thenReturn("rec-1");
        when(propertyRepository.findRuralPropertyId("u-1", "SURV-2")).thenReturn(null);
        when(idGenRepository.generateRuralPropertyId(any(), any())).thenThrow(new RuntimeException("idgen down"));

        org.upyog.family.web.contract.UserProperty byPropertyId = org.upyog.family.web.contract.UserProperty.builder()
                .localityType(AssetConstants.LOCALITY_TYPE_RURAL)
                .ruralPropertyDetail(org.upyog.family.web.contract.RuralPropertyDetail.builder()
                        .propertyId("RID-1")
                        .surveyNumber("S1")
                        .build())
                .owners(new ArrayList<>(List.of(org.upyog.family.web.contract.PropertyOwner.builder().build())))
                .build();
        org.upyog.family.web.contract.UserProperty bySurvey = org.upyog.family.web.contract.UserProperty.builder()
                .localityType(AssetConstants.LOCALITY_TYPE_RURAL)
                .ruralPropertyDetail(org.upyog.family.web.contract.RuralPropertyDetail.builder()
                        .surveyNumber("SURV-2")
                        .build())
                .build();

        FamilyMember member = FamilyMember.builder()
                .userUuid("u-1")
                .properties(List.of(byPropertyId, bySurvey))
                .build();
        service.persistMemberAssets(List.of(member), "pg.citya", requestInfo);
        verify(propertyRepository, org.mockito.Mockito.atLeast(2)).saveProperty(any(UserProperty.class));
    }

    @Test
    void persistIncomes_crossUserIncomeRegeneratesId() {
        when(incomeRepository.findUserUuidByIncomeId("inc-1")).thenReturn("other");
        UserIncomeDetail income = UserIncomeDetail.builder()
                .id("inc-1")
                .sourceOfIncome("SALARIED")
                .annualIncome(new BigDecimal("100"))
                .salaryProofDocument(UserDocument.builder().filestoreId("fs").build())
                .taxProofDocument(UserDocument.builder().filestoreId("fs2").build())
                .build();
        List<UserIncomeDetail> incomes = new ArrayList<>();
        incomes.add(income);
        incomes.add(null);
        FamilyMember member = FamilyMember.builder().userUuid("u-1").incomes(incomes).build();
        service.persistMemberAssets(List.of(member), "pg.citya", requestInfo);
        verify(incomeRepository).saveIncome(any(UserIncome.class));
    }

    @Test
    void persistVehicles_existingNumberAndCrossUser() {
        when(vehicleRepository.findVehicleIdByUserAndNumber("u-1", "DL01AB1234")).thenReturn("veh-existing");
        when(vehicleRepository.findUserUuidByVehicleId("veh-owned")).thenReturn("other");
        UserVehicleDetail byNumber = UserVehicleDetail.builder().vehicleNumber("DL01AB1234").build();
        UserVehicleDetail crossUser = UserVehicleDetail.builder().id("veh-owned").vehicleNumber("DL02").build();
        List<UserVehicleDetail> vehicles = new ArrayList<>();
        vehicles.add(byNumber);
        vehicles.add(crossUser);
        vehicles.add(null);
        FamilyMember member = FamilyMember.builder().userUuid("u-1").vehicles(vehicles).build();
        service.persistMemberAssets(List.of(member), "pg.citya", requestInfo);
        verify(vehicleRepository, org.mockito.Mockito.atLeast(2)).saveVehicle(any(UserVehicle.class));
    }

    @Test
    void enrichFamilyMemberAssets_emptyAndMissingMemberId() {
        service.enrichFamilyMemberAssets(Collections.emptyList(), requestInfo);
        service.enrichFamilyMemberAssets(List.of(Family.builder().members(Collections.emptyList()).build()), requestInfo);
        FamilyMember noKey = FamilyMember.builder().userUuid("").build();
        assertThrows(CustomException.class,
                () -> service.enrichFamilyMemberAssets(
                        List.of(Family.builder().tenantId("pg").members(List.of(noKey)).build()),
                        requestInfo));
    }

    @Test
    void enrichFamilyMemberAssets_hydratesAllDetailCollections() {
        when(propertyRepository.findPropertiesByUserUuids(anyList(), anyBoolean())).thenReturn(Map.of());
        when(incomeRepository.findActiveIncomeListsByUserUuids(anyList(), anyBoolean())).thenReturn(Map.of());
        when(vehicleRepository.findVehiclesByUserUuids(anyList(), anyBoolean())).thenReturn(Map.of());
        when(memberDetailRepository.findBankDetailsByMemberIds(anyList())).thenReturn(Collections.emptyMap());
        when(memberDetailRepository.findAgricultureLandDetailsByMemberIds(anyList())).thenReturn(Map.of());
        when(memberDetailRepository.findEducationalDetailsByMemberIds(anyList())).thenReturn(Map.of());
        when(memberDetailRepository.findPobDetailsByMemberIds(anyList())).thenReturn(Map.of());
        when(memberDetailRepository.findRelationDetailsByMemberIds(anyList())).thenReturn(Map.of());

        FamilyMember member = FamilyMember.builder().memberId("MEM-1").userUuid("").build();
        service.enrichFamilyMemberAssets(
                List.of(Family.builder().tenantId("pg").members(List.of(member)).build()),
                requestInfo);
        verify(memberDetailRepository).findBankDetailsByMemberIds(anyList());
    }

    @Test
    void enrichFamilyMemberAssets_mapsDbAssetsAndHydratesDocuments() {
        UserProperty prop = UserProperty.builder()
                .id("p1")
                .userUuid("u-1")
                .documentId("doc-1")
                .localityType(AssetConstants.LOCALITY_TYPE_RURAL)
                .ruralPropertyDetail(RuralPropertyDetail.builder().propertyId("RP-1").build())
                .owners(List.of(PropertyOwner.builder().userUuid("u-1").createdBy("c").build()))
                .build();
        UserIncome inc = UserIncome.builder().id("i1").userUuid("u-1").salaryProofDocId("doc-1").taxProofDocId("doc-1").build();
        UserVehicle veh = UserVehicle.builder().id("v1").userUuid("u-1").rcDocId("doc-1").build();

        when(propertyRepository.findPropertiesByUserUuids(anyList(), anyBoolean()))
                .thenReturn(Map.of("u-1", List.of(prop)));
        when(incomeRepository.findActiveIncomeListsByUserUuids(anyList(), anyBoolean()))
                .thenReturn(Map.of("u-1", List.of(inc)));
        when(vehicleRepository.findVehiclesByUserUuids(anyList(), anyBoolean()))
                .thenReturn(Map.of("u-1", List.of(veh)));
        when(memberDetailRepository.findBankDetailsByMemberIds(anyList())).thenReturn(new HashMap<>());
        when(memberDetailRepository.findAgricultureLandDetailsByMemberIds(anyList())).thenReturn(new HashMap<>());
        when(memberDetailRepository.findEducationalDetailsByMemberIds(anyList())).thenReturn(new HashMap<>());
        when(memberDetailRepository.findPobDetailsByMemberIds(anyList())).thenReturn(new HashMap<>());
        when(memberDetailRepository.findRelationDetailsByMemberIds(anyList())).thenReturn(new HashMap<>());

        FamilyMember member = FamilyMember.builder().memberId("MEM-1").userUuid("u-1").build();
        service.enrichFamilyMemberAssets(
                List.of(Family.builder().tenantId("pg").members(List.of(member)).build()),
                requestInfo);

        assertNotNull(member.getProperties());
        assertEquals(1, member.getProperties().size());
        assertNotNull(member.getIncomes());
        assertNotNull(member.getVehicles());
    }

    @Test
    void hydrateRelationDeathCert_coversMetaMatchingBranches() throws Exception {
        Map<String, Object> metaId = Map.of(FamilyConstants.META_KEY_RELATION_ID, "rel-1");
        FamilyDocument docIdMatch = FamilyDocument.builder()
                .ownerType(FamilyConstants.DOC_OWNER_DEATH_CERT)
                .filestoreId("fs-death")
                .additionalDetails(metaId)
                .build();
        FamilyMemberRelationDetail rel = FamilyMemberRelationDetail.builder()
                .id("rel-1")
                .relationType("FATHER")
                .isAlive(false)
                .build();
        FamilyMember member = FamilyMember.builder()
                .documents(List.of(docIdMatch))
                .relationDetails(List.of(rel))
                .build();
        ReflectionTestUtils.invokeMethod(service, "hydrateRelationDeathCertFilestoreIds", member);
        assertEquals("fs-death", rel.getDeathCertificateFilestoreId());

        FamilyMemberRelationDetail relType = FamilyMemberRelationDetail.builder()
                .relationType("mother")
                .isAlive(false)
                .build();
        FamilyDocument docType = FamilyDocument.builder()
                .ownerType(FamilyConstants.DOC_OWNER_DEATH_CERT)
                .filestoreId("fs-type")
                .additionalDetails(Map.of(FamilyConstants.META_KEY_RELATION_TYPE, "MOTHER"))
                .build();
        FamilyMember member2 = FamilyMember.builder()
                .documents(List.of(docType))
                .relationDetails(List.of(relType))
                .build();
        ReflectionTestUtils.invokeMethod(service, "hydrateRelationDeathCertFilestoreIds", member2);
        assertEquals("fs-type", relType.getDeathCertificateFilestoreId());

        FamilyMemberRelationDetail fallback = FamilyMemberRelationDetail.builder().isAlive(false).build();
        FamilyMember member3 = FamilyMember.builder()
                .documents(List.of(FamilyDocument.builder()
                        .ownerType(FamilyConstants.DOC_OWNER_DEATH_CERT)
                        .filestoreId("fs-fb")
                        .build()))
                .relationDetails(List.of(fallback))
                .build();
        ReflectionTestUtils.invokeMethod(service, "hydrateRelationDeathCertFilestoreIds", member3);
        assertEquals("fs-fb", fallback.getDeathCertificateFilestoreId());
    }

    @Test
    void extractMetaField_andSafeMap_andResolveMemberKey() {
        assertNull(ReflectionTestUtils.invokeMethod(service, "extractMetaField", null, "k"));
        assertEquals("v", ReflectionTestUtils.invokeMethod(service, "extractMetaField", Map.of("k", "v"), "k"));
        ObjectNode node = new ObjectMapper().createObjectNode().put("k", "json");
        assertEquals("json", ReflectionTestUtils.invokeMethod(service, "extractMetaField", node, "k"));
        assertNull(ReflectionTestUtils.invokeMethod(service, "extractMetaField", "plain", "k"));

        Map<String, List<String>> safe = ReflectionTestUtils.invokeMethod(service, "safeMap", (Map<?, ?>) null);
        assertNotNull(safe);
        assertEquals("mid", ReflectionTestUtils.invokeMethod(service, "resolveMemberKey",
                FamilyMember.builder().memberId("mid").build()));
        assertNull(ReflectionTestUtils.invokeMethod(service, "resolveMemberKey", (FamilyMember) null));
    }

    @Test
    void toDomainAndContractConverters_coverUrbanRuralAndDocs() {
        org.upyog.family.web.contract.UserProperty cp = org.upyog.family.web.contract.UserProperty.builder()
                .urbanPropertyDetail(org.upyog.family.web.contract.UrbanPropertyDetail.builder()
                        .upyogPropertyId("PT-1")
                        .consentToken("ct")
                        .build())
                .ruralPropertyDetail(org.upyog.family.web.contract.RuralPropertyDetail.builder()
                        .surveyNumber("S1")
                        .build())
                .document(UserDocument.builder().id("d1").build())
                .owners(List.of(org.upyog.family.web.contract.PropertyOwner.builder().userUuid("u").build()))
                .build();
        UserProperty domain = ReflectionTestUtils.invokeMethod(service, "toDomainProperty", cp, "u-1", "pg");
        assertNotNull(domain.getUrbanPropertyDetail());
        assertNotNull(domain.getConsentToken());

        UserProperty db = UserProperty.builder()
                .id("pid")
                .userUuid("u-1")
                .localityType(AssetConstants.LOCALITY_TYPE_URBAN)
                .urbanPropertyDetail(UrbanPropertyDetail.builder().upyogPropertyId("PT-1").build())
                .ruralPropertyDetail(RuralPropertyDetail.builder().propertyId("R1").build())
                .documentId("doc-1")
                .owners(List.of(PropertyOwner.builder().userUuid("u-1").build()))
                .build();
        Map<String, UserDocument> docs = Map.of("doc-1", UserDocument.builder().id("doc-1").filestoreId("fs").build());
        org.upyog.family.web.contract.UserProperty contract = ReflectionTestUtils.invokeMethod(
                service, "toContractProperty", db, docs);
        assertEquals("fs", contract.getDocument().getFilestoreId());

        UserIncomeDetail incomeContract = ReflectionTestUtils.invokeMethod(service, "toContractIncome",
                UserIncome.builder().id("i1").userUuid("u").salaryProofDocId("doc-1").build(), docs);
        assertNotNull(incomeContract.getSalaryProofDocument());

        UserVehicleDetail vehicleContract = ReflectionTestUtils.invokeMethod(service, "toContractVehicle",
                UserVehicle.builder().id("v1").userUuid("u").rcDocId("doc-1").build(), docs);
        assertNotNull(vehicleContract.getRcDocument());

        UserDocument resolved = ReflectionTestUtils.invokeMethod(service, "resolveHydratedDoc",
                "missing", UserDocument.builder().filestoreId("fb").build(), docs);
        assertEquals("fb", resolved.getFilestoreId());
    }

    @Test
    void hydrateReferencedDocuments_emptyDocIdsReturnsEmpty() {
        when(assetAuthorizationService.searchAssetDocumentsByIds(anyList())).thenReturn(Map.of());
        Map<?, ?> result = ReflectionTestUtils.invokeMethod(service, "hydrateReferencedDocuments",
                Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), "pg", requestInfo);
        assertEquals(0, result.size());
    }
}