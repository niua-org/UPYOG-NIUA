package org.egov.ewst.repository;

import java.util.List;
import java.util.Map;
import org.egov.ewst.repository.builder.EwasteBackfillQueryBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Repository for {@code ewaste-services} legacy user/address backfill queries and updates.
 */
@Repository
public class EwasteBackfillRepository {

    private final JdbcTemplate jdbcTemplate;

    /**
     * Constructs {@link EwasteBackfillRepository} with the required {@link JdbcTemplate}.
     *
     * @param jdbcTemplate JDBC template for executing parameterized backfill queries
     */
    public EwasteBackfillRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Counts legacy {@code eg_ew_requests} rows for {@code tenantId} where {@code user_uuid IS NULL}.
     *
     * @param tenantId tenant identifier
     * @return count of pending rows
     */
    public long countPending(String tenantId) {
        Long count = jdbcTemplate.queryForObject(
                EwasteBackfillQueryBuilder.COUNT_LEGACY_ROWS_QUERY, Long.class, tenantId);
        return count != null ? count : 0L;
    }

    /**
     * Fetches a keyset-paginated batch of legacy {@code eg_ew_requests} rows pending backfill.
     *
     * @param tenantId  tenant identifier
     * @param lastId    optional keyset cursor
     * @param batchSize maximum number of rows to fetch
     * @return list of legacy row maps
     */
    public List<Map<String, Object>> findLegacyBatch(String tenantId, String lastId, int batchSize) {
        return jdbcTemplate.queryForList(
                EwasteBackfillQueryBuilder.SELECT_LEGACY_ROWS_QUERY, tenantId, lastId, lastId, batchSize);
    }

    /**
     * Updates {@code user_uuid} and {@code address_id} on a legacy {@code eg_ew_requests} row.
     *
     * @param userUuid resolved {@code egov-user} UUID
     * @param addressId resolved {@code eg_user_address} ID (nullable)
     * @param id       {@code eg_ew_requests.id}
     */
    public void updateUserAndAddressRef(String userUuid, Long addressId, String id) {
        jdbcTemplate.update(EwasteBackfillQueryBuilder.UPDATE_REFERENCE_QUERY, userUuid, addressId, id);
    }
}
