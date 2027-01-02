package org.upyog.family.persistence.support;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Collections;
import java.util.List;

/**
 * JDBC read helpers using {@link JdbcClient} instead of deprecated {@link JdbcTemplate} query overloads.
 */
public final class JdbcClientSupport {

    private JdbcClientSupport() {
    }

    public static <T> List<T> query(JdbcTemplate jdbcTemplate, String sql, RowMapper<T> rowMapper, Object... parameters) {
        JdbcClient.StatementSpec spec = JdbcClient.create(jdbcTemplate).sql(sql);
        if (parameters != null && parameters.length > 0) {
            spec = spec.params(parameters);
        }
        List<T> rows = spec.query(rowMapper).list();
        return rows != null ? rows : Collections.emptyList();
    }

    public static <T> T query(JdbcTemplate jdbcTemplate, String sql, ResultSetExtractor<T> extractor, Object... parameters) {
        JdbcClient.StatementSpec spec = JdbcClient.create(jdbcTemplate).sql(sql);
        if (parameters != null && parameters.length > 0) {
            spec = spec.params(parameters);
        }
        return spec.query(extractor);
    }

    public static List<String> queryStrings(JdbcTemplate jdbcTemplate, String sql, List<Object> parameters) {
        JdbcClient.StatementSpec spec = JdbcClient.create(jdbcTemplate).sql(sql);
        if (parameters != null && !parameters.isEmpty()) {
            spec = spec.params(parameters);
        }
        List<String> rows = spec.query(String.class).list();
        return rows != null ? rows : Collections.emptyList();
    }
}