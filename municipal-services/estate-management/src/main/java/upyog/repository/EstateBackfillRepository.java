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
     * @param tenantId optional tenant filter
     * @return remaining allotment count
     */
    public long getRemainingCount(String tenantId) {
        List<Object> params = new ArrayList<>();
        String query = queryBuilder.getRemainingCountQuery(tenantId, params);
        Long count = jdbcTemplate.queryForObject(query, params.toArray(), Long.class);
        return count != null ? count : 0L;
    }

    /**
     * Fetches the next keyset-paginated batch of legacy allotment rows.
     *
     * @param tenantId  optional tenant filter
     * @param lastId    optional last processed {@code allotment_id}
     * @param batchSize maximum number of rows to fetch
     * @return list of {@link BackfillAllotmentRow}
     */
    public List<BackfillAllotmentRow> fetchBatch(String tenantId, String lastId, int batchSize) {
        List<Object> params = new ArrayList<>();
        String query = queryBuilder.getBatchQuery(tenantId, lastId, batchSize, params);
        return jdbcTemplate.query(query, params.toArray(), (rs, rowNum) -> new BackfillAllotmentRow(
                rs.getString("allotment_id"),
                rs.getString("tenant_id"),
                rs.getString("user_uuid"),
                rs.getString("mobile_number"),
                rs.getString("allotee_name"),
                rs.getString("email_id"),
                rs.getString("alternate_contact_no"),
                rs.getObject("lastmodifiedtime", Long.class)
        ));
    }

    /**
     * Persists resolved {@code userUuid}, encrypted {@code emailId} and {@code alternateContactNo},
     * clears legacy {@code allotee_name}/{@code mobile_number}, and records audit metadata.
     *
     * @param allotmentId        the allotment ID
     * @param userUuid           the resolved user UUID
     * @param emailId            encrypted email ID (or {@code null})
     * @param alternateContactNo encrypted alternate contact number (or {@code null})
     * @param lastModifiedBy     the operator user UUID
     * @param lastModifiedTime   the update epoch timestamp
     * @return number of rows updated (0 if already backfilled concurrently)
     */
    public int updateUserProfile(String allotmentId, String userUuid, String emailId,
                                 String alternateContactNo, String lastModifiedBy, long lastModifiedTime,
                                 Long expectedLastModifiedTime) {
        return jdbcTemplate.update(queryBuilder.getUpdateProfileQuery(),
                userUuid, emailId, alternateContactNo, lastModifiedBy, lastModifiedTime,
                allotmentId, expectedLastModifiedTime);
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
            String alternateContactNo,
            Long lastModifiedTime) {
        public BackfillAllotmentRow(String allotmentId, String tenantId, String userUuid,
                                    String mobileNumber, String alloteeName,
                                    String emailId, String alternateContactNo) {
            this(allotmentId, tenantId, userUuid, mobileNumber, alloteeName, emailId, alternateContactNo, null);
        }
    }
}
