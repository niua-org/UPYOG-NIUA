package org.upyog.family.persistence.repository;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.upyog.family.persistence.builder.FamilyQueryBuilder;
import org.upyog.family.persistence.support.JdbcClientSupport;
import org.upyog.family.persistence.rowmapper.UserDocumentRowMapper;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.UserDocument;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Read-only JDBC repository for batch-hydrating asset proof documents from {@code ug_family_document}
 * using {@link FamilyQueryBuilder} and {@link UserDocumentRowMapper}
 * (writes are handled asynchronously via Kafka Persister {@code family-persister.yml}).
 */
@Repository
@Slf4j
public class FamilyDocumentRepository {

    private final JdbcTemplate jdbcTemplate;
    private final FamilyQueryBuilder queryBuilder;
    private final UserDocumentRowMapper rowMapper;

    /**
     * Constructs {@link FamilyDocumentRepository} with JDBC template, query builder, and row mapper.
     *
     * @param jdbcTemplate Spring JDBC template for reading {@code ug_family_document}
     * @param queryBuilder SQL query builder providing parameterized batch lookup queries
     * @param rowMapper    row mapper converting {@code ug_family_document} rows into {@link UserDocument}
     */
    @Autowired
    public FamilyDocumentRepository(JdbcTemplate jdbcTemplate,
                                    FamilyQueryBuilder queryBuilder,
                                    UserDocumentRowMapper rowMapper) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
        this.queryBuilder = Objects.requireNonNull(queryBuilder, "queryBuilder must not be null");
        this.rowMapper = Objects.requireNonNull(rowMapper, "rowMapper must not be null");
    }

    /**
     * Batch-fetches active document records from {@code ug_family_document} keyed by document ID.
     *
     * @param documentIds list of document primary keys referenced by properties, incomes, or vehicles
     * @return map of document ID to {@link UserDocument}
     */
    public Map<String, UserDocument> findDocumentsByIds(List<String> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<String> uniqueIds = documentIds.stream()
                .filter(StringUtils::isNotBlank)
                .map(String::trim)
                .distinct()
                .toList();
        if (uniqueIds.isEmpty()) {
            return Collections.emptyMap();
        }
        String sql = queryBuilder.buildBatchInQuery(
                FamilyQueryBuilder.SELECT_DOCS_BY_IDS_PREFIX, uniqueIds.size(), FamilyQueryBuilder.ACTIVE_DOC_SUFFIX);
        try {
            List<UserDocument> rows = JdbcClientSupport.query(jdbcTemplate, sql, rowMapper, uniqueIds.toArray());
            Map<String, UserDocument> result = new LinkedHashMap<>();
            if (rows != null) {
                for (UserDocument row : rows) {
                    if (row != null && StringUtils.isNotBlank(row.getId())) {
                        result.put(row.getId(), row);
                    }
                }
            }
            return result;
        } catch (DataAccessException ex) {
            log.error("[UPYOG-FAMILY-DOC-REPO] Failed to batch-fetch documents from ug_family_document", ex);
            throw new CustomException(FamilyConstants.ERROR_DB_FETCH_FAILED,
                    FamilyConstants.MSG_FAMILY_DOCUMENTS_FETCH_FAILED);
        }
    }
}
