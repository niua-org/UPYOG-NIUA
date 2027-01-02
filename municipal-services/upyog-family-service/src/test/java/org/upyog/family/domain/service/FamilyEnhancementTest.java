package org.upyog.family.domain.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.domain.model.asset.UserIncome;
import org.upyog.family.domain.service.asset.AssetAuthorizationService;
import org.upyog.family.domain.service.asset.FamilyMemberAssetService;
import org.upyog.family.domain.service.asset.IncomeServiceImpl;
import org.upyog.family.domain.service.asset.UrbanPropertyService;
import org.upyog.family.persistence.builder.FamilyMemberDetailQueryBuilder;
import org.upyog.family.persistence.builder.FamilyQueryBuilder;
import org.upyog.family.persistence.repository.FamilyMemberDetailRepository;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.FamilyRepositoryImpl;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.persistence.repository.UserIncomeRepository;
import org.upyog.family.persistence.repository.UserPropertyRepository;
import org.upyog.family.persistence.repository.UserVehicleRepository;
import org.upyog.family.persistence.rowmapper.FamilyRowMapper;
import org.upyog.family.testsupport.JdbcClientTestSupport;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.FamilyDetailEnricher;
import org.upyog.family.util.FamilyJsonConverter;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyAddressDetail;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMemberAgricultureLandDetail;
import org.upyog.family.web.contract.FamilyMemberBankDetail;
import org.upyog.family.web.contract.FamilyMemberEducationalDetail;
import org.upyog.family.web.contract.FamilyMemberPobDetail;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.upyog.family.web.contract.asset.IncomeRequest;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

/**
 * Unit tests verifying schema/contract enhancements: batch hydration of addresses, generic owner
 * documents in family vs member sections, citizen detail lists, multiple incomes, and unemployed/no-PAN income.
 */
class FamilyEnhancementTest {

    @Test
    @DisplayName("FamilyQueryBuilder should project occupation/member columns and omit legacy ug_family_document JOIN")
    void queryBuilder_SearchQuery_ExcludesLegacyDocumentJoin() {
        FamilyConfiguration cfg = FamilyConfiguration.builder()
                .defaultLimit(10)
                .maxLimit(100)
                .defaultOffset(0)
                .build();
        FamilyQueryBuilder qb = new FamilyQueryBuilder(cfg);

        String sql = qb.getFamilySearchQuery(FamilySearchCriteria.builder().familyId("FAM-1").build(),
                new java.util.ArrayList<>());

        assertTrue(sql.contains("f.occupation as f_occupation"));
        assertTrue(sql.contains("m.is_voter_in_state as m_is_voter_in_state"));
        assertTrue(sql.contains("m.voter_electoral_registration_officer as m_voter_electoral_registration_officer"));
        assertTrue(sql.contains("m.is_divyang as m_is_divyang"));
        assertFalse(sql.contains("LEFT JOIN ug_family_document"));
        assertFalse(sql.contains("is_voter_in_delhi"));
        assertFalse(sql.contains("voter_id_doc_filestore_id"));
        assertFalse(sql.contains("divyang_doc_filestore_id"));
    }

