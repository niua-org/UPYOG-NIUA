package org.egov.nationaldashboardingest.repository;

import org.egov.nationaldashboardingest.repository.querybuilder.NSSQueryBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class IngestDataRepositoryTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private NSSQueryBuilder queryBuilder;

    @InjectMocks
    private IngestDataRepository repository;

    @Test
    void findsWhetherRecordsExist() {
        when(queryBuilder.getNSSSearchQuery(anyList(), anyList())).thenReturn("select");
        when(jdbcTemplate.query(eq("select"), any(Object[].class), any(org.springframework.jdbc.core.ResultSetExtractor.class)))
                .thenReturn(true);
        assertTrue(repository.findIfRecordExists(List.of("k1")));
    }

    @Test
    void returnsNullWhenNoJdbcRow() {
        when(queryBuilder.getNSSSearchQuery(anyList(), anyList())).thenReturn("select");
        when(jdbcTemplate.query(eq("select"), any(Object[].class), any(org.springframework.jdbc.core.ResultSetExtractor.class)))
                .thenReturn(null);
        assertNull(repository.findIfRecordExists(List.of("k1")));
    }

    @Test
    void jdbcExtractorHandlesEmptyResultSet() throws Exception {
        when(queryBuilder.getNSSSearchQuery(anyList(), anyList())).thenReturn("select");
        when(jdbcTemplate.query(eq("select"), any(Object[].class), any(org.springframework.jdbc.core.ResultSetExtractor.class)))
                .thenAnswer(invocation -> {
                    org.springframework.jdbc.core.ResultSetExtractor<Boolean> extractor =
                            invocation.getArgument(2);
                    java.sql.ResultSet rs = org.mockito.Mockito.mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(false);
                    return extractor.extractData(rs);
                });
        assertNull(repository.findIfRecordExists(List.of("k1")));
    }

    @Test
    void jdbcExtractorReadsBooleanFromResultSet() throws Exception {
        when(queryBuilder.getNSSSearchQuery(anyList(), anyList())).thenReturn("select");
        when(jdbcTemplate.query(eq("select"), any(Object[].class), any(org.springframework.jdbc.core.ResultSetExtractor.class)))
                .thenAnswer(invocation -> {
                    org.springframework.jdbc.core.ResultSetExtractor<Boolean> extractor =
                            invocation.getArgument(2);
                    java.sql.ResultSet rs = org.mockito.Mockito.mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getBoolean(1)).thenReturn(true);
                    return extractor.extractData(rs);
                });
        assertTrue(repository.findIfRecordExists(List.of("k1")));
    }
}