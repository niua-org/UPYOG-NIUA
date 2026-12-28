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
     * @return SQL count query
     */
    public String getRemainingCountQuery() {
        return "SELECT COUNT(*) FROM ug_em_allotment_details a " +
                "WHERE (a.user_uuid IS NULL OR a.user_uuid = '')";
    }

    /**
     * Builds a keyset-paginated batch query for legacy allotment rows needing profile backfill.
     *
     * @param lastId           optional last processed {@code allotment_id}
     * @param batchSize        maximum rows to fetch
     * @param preparedStmtList list populated with prepared statement parameters
     * @return parameterized SQL query
     */
    public String getBatchQuery(String lastId, int batchSize, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(
                "SELECT a.allotment_id, a.tenant_id, a.user_uuid, " +
                "a.mobile_number, a.allotee_name, a.email_id, a.alternate_contact_no " +
                "FROM ug_em_allotment_details a " +
                "WHERE (a.user_uuid IS NULL OR a.user_uuid = '')");
        if (StringUtils.hasText(lastId)) {
            query.append(" AND a.allotment_id > ?");
            preparedStmtList.add(lastId);
        }
        query.append(" ORDER BY a.allotment_id ASC LIMIT ?");
        preparedStmtList.add(batchSize);
        return query.toString();
    }

    /**
     * Builds the update statement for persisting the backfilled {@code user_uuid} on an allotment.
     *
     * @return parameterized SQL update statement
     */
    public String getUpdateProfileQuery() {
        return "UPDATE ug_em_allotment_details SET user_uuid = ? WHERE allotment_id = ?";
    }
}
