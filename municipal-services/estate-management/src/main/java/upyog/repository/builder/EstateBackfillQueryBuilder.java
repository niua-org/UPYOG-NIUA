package upyog.repository.builder;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Builds keyset-paginated SQL queries for backfilling {@code user_uuid} on legacy {@code ug_em_allotment_details} rows.
 */
@Component
public class EstateBackfillQueryBuilder {

    /**
     * Builds the count query for allotment rows still needing {@code user_uuid} backfill.
     *
     * @param tenantId         optional tenant filter
     * @param preparedStmtList list populated with prepared statement parameters
     * @return SQL count query
     */
    public String getRemainingCountQuery(String tenantId, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(
                "SELECT COUNT(*) FROM ug_em_allotment_details a " +
                "WHERE (a.user_uuid IS NULL OR a.user_uuid = '' " +
                "OR a.allotee_name IS NOT NULL OR a.mobile_number IS NOT NULL)");
        if (StringUtils.hasText(tenantId)) {
            query.append(" AND a.tenant_id = ?");
            preparedStmtList.add(tenantId);
        }
        return query.toString();
    }

    /**
     * Builds a keyset-paginated batch query for legacy allotment rows needing profile backfill.
     *
     * @param tenantId         optional tenant filter
     * @param lastId           optional last processed {@code allotment_id}
     * @param batchSize        maximum rows to fetch
     * @param preparedStmtList list populated with prepared statement parameters
     * @return parameterized SQL query
     */
    public String getBatchQuery(String tenantId, String lastId, int batchSize, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(
                "SELECT a.allotment_id, a.tenant_id, a.user_uuid, " +
                "a.mobile_number, a.allotee_name, a.email_id, a.alternate_contact_no, " +
                "a.lastmodifiedtime " +
                "FROM ug_em_allotment_details a " +
                "WHERE (a.user_uuid IS NULL OR a.user_uuid = '' " +
                "OR a.allotee_name IS NOT NULL OR a.mobile_number IS NOT NULL)");
        if (StringUtils.hasText(tenantId)) {
            query.append(" AND a.tenant_id = ?");
            preparedStmtList.add(tenantId);
        }
        if (StringUtils.hasText(lastId)) {
            query.append(" AND a.allotment_id > ?");
            preparedStmtList.add(lastId);
        }
        query.append(" ORDER BY a.allotment_id ASC LIMIT ?");
        preparedStmtList.add(batchSize);
        return query.toString();
    }

    /**
     * Builds the guarded update statement for persisting {@code user_uuid}, encrypted PII,
     * clearing legacy {@code allotee_name}/{@code mobile_number}, and updating audit fields.
     *
     * <p>Uses an optimistic {@code lastmodifiedtime} check so concurrent employee updates
     * are never overwritten by stale batch reads. Because clearing {@code allotee_name} and
     * {@code mobile_number} via direct JDBC is irreversible, operators must take a database
     * snapshot/backup before enabling and running {@code /_backfill}.</p>
     *
     * @return parameterized SQL update statement
     */
    public String getUpdateProfileQuery() {
        return "UPDATE ug_em_allotment_details " +
                "SET user_uuid = ?, email_id = ?, alternate_contact_no = ?, " +
                "allotee_name = NULL, mobile_number = NULL, " +
                "lastmodifiedby = ?, lastmodifiedtime = ? " +
                "WHERE allotment_id = ? AND (user_uuid IS NULL OR user_uuid = '' " +
                "OR allotee_name IS NOT NULL OR mobile_number IS NOT NULL) " +
                "AND COALESCE(lastmodifiedtime, -1) = COALESCE(?, -1)";
    }
}
