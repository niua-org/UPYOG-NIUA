package org.upyog.cdwm.repository.querybuilder;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Query builder for CND user/address backfill using keyset pagination.
 */
@Component
public class CndBackfillQueryBuilder {

    private static final String BASE_SELECT =
            "SELECT application_id, tenant_id, application_number, applicant_mobile_number, " +
            "user_uuid, address_id, created_by " +
            "FROM ug_cnd_application_details " +
            "WHERE (user_uuid IS NULL OR address_id IS NULL)";

    private static final String BASE_COUNT =
            "SELECT COUNT(*) FROM ug_cnd_application_details " +
            "WHERE (user_uuid IS NULL OR address_id IS NULL)";

    /**
     * Builds the keyset-paginated query to fetch applications needing backfill.
     *
     * @param lastId           The last processed {@code application_id} (exclusive), or {@code null}.
     * @param batchSize        The maximum number of rows to fetch.
     * @param preparedStmtList List to populate with query parameters.
     * @return The SQL query string.
     */
    public String getBackfillBatchQuery(String lastId, int batchSize, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_SELECT);
        if (StringUtils.hasText(lastId)) {
            query.append(" AND application_id > ?");
            preparedStmtList.add(lastId);
        }
        query.append(" ORDER BY application_id ASC LIMIT ?");
        preparedStmtList.add(batchSize);
        return query.toString();
    }

    /**
     * Builds the query to count remaining applications needing backfill.
     *
     * @param lastId           The last processed {@code application_id} (exclusive), or {@code null}.
     * @param preparedStmtList List to populate with query parameters.
     * @return The SQL count query string.
     */
    public String getRemainingCountQuery(String lastId, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_COUNT);
        if (StringUtils.hasText(lastId)) {
            query.append(" AND application_id > ?");
            preparedStmtList.add(lastId);
        }
        return query.toString();
    }
}
