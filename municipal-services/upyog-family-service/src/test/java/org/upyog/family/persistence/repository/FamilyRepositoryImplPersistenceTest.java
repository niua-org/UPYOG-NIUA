package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.LineageActionType;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.persistence.builder.FamilyQueryBuilder;
import org.upyog.family.persistence.rowmapper.FamilyRowMapper;
import org.upyog.family.testsupport.MockResultSetSupport;
import org.upyog.family.util.FamilyJsonConverter;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyLineage;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;

import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

@ExtendWith(MockitoExtension.class)
class FamilyRepositoryImplPersistenceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private FamilyRepositoryImpl repository;

    @BeforeEach
    void setUp() {
        FamilyConfiguration cfg = FamilyConfiguration.builder().defaultLimit(10).maxLimit(100).defaultOffset(0).build();
        repository = new FamilyRepositoryImpl(
                jdbcTemplate,
                new FamilyQueryBuilder(cfg),
                new FamilyRowMapper(new ObjectMapper()),
                new FamilyJsonConverter(new ObjectMapper()));
    }

    @Test
    @DisplayName("save assigns ids and inserts family and member rows")
    void save_PersistsFamilyAndMembers() {
        FamilyMember member = FamilyMember.builder()
                .userUuid("u1")
                .relationshipWithHead("HEAD")
                .isHead(true)
                .active(true)
                .status(MemberStatus.ACTIVE)
                .auditDetails(AuditDetails.builder().createdBy("c").createdTime(1L).lastModifiedBy("c").lastModifiedTime(1L).build())
                .build();
        Family family = Family.builder()
                .familyId("FAM-1")
                .tenantId("pg.citya")
                .headUserUuid("u1")
                .category("GENERAL")
                .status(FamilyStatus.ACTIVE)
                .members(List.of(member))
                .auditDetails(AuditDetails.builder().createdBy("c").createdTime(1L).lastModifiedBy("c").lastModifiedTime(1L).build())
                .build();

        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        Family saved = repository.save(family);
        assertEquals("FAM-1", saved.getFamilyId());
        assertEquals("pg.citya", member.getTenantId());
        verify(jdbcTemplate, atLeastOnce()).update(eq(FamilyQueryBuilder.INSERT_FAMILY_SQL), any(Object[].class));
    }

    @Test
    @DisplayName("update inserts new member when id missing and updates when member exists")
    void update_InsertAndUpdateMembers() {
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.queryForObject(eq(FamilyQueryBuilder.EXISTS_MEMBER_SQL), eq(Integer.class), any()))
                .thenReturn(1, 0);

        FamilyMember existing = FamilyMember.builder().id("mem-1").userUuid("u1").active(false).build();
        FamilyMember fresh = FamilyMember.builder().userUuid("u2").relationshipWithHead("SON").build();
        Family family = Family.builder()
                .familyId("FAM-2")
                .tenantId("pg.citya")
                .status(FamilyStatus.ACTIVE)
                .members(List.of(existing, fresh))
                .auditDetails(AuditDetails.builder().lastModifiedBy("c").lastModifiedTime(2L).build())
                .build();

        repository.update(family);
        verify(jdbcTemplate, atLeastOnce()).update(eq(FamilyQueryBuilder.UPDATE_MEMBER_SQL), any(Object[].class));
        verify(jdbcTemplate, atLeastOnce()).update(eq(FamilyQueryBuilder.INSERT_MEMBER_SQL), any(Object[].class));
    }

    @Test
    @DisplayName("saveLineage assigns id when blank")
    void saveLineage_AssignsId() {
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        FamilyLineage lineage = FamilyLineage.builder()
                .parentFamilyId("FAM-A")
                .childFamilyId("FAM-B")
                .actionType(LineageActionType.SPLIT)
                .reason("split")
                .build();
        repository.saveLineage(lineage);
        assertFalse(lineage.getId().isBlank());
    }

    @Test
    @DisplayName("findByFamilyIdAndTenantId returns empty when args blank")
    void findByFamilyIdAndTenantId_Blank() {
        assertTrue(repository.findByFamilyIdAndTenantId(" ", "pg").isEmpty());
    }

    @Test
    @DisplayName("findLineageByFamilyId maps rows")
    @SuppressWarnings("unchecked")
    void findLineageByFamilyId_Maps() throws Exception {
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put("id", "lin-1");
        cols.put("parent_family_id", "FAM-P");
        cols.put("child_family_id", "FAM-C");
        cols.put("action_type", "SPLIT");
        cols.put("reason", "test");
        cols.put("created_time", 99L);
        ResultSet rs = MockResultSetSupport.resultSet(cols);
        var answer = (org.mockito.stubbing.Answer<List<FamilyLineage>>) inv -> {
            RowMapper<FamilyLineage> mapper = inv.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        };
        org.mockito.Mockito.lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object.class), any(Object.class)))
                .thenAnswer(answer);
        org.mockito.Mockito.lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenAnswer(answer);
        org.mockito.Mockito.lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class))).thenAnswer(answer);
        List<FamilyLineage> lineages = repository.findLineageByFamilyId("FAM-P");
        assertEquals(1, lineages.size());
        assertEquals(LineageActionType.SPLIT, lineages.get(0).getActionType());
    }

    @Test
    @DisplayName("search hydrates addresses and throws CustomException on address hydration failure")
    @SuppressWarnings("unchecked")
    void search_AddressHydrationFailure() {
        Family family = Family.builder().familyId("FAM-3").tenantId("pg.citya").members(List.of()).build();
        org.upyog.family.testsupport.JdbcClientTestSupport.stubJdbcClientExtract(jdbcTemplate, List.of(family));
        org.upyog.family.testsupport.JdbcClientTestSupport.stubJdbcClientQueryThrows(jdbcTemplate,
                new DataRetrievalFailureException("db"));

        FamilySearchCriteria criteria = FamilySearchCriteria.builder().familyId("FAM-3").tenantId("pg.citya").build();
        CustomExceptionTestSupport.assertThrows( () -> repository.search(criteria));
    }
}