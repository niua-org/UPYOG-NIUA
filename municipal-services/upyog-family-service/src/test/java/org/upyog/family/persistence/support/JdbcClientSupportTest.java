package org.upyog.family.persistence.support;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.upyog.family.testsupport.JdbcClientTestSupport;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JdbcClientSupportTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Test
    void query_withNoParameters_returnsEmptyListWhenJdbcReturnsNull() {
        JdbcClientTestSupport.stubJdbcClientQuery(jdbcTemplate, null);
        List<String> rows = JdbcClientSupport.query(jdbcTemplate, "SELECT 1", (rs, rn) -> "x");
        assertTrue(rows.isEmpty());
    }

    @Test
    void queryStrings_withParameters_mapsRows() {
        JdbcClientTestSupport.stubJdbcClientQuery(jdbcTemplate, List.of("fam-1", "fam-2"));
        List<String> rows = JdbcClientSupport.queryStrings(jdbcTemplate, "SELECT family_id", List.of("uuid"));
        assertEquals(2, rows.size());
        assertEquals("fam-1", rows.get(0));
    }

    @Test
    void query_withResultSetExtractor_delegatesToJdbcClient() {
        JdbcClientTestSupport.stubJdbcClientExtract(jdbcTemplate, List.of("family"));
        List<String> rows = JdbcClientSupport.query(jdbcTemplate, "SELECT ?", rs -> List.of("family"));
        assertEquals(1, rows.size());
    }

    @Test
    void query_withVarargsParameters_delegatesToJdbcClient() {
        JdbcClientTestSupport.stubJdbcClientQuery(jdbcTemplate, List.of("only"));
        List<String> rows = JdbcClientSupport.query(jdbcTemplate, "SELECT ?", (rs, rn) -> "only", "p");
        assertEquals(1, rows.size());
    }
}