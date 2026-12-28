package org.egov.ewst.repository.builder;

import org.springframework.stereotype.Component;

/**
 * Query builder for {@code ewaste-services} legacy user/address backfill operations.
 */
@Component
public class EwasteBackfillQueryBuilder {

    /** Parameterized keyset-paginated SQL query to fetch legacy {@code eg_ew_requests} rows. */
    public static final String SELECT_LEGACY_ROWS_QUERY =
            "SELECT rq.id, rq.tenantid, rq.createdby "
                    + "FROM eg_ew_requests rq "
                    + "WHERE rq.tenantid = ? AND rq.user_uuid IS NULL AND (CAST(? AS VARCHAR) IS NULL OR rq.id > CAST(? AS VARCHAR)) "
                    + "ORDER BY rq.id ASC LIMIT ?";

    /** Parameterized SQL query to count legacy {@code eg_ew_requests} rows pending backfill. */
    public static final String COUNT_LEGACY_ROWS_QUERY =
            "SELECT COUNT(*) FROM eg_ew_requests WHERE tenantid = ? AND user_uuid IS NULL";

    /** Parameterized SQL update statement to set {@code user_uuid} and {@code address_id}. */
    public static final String UPDATE_REFERENCE_QUERY =
            "UPDATE eg_ew_requests SET user_uuid = ?, address_id = ? WHERE id = ?";

    private EwasteBackfillQueryBuilder() {
    }
}
