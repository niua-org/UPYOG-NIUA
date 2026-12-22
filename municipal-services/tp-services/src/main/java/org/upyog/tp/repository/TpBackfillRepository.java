package org.upyog.tp.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.upyog.tp.repository.querybuilder.TpBackfillQueryBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
     * @return list of booking rows as column maps
     */
    public List<Map<String, Object>> fetchBatch(String lastId, int limit) {
        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getBackfillBatchQuery(lastId, limit, params);
        return jdbcTemplate.queryForList(sql, params.toArray());
    }

    /**
     * Counts the number of bookings still needing backfill.
     *
     * @return remaining booking count
     */
    public long countRemaining() {
        Long count = jdbcTemplate.queryForObject(queryBuilder.getRemainingCountQuery(), Long.class);
        return count != null ? count : 0L;
    }

    /**
     * Updates {@code user_uuid} and {@code address_id} for a single booking.
     *
     * @param bookingId the booking ID
     * @param userUuid  the resolved user UUID
     * @param addressId the resolved address ID
     */
    public void updateUserProfile(String bookingId, String applicantUuid, String addressDetailId) {
        jdbcTemplate.update(queryBuilder.getUpdateUserProfileQuery(), applicantUuid, addressDetailId, bookingId);
    }
}
