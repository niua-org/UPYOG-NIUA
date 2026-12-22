package org.egov.infra.mdms.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

import java.sql.PreparedStatement;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QueryUtilJdbcTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Test
    void query_bindsStatementParameters() throws Exception {
        when(jdbcTemplate.query(eq("SQL"), any(PreparedStatementSetter.class), any(RowMapper.class)))
                .thenReturn(List.of("row"));
        PreparedStatement ps = org.mockito.Mockito.mock(PreparedStatement.class);

        QueryUtil.query(jdbcTemplate, "SQL", List.of("tenant", 10), (rs, rowNum) -> "row");

        org.mockito.ArgumentCaptor<PreparedStatementSetter> setterCaptor =
                org.mockito.ArgumentCaptor.forClass(PreparedStatementSetter.class);
        verify(jdbcTemplate).query(eq("SQL"), setterCaptor.capture(), any(RowMapper.class));
        setterCaptor.getValue().setValues(ps);
        verify(ps).setObject(1, "tenant");
        verify(ps).setObject(2, 10);
    }

    @Test
    void query_withRowMapper_delegatesToJdbcTemplate() {
        List<String> rows = List.of("a");
        when(jdbcTemplate.query(eq("SQL"), any(PreparedStatementSetter.class), any(RowMapper.class)))
                .thenReturn(rows);

        List<String> result = QueryUtil.query(jdbcTemplate, "SQL", List.of("x"), (rs, rowNum) -> "a");

        assertThat(result).isEqualTo(rows);
    }

    @Test
    void query_withResultSetExtractor_delegatesToJdbcTemplate() {
        when(jdbcTemplate.query(eq("SQL"), any(PreparedStatementSetter.class), any(ResultSetExtractor.class)))
                .thenReturn(Map.of("k", 1));

        Object result = QueryUtil.query(jdbcTemplate, "SQL", List.of(1, 2), rs -> Map.of("k", 1));

        assertThat(result).isEqualTo(Map.of("k", 1));
    }

    @Test
    void queryForObject_delegatesWithArgsArray() {
        when(jdbcTemplate.queryForObject(eq("SQL"), eq(Integer.class), any(Object[].class))).thenReturn(5);

        Integer value = QueryUtil.queryForObject(jdbcTemplate, "SQL", List.of("tenant"), Integer.class);

        assertThat(value).isEqualTo(5);
        verify(jdbcTemplate).queryForObject(eq("SQL"), eq(Integer.class), any(Object[].class));
    }
}