    @Test
    @DisplayName("FamilyMemberAssetService.enrichFamilyMemberAssets should hydrate List<UserIncomeDetail>, 5 member tables by memberId, and death cert filestoreId")
    void memberAssetService_HydratesIncomeListAndAllFiveMemberTables() {
        UserPropertyRepository propRepo = mock(UserPropertyRepository.class);
        UserIncomeRepository incRepo = mock(UserIncomeRepository.class);
        UserVehicleRepository vehRepo = mock(UserVehicleRepository.class);
        AssetAuthorizationService authSvc = mock(AssetAuthorizationService.class);
        FamilyMemberDetailRepository detailRepo = mock(FamilyMemberDetailRepository.class);

        when(propRepo.findPropertiesByUserUuids(anyList(), anyBoolean())).thenReturn(Collections.emptyMap());
        when(vehRepo.findVehiclesByUserUuids(anyList(), anyBoolean())).thenReturn(Collections.emptyMap());
        when(incRepo.findActiveIncomeListsByUserUuids(anyList(), eq(true)))
                .thenReturn(Map.of("uuid-1", List.of(
                        UserIncome.builder().id("inc-1").userUuid("uuid-1").sourceOfIncome("AGRICULTURE").hasPanCard(false).build(),
                        UserIncome.builder().id("inc-2").userUuid("uuid-1").sourceOfIncome("DAILY_WAGER").hasPanCard(true)
                                .annualIncome(new BigDecimal("120000")).identifierType("PAN").build()
                )));
        when(detailRepo.findBankDetailsByMemberIds(anyList()))
                .thenReturn(Map.of("MEM-1", List.of(FamilyMemberBankDetail.builder().id("b1").memberId("MEM-1").bankName("SBI").build())));
        when(detailRepo.findAgricultureLandDetailsByMemberIds(anyList()))
                .thenReturn(Map.of("MEM-1", List.of(FamilyMemberAgricultureLandDetail.builder().id("a1").memberId("MEM-1").ownsAgriculturalLand(true).locatedInState(true).build())));
        when(detailRepo.findEducationalDetailsByMemberIds(anyList()))
                .thenReturn(Map.of("MEM-1", List.of(FamilyMemberEducationalDetail.builder().id("e1").memberId("MEM-1").educationQualification("GRADUATE").build())));
        when(detailRepo.findPobDetailsByMemberIds(anyList()))
                .thenReturn(Map.of("MEM-1", List.of(FamilyMemberPobDetail.builder().id("p1").memberId("MEM-1").areaType("URBAN").city("Jaipur").build())));
        when(detailRepo.findRelationDetailsByMemberIds(anyList()))
                .thenReturn(Map.of("MEM-1", List.of(FamilyMemberRelationDetail.builder().id("r1").memberId("MEM-1").relationType("FATHER").isAlive(false).firstName("Mohan").build())));

        FamilyMemberAssetService service = new FamilyMemberAssetService(
                propRepo, incRepo, vehRepo, authSvc,
                mock(IdGenRepository.class), mock(UrbanPropertyService.class), detailRepo);

        FamilyDocument deathDoc = FamilyDocument.builder()
                .id("doc-d1").ownerId("MEM-1").ownerType(FamilyConstants.DOC_OWNER_DEATH_CERT)
                .documentType("DEATH_CERT").filestoreId("fs-death")
                .additionalDetails(Map.of("relationId", "r1", "relationType", "FATHER"))
                .build();
        FamilyMember m = FamilyMember.builder().memberId("MEM-1").userUuid("uuid-1").documents(List.of(deathDoc)).build();
        Family f = Family.builder().familyId("FAM-1").tenantId("pg.citya").members(List.of(m)).build();

        service.enrichFamilyMemberAssets(List.of(f), RequestInfo.builder().build());

        assertEquals(2, m.getIncomes().size());
        assertEquals("AGRICULTURE", m.getIncomes().get(0).getSourceOfIncome());
        assertEquals(false, m.getIncomes().get(0).getHasPanCard());
        assertEquals(1, m.getBankDetails().size());
        assertEquals(1, m.getAgricultureLandDetails().size());
        assertEquals(1, m.getEducationalDetails().size());
        assertEquals(1, m.getPobDetails().size());
        assertEquals(1, m.getRelationDetails().size());
        assertEquals("fs-death", m.getRelationDetails().get(0).getDeathCertificateFilestoreId());
    }

