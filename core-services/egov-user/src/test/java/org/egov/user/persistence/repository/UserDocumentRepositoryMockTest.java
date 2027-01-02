package org.egov.user.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.user.domain.model.UserDocument;
import org.egov.user.testsupport.FixedTestTime;
import org.egov.user.repository.builder.UserDocumentQueryBuilder;
import org.egov.user.web.contract.document.UserDocumentSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserDocumentRepositoryMockTest {

    @Mock private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    private UserDocumentRepository repository;
    private UserDocumentQueryBuilder queryBuilder;

    @BeforeEach
    void setUp() {
        queryBuilder = new UserDocumentQueryBuilder();
        repository = new UserDocumentRepository(namedParameterJdbcTemplate, new ObjectMapper(), queryBuilder);
    }

    @Test
    void create_generatesIdAndResolvesUserIds() throws SQLException {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(Collections.emptyList())
                .thenReturn(List.of(77L));

        UserDocument doc = UserDocument.builder()
                .userUuid("uuid-doc")
                .tenantId("pb")
                .filestoreId("fs-1")
                .documentType("AADHAAR")
                .referenceType("PROFILE")
                .referenceId("ref-1")
                .additionalDetails(Map.of("k", "v"))
                .build();

        UserDocument saved = repository.create(doc);

        assertThat(saved.getId()).isNotBlank();
        assertThat(saved.getUserId()).isEqualTo(77L);
        verify(namedParameterJdbcTemplate).update(eq(queryBuilder.getInsertQuery()), anyMap());
    }

    @Test
    void create_reusesExistingDocumentIdByNaturalKey() {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(List.of("existing-id"));

        UserDocument doc = UserDocument.builder()
                .userUuid("u1")
                .filestoreId("fs")
                .referenceType("PROFILE")
                .referenceId("r1")
                .build();

        assertThat(repository.create(doc).getId()).isEqualTo("existing-id");
    }

    @Test
    void create_foreignDocumentId_generatesNewId() {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(List.of("other-owner"));

        UserDocument doc = UserDocument.builder()
                .id("claimed-id")
                .userUuid("owner")
                .build();

        String createdId = repository.create(doc).getId();
        assertThat(createdId).isNotEqualTo("claimed-id");
    }

    @Test
    void update_and_delete_executeJdbc() {
        UserDocument doc = UserDocument.builder()
                .id("d1")
                .userUuid("u")
                .userId(1L)
                .build();

        repository.update(doc);
        repository.delete("d1", "actor");

        verify(namedParameterJdbcTemplate).update(eq(queryBuilder.getUpdateQuery()), anyMap());
        verify(namedParameterJdbcTemplate).update(eq(queryBuilder.getSoftDeleteQuery()), anyMap());
    }

    @Test
    void search_mapsRowsViaPrivateMapper() throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("id")).thenReturn("doc-1");
        when(rs.getString("user_uuid")).thenReturn("uuid");
        when(rs.getLong("user_id")).thenReturn(9L);
        when(rs.wasNull()).thenReturn(false);
        when(rs.getString("tenant_id")).thenReturn("pb");
        when(rs.getString("document_type")).thenReturn("PAN");
        when(rs.getString("document_uid")).thenReturn("uid");
        when(rs.getString("filestore_id")).thenReturn("fs");
        when(rs.getString("file_name")).thenReturn("file.pdf");
        when(rs.getBoolean("is_verified")).thenReturn(true);
        when(rs.getBoolean("active")).thenReturn(true);
        when(rs.getString("reference_type")).thenReturn("PROFILE");
        when(rs.getString("reference_id")).thenReturn("r");
        when(rs.getString("createdby")).thenReturn("c");
        when(rs.getTimestamp("createddate")).thenReturn(new Timestamp(FixedTestTime.EPOCH_MILLIS));
        when(rs.getString("lastmodifiedby")).thenReturn("m");
        when(rs.getTimestamp("lastmodifieddate")).thenReturn(new Timestamp(FixedTestTime.EPOCH_MILLIS));
        when(rs.getString("additional_details")).thenReturn("{\"a\":1}");

        ArgumentCaptor<RowMapper<UserDocument>> mapperCaptor = ArgumentCaptor.forClass(RowMapper.class);
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), mapperCaptor.capture()))
                .thenAnswer(inv -> List.of(mapperCaptor.getValue().mapRow(rs, 0)));

        List<UserDocument> docs = repository.search(UserDocumentSearchCriteria.builder().userUuid("uuid").build());

        assertThat(docs).hasSize(1);
        assertThat(docs.get(0).getDocumentType()).isEqualTo("PAN");
    }

    @Test
    void lookupHelpers_returnNullOnBlankOrErrors() {
        assertThat(repository.findDocumentId(null, "t", "r", "f")).isNull();
        assertThat(repository.findDocumentIdByFilestoreId(" ", "f")).isNull();
        assertThat(repository.findUserUuidByDocumentId("")).isNull();

        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenThrow(new RuntimeException("fail"));
        assertThat(repository.resolveUserIdByUuid("uuid")).isNull();
        assertThat(repository.resolveUserUuidById(1L)).isNull();
    }
}