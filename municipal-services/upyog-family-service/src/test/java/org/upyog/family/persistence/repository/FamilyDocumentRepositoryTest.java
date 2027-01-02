package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.upyog.family.testsupport.JdbcClientTestSupport;
import org.upyog.family.persistence.builder.FamilyQueryBuilder;
import org.upyog.family.persistence.rowmapper.UserDocumentRowMapper;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.FamilyJsonConverter;
import org.upyog.family.web.contract.UserDocument;

import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link FamilyDocumentRepository}, {@link FamilyQueryBuilder}, and
 * {@link UserDocumentRowMapper} verifying read-only batch lookup against {@code ug_family_document}.
 */
@ExtendWith(MockitoExtension.class)
class FamilyDocumentRepositoryTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private FamilyDocumentRepository repository;

    @BeforeEach
    void setUp() {
        FamilyQueryBuilder queryBuilder = new FamilyQueryBuilder(new org.upyog.family.config.FamilyConfiguration());
        UserDocumentRowMapper rowMapper = new UserDocumentRowMapper(new FamilyJsonConverter(new ObjectMapper()));
        repository = new FamilyDocumentRepository(jdbcTemplate, queryBuilder, rowMapper);
    }

    @Test
    @DisplayName("findDocumentsByIds queries ug_family_document and restores metadata from additional_details")
    @SuppressWarnings("unchecked")
    void findDocumentsByIds_MapsUgFamilyDocumentRows() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("id")).thenReturn("doc-1");
        when(rs.getString("owner_id")).thenReturn("inc-uuid-1");
        when(rs.getString("owner_type")).thenReturn(AssetConstants.DOC_REF_TYPE_INCOME_SALARY);
        when(rs.getString("tenant_id")).thenReturn("pg.citya");
        when(rs.getString("document_type")).thenReturn("SALARY_SLIP");
        when(rs.getString("filestore_id")).thenReturn("fs-salary-99");
        when(rs.getObject("active")).thenReturn(true);
        when(rs.getBoolean("active")).thenReturn(true);
        when(rs.getString("additional_details")).thenReturn("{\"userUuid\":\"member-uuid-1\",\"fileName\":\"salary.pdf\"}");
        when(rs.getString("created_by")).thenReturn("actor-1");
        when(rs.getObject("created_time")).thenReturn(1000L);
        when(rs.getLong("created_time")).thenReturn(1000L);
        when(rs.getString("last_modified_by")).thenReturn("actor-1");
        when(rs.getObject("last_modified_time")).thenReturn(1000L);
        when(rs.getLong("last_modified_time")).thenReturn(1000L);

        var answer = (org.mockito.stubbing.Answer<List<UserDocument>>) inv -> {
            RowMapper<UserDocument> mapper = inv.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        };
        org.mockito.Mockito.lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenAnswer(answer);
        org.mockito.Mockito.lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class))).thenAnswer(answer);

        Map<String, UserDocument> result = repository.findDocumentsByIds(List.of("doc-1"));

        assertEquals(1, result.size());
        UserDocument mapped = result.get("doc-1");
        assertNotNull(mapped);
        assertEquals("fs-salary-99", mapped.getFilestoreId());
        assertEquals(AssetConstants.DOC_REF_TYPE_INCOME_SALARY, mapped.getReferenceType());
        assertEquals("inc-uuid-1", mapped.getReferenceId());
        assertEquals("member-uuid-1", mapped.getUserUuid());
        assertEquals("salary.pdf", mapped.getFileName());
    }
}