    @Test
    @DisplayName("FamilyDetailEnricher should stamp memberId and sync voter/divyang/death filestore IDs into ug_family_document records")
    void detailEnricher_SyncsModelFilestoreIdsIntoMemberDocuments() {
        FamilyMember m = FamilyMember.builder()
                .id("m-uuid")
                .memberId("MEM-2026-0009")
                .userUuid("u-1")
                .voterIdDocFilestoreId("fs-voter-9")
                .divyangDocFilestoreId("fs-divyang-9")
                .relationDetails(new java.util.ArrayList<>(List.of(
                        FamilyMemberRelationDetail.builder()
                                .id("rel-1")
                                .relationType("MOTHER")
                                .isAlive(false)
                                .firstName("Sita")
                                .deathCertificateFilestoreId("fs-death-9")
                                .build())))
                .build();

        FamilyDetailEnricher.enrichMemberChildLists(m, "pg.citya", null);

        assertEquals("MEM-2026-0009", m.getRelationDetails().get(0).getMemberId());
        assertNotNull(m.getDocuments());
        assertEquals(3, m.getDocuments().size());
        assertTrue(m.getDocuments().stream().allMatch(d -> "MEM-2026-0009".equals(d.getOwnerId())));
        assertTrue(m.getDocuments().stream().anyMatch(d ->
                FamilyConstants.DOC_OWNER_VOTER_ID.equals(d.getOwnerType()) && "fs-voter-9".equals(d.getFilestoreId())));
        assertTrue(m.getDocuments().stream().anyMatch(d ->
                FamilyConstants.DOC_OWNER_DIVYANG_CERT.equals(d.getOwnerType()) && "fs-divyang-9".equals(d.getFilestoreId())));
        assertTrue(m.getDocuments().stream().anyMatch(d ->
                FamilyConstants.DOC_OWNER_DEATH_CERT.equals(d.getOwnerType()) && "fs-death-9".equals(d.getFilestoreId())));
    }

    @Test
    @DisplayName("IncomeServiceImpl should permit hasPanCard=false and UNEMPLOYED without annualIncome or identifierType")
    void incomeService_AllowsNoPanAndUnemployed() {
        UserIncomeRepository incRepo = mock(UserIncomeRepository.class);
        UserClient userClient = mock(UserClient.class);
        FamilyRepository famRepo = mock(FamilyRepository.class);
        when(userClient.searchUsersByUuids(any(), any()))
                .thenReturn(Map.of("cit-1", CitizenProfile.builder().uuid("cit-1").build()));

        AssetAuthorizationService authSvc = new AssetAuthorizationService(userClient, famRepo,
                FamilyConfiguration.builder().assetPrivilegedRoles("EMPLOYEE").stateLevelTenantId("pg").build());
        FamilyConfiguration cfg = FamilyConfiguration.builder()
                .allowedIncomeIdentifierTypes("PAN,TAN,GSTIN")
                .mdmsIncomeIdentifierTypeEnabled(false)
                .incomeIdentifierTypeCacheTtlMillis(300000L)
                .build();
        IncomeServiceImpl service = new IncomeServiceImpl(incRepo, authSvc, cfg, null);

        RequestInfo reqInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();
        IncomeRequest req = IncomeRequest.builder()
                .requestInfo(reqInfo)
                .userUuid("cit-1")
                .tenantId("pg.citya")
                .sourceOfIncome("UNEMPLOYED")
                .hasPanCard(false)
                .build();

        UserIncome saved = service.createIncome(req);
        assertNotNull(saved.getId());
        assertEquals(false, saved.getHasPanCard());
        assertNull(saved.getAnnualIncome());
        assertNull(saved.getIdentifierType());

        ArgumentCaptor<UserIncome> captor = ArgumentCaptor.forClass(UserIncome.class);
        verify(incRepo).saveIncome(captor.capture());
        assertEquals("UNEMPLOYED", captor.getValue().getSourceOfIncome());
    }

