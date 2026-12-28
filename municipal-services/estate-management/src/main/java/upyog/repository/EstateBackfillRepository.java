package upyog.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import upyog.repository.builder.EstateBackfillQueryBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * JDBC repository for keyset-paginated user profile backfill on legacy estate allotments.
 */
@Repository
@RequiredArgsConstructor
public class EstateBackfillRepository {

    private final JdbcTemplate jdbcTemplate;
    private final EstateBackfillQueryBuilder queryBuilder;

    /**
     * Returns the count of legacy allotments still needing {@code user_uuid} backfill.
     *
     * @return remaining allotment count
     */
    public long getRemainingCount() {
        Long count = jdbcTemplate.queryForObject(queryBuilder.getRemainingCountQuery(), Long.class);
        return count != null ? count : 0L;
    }

    /**
     * Fetches the next keyset-paginated batch of legacy allotment rows.
     *
     * @param lastId    optional last processed {@code allotment_id}
     * @param batchSize maximum number of rows to fetch
     * @return list of {@link BackfillAllotmentRow}
     */
    public List<BackfillAllotmentRow> fetchBatch(String lastId, int batchSize) {
        List<Object> params = new ArrayList<>();
        String query = queryBuilder.getBatchQuery(lastId, batchSize, params);
        return jdbcTemplate.query(query, params.toArray(), (rs, rowNum) -> new BackfillAllotmentRow(
                rs.getString("allotment_id"),
                rs.getString("tenant_id"),
                rs.getString("user_uuid"),
                rs.getString("mobile_number"),
                rs.getString("allotee_name"),
                rs.getString("email_id"),
                rs.getString("alternate_contact_no")
        ));
    }

    /**
     * Persists resolved {@code userUuid} on an allotment.
     *
     * @param allotmentId the allotment ID
     * @param userUuid    the resolved user UUID
     */
    public void updateUserProfile(String allotmentId, String userUuid) {
        jdbcTemplate.update(queryBuilder.getUpdateProfileQuery(), userUuid, allotmentId);
    }

    /**
     * Projection of a legacy allotment row for backfill processing.
     */
    public record BackfillAllotmentRow(
            String allotmentId,
            String tenantId,
            String userUuid,
            String mobileNumber,
            String alloteeName,
            String emailId,
            String alternateContactNo) {
    }
}
