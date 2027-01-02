package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.LineageActionType;
import org.upyog.family.persistence.builder.FamilyQueryBuilder;
import org.upyog.family.persistence.rowmapper.FamilyRowMapper;
import org.upyog.family.testsupport.MockResultSetSupport;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.FamilyJsonConverter;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyAddressDetail;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyLineage;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;

import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FamilyRepositoryImplBranchCoverageTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private FamilyRowMapper rowMapper;

    private FamilyRepositoryImpl repository;
    private FamilyJsonConverter jsonConverter;

    @BeforeEach
    void setUp() {
        FamilyQueryBuilder qb = new FamilyQueryBuilder(FamilyConfiguration.builder()
                .defaultLimit(10).maxLimit(100).defaultOffset(0).build());
        jsonConverter = new FamilyJsonConverter(new ObjectMapper());
        repository = new FamilyRepositoryImpl(jdbcTemplate, qb, rowMapper, jsonConverter);
    }

    @Test
    void findByFamilyIdAndTenantId_blankReturnsEmpty() {
        assertTrue(repository.findByFamilyIdAndTenantId("", "pg.citya").isEmpty());
        assertTrue(repository.findByFamilyIdAndTenantId("FAM", "").isEmpty());
    }

    @Test
    void save_assignsIdsAndDefaultFamilyType() {
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        FamilyMember member = FamilyMember.builder().userUuid("u1").memberId("M1").build();
        Family family = Family.builder()
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .headUserUuid("u1")
                .status(FamilyStatus.ACTIVE)
                .members(List.of(member))
                .auditDetails(AuditDetails.builder().createdBy("c").createdTime(1L).build())
                .build();

        Family saved = repository.save(family);
        assertNotNull(saved.getId());
        assertNotNull(member.getId());
        assertEquals("FAM-1", member.getFamilyId());
    }

    @Test
    void update_existingMemberVsInsert() {
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.queryForObject(eq(FamilyQueryBuilder.EXISTS_MEMBER_SQL), eq(Integer.class), anyString()))
                .thenReturn(1, 0);

        FamilyMember existing = FamilyMember.builder().id("mid-1").userUuid("u1").memberId("M1").active(true).build();
        FamilyMember fresh = FamilyMember.builder().userUuid("u2").memberId("M2").active(false).build();
        Family family = Family.builder()
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .headUserUuid("u1")
                .members(List.of(existing, fresh))
                .auditDetails(AuditDetails.builder().lastModifiedBy("u").lastModifiedTime(2L).build())
                .build();

        repository.update(family);
        verify(jdbcTemplate, org.mockito.Mockito.atLeast(3)).update(anyString(), any(Object[].class));
    }

    @Test
    void search_hydrationEarlyExitOnEmptyFamilies() {
        org.upyog.family.testsupport.JdbcClientTestSupport.stubJdbcClientExtract(jdbcTemplate, Collections.emptyList());
        assertTrue(repository.search(FamilySearchCriteria.builder().familyId("X").build()).isEmpty());
    }

    @Test
    void findLineageByFamilyId_mapsRows() {
        org.mockito.Mockito.lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object.class), any(Object.class)))
                .thenReturn(List.of(FamilyLineage.builder()
                        .id("l1")
                        .parentFamilyId("p")
                        .childFamilyId("c")
                        .actionType(LineageActionType.SPLIT)
                        .reason("r")
                        .createdTime(100L)
                        .build()));
        org.upyog.family.testsupport.JdbcClientTestSupport.stubJdbcClientQuery(jdbcTemplate, List.of(FamilyLineage.builder()
                        .id("l1")
                        .parentFamilyId("p")
                        .childFamilyId("c")
                        .actionType(LineageActionType.SPLIT)
                        .reason("r")
                        .createdTime(100L)
                        .build()));
        assertEquals(1, repository.findLineageByFamilyId("FAM").size());
    }

    @Test
  void applyHydratedDocuments_splitsFamilyAndMemberDocs() {
    Family family = Family.builder()
        .familyId("FAM-101")
        .members(List.of(FamilyMember.builder().memberId("MEM-1").build()))
        .build();
    FamilyDocument famDoc = FamilyDocument.builder()
        .ownerId("FAM-101")
        .ownerType(FamilyConstants.DOC_OWNER_FAMILY)
        .filestoreId("fs-fam-1")
        .build();
    FamilyDocument memDoc = FamilyDocument.builder()
        .ownerId("MEM-1")
        .ownerType(FamilyConstants.DOC_OWNER_VOTER_ID)
        .filestoreId("fs-voter-1")
        .build();
    java.util.Map<String, java.util.List<FamilyDocument>> familyDocs = new java.util.HashMap<>();
    familyDocs.put("FAM-101", List.of(famDoc));
    java.util.Map<String, java.util.List<FamilyDocument>> memberDocs = new java.util.HashMap<>();
    memberDocs.put("MEM-1", List.of(memDoc));
    java.util.Map<Boolean, java.util.Map<String, java.util.List<FamilyDocument>>> grouped = new java.util.HashMap<>();
    grouped.put(Boolean.TRUE, familyDocs);
    grouped.put(Boolean.FALSE, memberDocs);
    ReflectionTestUtils.invokeMethod(repository, "applyHydratedDocuments", List.of(family), grouped);
    assertEquals(1, family.getDocuments().size());
    assertEquals("fs-fam-1", family.getDocuments().get(0).getFilestoreId());
    assertEquals("fs-voter-1", family.getMembers().get(0).getVoterIdDocFilestoreId());
  }

    @Test
    void mapAddressRow_andDocumentRow_viaReflection() throws SQLException {
        Map<String, Object> addrCols = new LinkedHashMap<>();
        addrCols.put("id", "a1");
        addrCols.put("family_id", "FAM");
        addrCols.put("address_type", "RES");
        addrCols.put("house_no", "1");
        addrCols.put("address_line_1", "line");
        addrCols.put("address_line_2", null);
        addrCols.put("street_name", "st");
        addrCols.put("landmark", "lm");
        addrCols.put("city", "c");
        addrCols.put("city_code", "CC");
        addrCols.put("locality", "loc");
        addrCols.put("locality_code", "LC");
        addrCols.put("pincode", "110001");
        addrCols.put("owns_residence_property", true);
        addrCols.put("electricity_consumer_no", "E1");
        addrCols.put("electricity_provider", "P1");
        addrCols.put("property_ownership", "OWN");
        addrCols.put("electricity_consumer_source", "SELF");
        addrCols.put("electricity_bill_filestore_id", "fs-e");
        addrCols.put("address_proof_filestore_id", "fs-a");
        addrCols.put("additional_details", "{\"k\":1}");
        addrCols.put("created_by", "cb");
        addrCols.put("created_time", 1L);
        addrCols.put("last_modified_by", "lm");
        addrCols.put("last_modified_time", 2L);

        FamilyAddressDetail addr = ReflectionTestUtils.invokeMethod(repository, "mapAddressRow",
                MockResultSetSupport.resultSet(addrCols));
        assertEquals("1", addr.getHouseNo());
        assertTrue(addr.getOwnsResidenceProperty());

        Map<String, Object> docCols = new LinkedHashMap<>();
        docCols.put("id", "d1");
        docCols.put("owner_id", "FAM");
        docCols.put("owner_type", FamilyConstants.DOC_OWNER_FAMILY);
        docCols.put("tenant_id", "pg.citya");
        docCols.put("document_type", "TYPE");
        docCols.put("filestore_id", "fs");
        docCols.put("active", true);
        docCols.put("additional_details", null);
        docCols.put("created_by", "cb");
        docCols.put("created_time", 1L);
        docCols.put("last_modified_by", "lm");
        docCols.put("last_modified_time", 2L);
        FamilyDocument doc = ReflectionTestUtils.invokeMethod(repository, "mapDocumentRow",
                MockResultSetSupport.resultSet(docCols));
        assertEquals("fs", doc.getFilestoreId());
    }

    @Test
    void resolveMemberOwnerId_prefersMemberId() {
        assertEquals("MEM", ReflectionTestUtils.invokeMethod(repository, "resolveMemberOwnerId",
                FamilyMember.builder().id("i").memberId("MEM").build()));
        assertEquals("i", ReflectionTestUtils.invokeMethod(repository, "resolveMemberOwnerId",
                FamilyMember.builder().id("i").build()));
    }

    @Test
    void existsMember_private() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), anyString())).thenReturn(0, 2);
        assertFalse(bool(ReflectionTestUtils.invokeMethod(repository, "existsMember", "m1")));
        assertTrue(bool(ReflectionTestUtils.invokeMethod(repository, "existsMember", "m2")));
    }

    @Test
    void findByFamilyIdAndTenantId_findsWhenPresent() {
        Family base = Family.builder().familyId("FAM-9").tenantId("pg.citya").build();
        org.upyog.family.testsupport.JdbcClientTestSupport.stubJdbcClientExtract(jdbcTemplate, List.of(base));
        Optional<Family> found = repository.findByFamilyIdAndTenantId("FAM-9", "pg.citya");
        assertTrue(found.isPresent());
    }

    private static boolean bool(Object result) {
        return Boolean.TRUE.equals(result);
    }
}