    @Test
    @DisplayName("FamilyProfileServiceImpl should include occupation, addressDetails, member documents, and 5 member detail lists in single response")
    void profileService_MapsEnhancedFamilyAndMemberFields() {
        FamilyRepository famRepo = mock(FamilyRepository.class);
        UserClient userClient = mock(UserClient.class);
        AssetAuthorizationService authSvc = mock(AssetAuthorizationService.class);

        FamilyMember head = FamilyMember.builder()
                .id("m-1")
                .userUuid("head-uuid")
                .isHead(true)
                .active(true)
                .status(MemberStatus.ACTIVE)
                .isVoterInState(true)
                .voterIdNumber("VOTER123")
                .bankDetails(List.of(FamilyMemberBankDetail.builder().id("b1").bankName("PNB").build()))
                .educationalDetails(List.of(FamilyMemberEducationalDetail.builder().id("e1").educationQualification("12TH").build()))
                .documents(List.of(FamilyDocument.builder().id("d1").ownerId("head-uuid").ownerType("VOTER_ID").documentType("VOTER_ID").filestoreId("fs-v").build()))
                .build();
        Family fam = Family.builder()
                .id("f-1")
                .familyId("FAM-99")
                .tenantId("pg.citya")
                .headUserUuid("head-uuid")
                .status(FamilyStatus.ACTIVE)
                .occupation("FARMER")
                .addressDetails(List.of(FamilyAddressDetail.builder().id("a1").familyId("FAM-99").houseNo("10").addressLine1("Road 1").city("City").locality("Loc").pincode("123456").build()))
                .documents(List.of(FamilyDocument.builder().id("df1").ownerId("FAM-99").ownerType("FAMILY").documentType("RATION_CARD").filestoreId("fs-r").build()))
                .members(List.of(head))
                .build();

        RequestInfo reqInfo = RequestInfo.builder()
                .ts(1L)
                .userInfo(User.builder().uuid("head-uuid").type("CITIZEN")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();

        when(authSvc.resolveCallerUuid(reqInfo)).thenReturn("head-uuid");
        when(famRepo.findByFamilyIdAndTenantId("FAM-99", "pg.citya")).thenReturn(Optional.of(fam));
        when(userClient.searchFullProfilesByUuids(anyList(), eq("pg.citya"), eq(reqInfo)))
                .thenReturn(Map.of("head-uuid", CitizenProfile.builder().uuid("head-uuid").name("Head Name").build()));

        FamilyProfileServiceImpl profileService = new FamilyProfileServiceImpl(
                famRepo, userClient, null, authSvc, FamilyConfiguration.builder().stateLevelTenantId("pg").build(), null);

        FamilyProfileResponse resp = profileService.searchFamilyProfile(
                FamilyProfileSearchRequest.builder().requestInfo(reqInfo).familyId("FAM-99").tenantId("pg.citya").build());

        FamilyDetail detail = resp.getFamily();
        assertEquals("FARMER", detail.getOccupation());
        assertEquals(1, detail.getAddressDetails().size());
        assertEquals(1, detail.getDocuments().size());
        FamilyMemberDetail md = detail.getMembers().get(0);
        assertEquals(true, md.getIsVoterInState());
        assertEquals("VOTER123", md.getVoterIdNumber());
        assertEquals(1, md.getBankDetails().size());
        assertEquals(1, md.getEducationalDetails().size());
        assertEquals(1, md.getDocuments().size());
        assertEquals("fs-v", md.getDocuments().get(0).getFilestoreId());
    }

    @Test
    @DisplayName("FamilyMemberAssetService should throw CustomException when members exist without memberId")
    void assetHydration_ThrowsWhenMemberIdsMissing() {
        FamilyMemberAssetService service = new FamilyMemberAssetService(
                mock(UserPropertyRepository.class),
                mock(UserIncomeRepository.class),
                mock(UserVehicleRepository.class),
                mock(AssetAuthorizationService.class),
                mock(IdGenRepository.class),
                mock(UrbanPropertyService.class),
                mock(FamilyMemberDetailRepository.class));

        FamilyMember memberWithoutId = FamilyMember.builder().userUuid("uuid-1").build();
        Family family = Family.builder().familyId("FAM-1").tenantId("pg.citya").members(List.of(memberWithoutId)).build();

        List<Family> families = List.of(family);
        RequestInfo requestInfo = RequestInfo.builder().build();
        CustomException ex = CustomExceptionTestSupport.assertThrows(
                () -> service.enrichFamilyMemberAssets(families, requestInfo));
        assertEquals(FamilyConstants.ERROR_INVALID_REQUEST, ex.getCode());
        assertEquals(FamilyConstants.MSG_MEMBER_ID_REQUIRED_FOR_HYDRATION, ex.getMessage());
    }
}
