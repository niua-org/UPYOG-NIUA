package org.upyog.tp.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.upyog.tp.repository.querybuilder.TpBackfillQueryBuilder;
import digit.models.coremodels.user.AddressV2;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;

import java.util.ArrayList;
import java.util.List;

/**
 * Repository for reading and updating bookings during user-profile backfill.
 */
@Repository
@RequiredArgsConstructor
public class TpBackfillRepository {

    private final JdbcTemplate jdbcTemplate;
    private final TpBackfillQueryBuilder queryBuilder;

    /**
     * Fetches a keyset-paginated batch of bookings needing backfill.
     *
     * @param lastId the last processed {@code booking_id}, or {@code null} for the first batch
     * @param limit  the maximum batch size
     * @return list of typed {@link BackfillBookingRow} records
     */
    public List<BackfillBookingRow> fetchBatch(String lastId, int limit) {
        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getBackfillBatchQuery(lastId, limit, params);
        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new BackfillBookingRow(
                        rs.getString("booking_id"),
                        rs.getString("tenant_id"),
                        rs.getString("mobile_number"),
                        rs.getString("applicant_uuid"),
                        rs.getString("address_detail_id")),
                params.toArray());
    }

    /**
     * Counts the number of bookings still needing backfill.
     *
     * @return remaining booking count
     */
    public long getRemainingCount() {
        Long count = jdbcTemplate.queryForObject(queryBuilder.getRemainingCountQuery(), Long.class);
        return count != null ? count : 0L;
    }

    /**
     * Updates {@code applicant_uuid} and {@code address_detail_id} for a single booking.
     *
     * @param bookingId       the booking ID
     * @param applicantUuid   the resolved applicant UUID
     * @param addressDetailId the resolved address detail ID
     */
    public void updateUserProfile(String bookingId, String applicantUuid, String addressDetailId) {
        jdbcTemplate.update(queryBuilder.getUpdateUserProfileQuery(), applicantUuid, addressDetailId, bookingId);
    }

    /**
     * Fetches legacy applicant details for a booking, or {@code null} if none exist.
     *
     * @param bookingId the booking ID
     * @return legacy {@link ApplicantDetail} or {@code null}
     */
    public ApplicantDetail fetchLegacyApplicant(String bookingId) {
        List<ApplicantDetail> rows = jdbcTemplate.query(
                queryBuilder.getLegacyApplicantQuery(),
                (rs, rowNum) -> ApplicantDetail.builder()
                        .name(rs.getString("name"))
                        .mobileNumber(rs.getString("mobile_number"))
                        .emailId(rs.getString("email_id"))
                        .build(),
                bookingId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * Fetches legacy address details and coordinates for a booking, or {@code null} if none exist.
     *
     * @param bookingId the booking ID
     * @return {@link TreePruningBookingDetail} populated with legacy address and coordinates, or {@code null}
     */
    public TreePruningBookingDetail fetchLegacyAddressDetail(String bookingId) {
        List<TreePruningBookingDetail> rows = jdbcTemplate.query(
                queryBuilder.getLegacyAddressQuery(),
                (rs, rowNum) -> TreePruningBookingDetail.builder()
                        .latitude(rs.getBigDecimal("latitude"))
                        .longitude(rs.getBigDecimal("longitude"))
                        .address(AddressV2.builder()
                                .houseNumber(rs.getString("house_no"))
                                .address(rs.getString("address_line_1"))
                                .address2(rs.getString("address_line_2"))
                                .streetName(rs.getString("street_name"))
                                .landmark(rs.getString("landmark"))
                                .city(org.apache.commons.lang3.StringUtils.isNotBlank(rs.getString("city_code")) ? rs.getString("city_code") : rs.getString("city"))
                                .locality(org.apache.commons.lang3.StringUtils.isNotBlank(rs.getString("locality_code")) ? rs.getString("locality_code") : rs.getString("locality"))
                                .pinCode(rs.getString("pincode"))
                                .build())
                        .build(),
                bookingId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * Typed projection of a legacy booking row pending user-profile backfill.
     */
    public record BackfillBookingRow(
            String bookingId,
            String tenantId,
            String mobileNumber,
            String applicantUuid,
            String addressDetailId) {
    }
}
