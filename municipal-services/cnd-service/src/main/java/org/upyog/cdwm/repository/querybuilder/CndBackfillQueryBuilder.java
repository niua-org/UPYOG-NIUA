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
            "SELECT ucad.application_id, ucad.tenant_id, ucad.application_number, " +
            "COALESCE(ucad.applicant_mobile_number, app.mobile_number) AS applicant_mobile_number, " +
            "app.name_of_applicant, app.email_id, app.alternate_mobile_number, " +
            "addr.house_number, addr.address_line_1, addr.address_line_2, addr.landmark, " +
            "addr.city, addr.locality, addr.pincode, addr.address_type, " +
            "ucad.applicant_detail_id AS user_uuid, " +
            "CASE WHEN ucad.address_detail_id ~ '^[0-9]+$' THEN CAST(ucad.address_detail_id AS BIGINT) END AS address_id, " +
            "ucad.created_by " +
            "FROM ug_cnd_application_details ucad " +
            "LEFT JOIN ug_cnd_applicant_details_archive app ON app.application_id = ucad.application_id " +
            "LEFT JOIN ug_cnd_address_details_archive addr ON addr.application_id = ucad.application_id " +
            "WHERE (ucad.applicant_detail_id IS NULL OR ucad.address_detail_id IS NULL)";

    private static final String BASE_COUNT =
            "SELECT COUNT(*) FROM ug_cnd_application_details ucad " +
            "WHERE (ucad.applicant_detail_id IS NULL OR ucad.address_detail_id IS NULL)";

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
            query.append(" AND ucad.application_id > ?");
            preparedStmtList.add(lastId);
        }
        query.append(" ORDER BY ucad.application_id ASC LIMIT ?");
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
            query.append(" AND ucad.application_id > ?");
            preparedStmtList.add(lastId);
        }
        return query.toString();
    }

    /**
     * Returns the SQL query to update {@code applicant_detail_id} and {@code address_detail_id}
     * for a single application during backfill.
     *
     * @return The parameterized UPDATE query string.
     */
    public String getBackfillUpdateQuery() {
        return "UPDATE ug_cnd_application_details SET " +
                "applicant_detail_id = COALESCE(?, applicant_detail_id), " +
                "address_detail_id = COALESCE(?, address_detail_id) " +
                "WHERE application_id = ?";
    }
}
