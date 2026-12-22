package org.upyog.cdwm.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.upyog.cdwm.repository.querybuilder.CndBackfillQueryBuilder;

/**
 * Repository for reading and updating CND application records during backfill.
 */
@Repository
public class CndBackfillRepository {

    private final JdbcTemplate jdbcTemplate;
    private final CndBackfillQueryBuilder queryBuilder;

    /**
     * Constructs a {@link CndBackfillRepository}.
     *
     * @param jdbcTemplate JDBC template for database access.
     * @param queryBuilder Query builder for backfill queries.
     */
    public CndBackfillRepository(JdbcTemplate jdbcTemplate, CndBackfillQueryBuilder queryBuilder) {
        this.jdbcTemplate = jdbcTemplate;
        this.queryBuilder = queryBuilder;
    }

    /**
     * Fetches a batch of applications needing backfill using keyset pagination.
     *
     * @param lastId    The last processed {@code application_id} (exclusive), or {@code null}.
     * @param batchSize Maximum number of records to return.
     * @return List of row maps.
     */
    public List<Map<String, Object>> fetchBackfillBatch(String lastId, int batchSize) {
        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getBackfillBatchQuery(lastId, batchSize, params);
        return jdbcTemplate.queryForList(sql, params.toArray());
    }

    /**
     * Counts remaining applications needing backfill after {@code lastId}.
     *
     * @param lastId The last processed {@code application_id} (exclusive), or {@code null}.
     * @return Count of remaining records.
     */
    public long countRemaining(String lastId) {
        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getRemainingCountQuery(lastId, params);
        Long count = jdbcTemplate.queryForObject(sql, Long.class, params.toArray());
        return count != null ? count : 0L;
    }

    /**
     * Updates {@code user_uuid} and {@code address_id} for a single application.
     *
     * @param applicationId The application ID.
     * @param userUuid      The resolved user UUID.
     * @param addressId     The resolved address ID.
     */
    public void updateUserAndAddress(String applicationId, String userUuid, Long addressId) {
        jdbcTemplate.update(
                "UPDATE ug_cnd_application_details SET user_uuid = ?, address_id = ? WHERE application_id = ?",
                userUuid, addressId, applicationId);
    }
}
