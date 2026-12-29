
package org.upyog.adv.repository.querybuilder;

import digit.models.coremodels.user.AddressV2;
import org.springframework.stereotype.Component;

/**
 * Builds SQL queries required for backfilling legacy advertisement booking
 * records with user and address information.
 *
 * <p>This class provides queries to:
 * <ul>
 *     <li>Fetch legacy booking records where the user UUID is not populated.</li>
 *     <li>Update the booking record with the corresponding user UUID and address ID.</li>
 *     <li>Update the associated booking audit record.</li>
 *     <li>Count the remaining booking records pending backfill.</li>
 * </ul>
 *
 * <p>This class only provides SQL query definitions. Query execution and
 * transaction management should be handled by the repository or service layer.
 */
@Component
public class BookingBackfillQueryBuilder {

    /**
     * SQL query to fetch legacy booking records that have not yet been
     * associated with a user UUID.
     *
     * <p>The query retrieves booking details, applicant information, and
     * address details using the booking ID and applicant detail ID.
     * AddressV2 information is optional; therefore, a LEFT JOIN is used.
     *
     * <p>The LIMIT parameter determines the maximum number of records
     * retrieved in a single batch.
     */
    public static final String SELECT_LEGACY_ROWS = """
            SELECT
                b.booking_id,
                b.tenant_id,
                a.applicant_name,
                a.applicant_mobile_no,
                a.applicant_email_id,
                addr.house_no,
                addr.street_name,
                addr.address_line_1,
                addr.address_line_2,
                addr.landmark,
                addr.locality,
                addr.city,
                addr.pincode
            FROM public.eg_adv_booking_detail b
            JOIN public.eg_adv_applicant_detail_archive a
                ON b.booking_id = a.booking_id
            LEFT JOIN public.eg_adv_address_detail_archive addr
                ON a.applicant_detail_id = addr.applicant_detail_id
            WHERE b.user_uuid IS NULL
              AND b.booking_id > ?
            ORDER BY b.booking_id
            LIMIT ?
            """;

    /**
     * SQL query to update the user UUID and address ID in the main
     * advertisement booking detail table.
     *
     * <p>Expected parameters:
     * <ol>
     *     <li>User UUID</li>
     *     <li>AddressV2 ID</li>
     *     <li>Booking ID</li>
     * </ol>
     */
    public static final String UPDATE_BOOKING = """
            UPDATE public.eg_adv_booking_detail
            SET user_uuid = ?, address_id = ?
            WHERE booking_id = ?
            """;

    /**
     * SQL query to update the user UUID and address ID in the
     * advertisement booking audit table.
     *
     * <p>Expected parameters:
     * <ol>
     *     <li>User UUID</li>
     *     <li>AddressV2 ID</li>
     *     <li>Booking ID</li>
     * </ol>
     */
    public static final String UPDATE_BOOKING_AUDIT = """
            UPDATE public.eg_adv_booking_detail_audit
            SET user_uuid = ?, address_id = ?
            WHERE booking_id = ?
            """;

    /**
     * SQL query to count the number of booking records that are still
     * pending backfill because their user UUID is null.
     *
     * @return total number of booking records pending backfill
     */
    public static final String COUNT_REMAINING = """
            SELECT COUNT(*)
            FROM public.eg_adv_booking_detail b
            JOIN public.eg_adv_applicant_detail_archive a
                ON b.booking_id = a.booking_id
            WHERE b.user_uuid IS NULL
            """;
}
