package org.upyog.tp.repository.querybuilder;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Builds keyset-paginated SQL queries for backfilling {@code user_uuid} and {@code address_id}.
 */
@Component
public class TpBackfillQueryBuilder {

    private static final String BASE_SELECT =
            "SELECT booking_id, tenant_id, mobile_number, applicant_uuid, address_detail_id " +
            "FROM upyog_rs_tree_pruning_booking_detail " +
            "WHERE (applicant_uuid IS NULL OR address_detail_id IS NULL) ";

    private static final String COUNT_REMAINING =
            "SELECT COUNT(booking_id) FROM upyog_rs_tree_pruning_booking_detail " +
            "WHERE (applicant_uuid IS NULL OR address_detail_id IS NULL)";

    /**
     * Builds the keyset-paginated query to fetch bookings needing backfill.
     *
     * @param lastId           the last processed {@code booking_id} (exclusive), or {@code null} for the first page
     * @param limit            the maximum number of rows to fetch
     * @param preparedStmtList the list to populate with query parameters
     * @return the SQL query string
     */
    public String getBackfillBatchQuery(String lastId, int limit, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_SELECT);
        if (lastId != null && !lastId.isBlank()) {
            query.append("AND booking_id > ? ");
            preparedStmtList.add(lastId);
        }
        query.append("ORDER BY booking_id ASC LIMIT ?");
        preparedStmtList.add(limit);
        return query.toString();
    }

    /**
     * Returns the SQL query to count remaining bookings needing backfill.
     *
     * @return the count SQL query
     */
    public String getRemainingCountQuery() {
        return COUNT_REMAINING;
    }

    /**
     * Returns the SQL query to update {@code user_uuid} and {@code address_id} for a booking.
     *
     * @return the update SQL query
     */
    public String getUpdateUserProfileQuery() {
        return "UPDATE upyog_rs_tree_pruning_booking_detail SET applicant_uuid = ?, address_detail_id = ? WHERE booking_id = ?";
    }
}
