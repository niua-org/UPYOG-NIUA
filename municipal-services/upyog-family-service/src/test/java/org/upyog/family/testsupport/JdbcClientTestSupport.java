package org.upyog.family.testsupport;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

/**
 * Mockito stubs for {@link org.upyog.family.persistence.support.JdbcClientSupport} read paths.
 */
public final class JdbcClientTestSupport {

    private JdbcClientTestSupport() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void stubJdbcClientQuery(JdbcTemplate jdbcTemplate, Object value) {
        ((org.mockito.stubbing.OngoingStubbing) lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())))
                .thenReturn(value);
        ((org.mockito.stubbing.OngoingStubbing) lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class))))
                .thenReturn(value);
    }

    public static void stubJdbcClientQueryThrows(JdbcTemplate jdbcTemplate, Throwable throwable) {
        lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenThrow(throwable);
        lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class))).thenThrow(throwable);
    }

    @SuppressWarnings("unchecked")
    public static <T> void stubJdbcClientExtract(JdbcTemplate jdbcTemplate, T value) {
        lenient().when(jdbcTemplate.query(any(PreparedStatementCreator.class), any(ResultSetExtractor.class)))
                .thenReturn(value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void stubJdbcClientQuerySequence(JdbcTemplate jdbcTemplate, Object... values) {
        if (values == null || values.length == 0) {
            return;
        }
        org.mockito.stubbing.OngoingStubbing varargStub =
                lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class), any()));
        org.mockito.stubbing.OngoingStubbing noArgStub =
                lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class)));
        varargStub = varargStub.thenReturn(values[0]);
        noArgStub = noArgStub.thenReturn(values[0]);
        for (int i = 1; i < values.length; i++) {
            varargStub = varargStub.thenReturn(values[i]);
            noArgStub = noArgStub.thenReturn(values[i]);
        }
    }
}