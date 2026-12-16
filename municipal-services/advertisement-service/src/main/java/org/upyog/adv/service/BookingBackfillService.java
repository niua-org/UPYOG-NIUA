
package org.upyog.adv.service;

import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.util.CollectionUtils;
import org.upyog.adv.constants.BookingConstants;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.upyog.adv.repository.querybuilder.BookingBackfillQueryBuilder;
import org.upyog.adv.user.mapper.UserAddressMapper;
import org.upyog.adv.user.service.UserIdentityResolutionService;
import org.upyog.adv.web.models.Address;
import org.upyog.adv.web.models.ApplicantDetail;
import org.upyog.adv.web.models.BookingDetail;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Service responsible for backfilling user identity and address references
 * for legacy advertisement bookings.
 *
 * <p>The service retrieves legacy booking records where {@code user_uuid}
 * is null, decrypts applicant information, resolves or creates the
 * corresponding user and address records, and updates the booking and
 * booking audit tables.
 *
 * <p>Each booking is processed independently. Database updates to the
 * booking and its audit records are executed within the same transaction
 * to prevent partial database updates.
 *
 * <p>Failures for individual bookings are recorded without interrupting
 * the processing of subsequent bookings.
 */
@Service
@Slf4j
public class BookingBackfillService {

    private final JdbcTemplate jdbcTemplate;
    private final ADVEncryptionService encryptionService;
    private final UserIdentityResolutionService userIdentityResolutionService;
    private final UserAddressMapper userAddressMapper;
    private final TransactionTemplate transactionTemplate;

    /**
     * Constructs the booking backfill service.
     *
     * @param jdbcTemplate JDBC template for executing database queries
     * @param encryptionService service for decrypting legacy applicant information
     * @param userIdentityResolutionService service for resolving or creating user and address records
     * @param userAddressMapper mapper for converting legacy applicant and address data
     * @param transactionTemplate template for managing per-booking database transactions
     */
    public BookingBackfillService(
            JdbcTemplate jdbcTemplate,
            ADVEncryptionService encryptionService,
            UserIdentityResolutionService userIdentityResolutionService,
            UserAddressMapper userAddressMapper,
            TransactionTemplate transactionTemplate) {

        this.jdbcTemplate = jdbcTemplate;
        this.encryptionService = encryptionService;
        this.userIdentityResolutionService = userIdentityResolutionService;
        this.userAddressMapper = userAddressMapper;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Processes a batch of legacy advertisement bookings.
     *
     * <p>For every booking, the method:
     * <ol>
     *     <li>Retrieves encrypted applicant and address information.</li>
     *     <li>Decrypts the applicant information.</li>
     *     <li>Resolves or creates the corresponding user UUID.</li>
     *     <li>Resolves or creates the corresponding address ID.</li>
     *     <li>Updates the main booking and audit records atomically.</li>
     * </ol>
     *
     * <p>Individual booking failures are captured and processing continues
     * with the next booking.
     *
     * @param requestInfo   request metadata required for encryption and identity service calls
     * @param batchSize     maximum number of bookings to process
     * @param lastBookingId optional keyset cursor to resume after a specific booking ID
     * @return summary containing processed count, updated count,
     *         failed booking IDs, lastBookingId cursor, and remaining bookings pending backfill
     * @throws IllegalArgumentException if requestInfo is null or batchSize is not positive
     */
    public Map<String, Object> backfill(RequestInfo requestInfo, int batchSize, String lastBookingId) {

        Objects.requireNonNull(requestInfo, "RequestInfo must not be null");
        validateEmployeeCaller(requestInfo, "Caller is not authorized to run backfill");

        if (batchSize <= 0) {
            throw new IllegalArgumentException("Batch size must be greater than zero");
        }

        String cursor = lastBookingId != null ? lastBookingId : "";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                BookingBackfillQueryBuilder.SELECT_LEGACY_ROWS, cursor, batchSize);

        int updated = 0;
        List<String> failedBookingIds = new ArrayList<>();

        String nextCursor = cursor;
        for (Map<String, Object> row : rows) {

            String bookingId = getString(row, "booking_id");
            if (bookingId != null) {
                nextCursor = bookingId;
            }
            String tenantId = getString(row, "tenant_id");

            try {
                if (bookingId == null || tenantId == null) {
                    throw new IllegalStateException(
                            "Booking ID or tenant ID is missing");
                }

                processBooking(requestInfo, row, bookingId, tenantId);
                updated++;

            } catch (Exception ex) {
                log.error("Failed to backfill bookingId: {}", bookingId, ex);
                failedBookingIds.add(bookingId);
            }
        }

        Integer remaining = jdbcTemplate.queryForObject(
                BookingBackfillQueryBuilder.COUNT_REMAINING,
                Integer.class);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("processed", rows.size());
        summary.put("updated", updated);
        summary.put("failedBookingIds", failedBookingIds);
        summary.put("lastBookingId", nextCursor);
        summary.put("remainingNullCount", remaining != null ? remaining : 0);

        log.info(
                "Booking backfill completed. Processed: {}, Updated: {}, Failed: {}, Remaining: {}",
                rows.size(), updated, failedBookingIds.size(),
                remaining != null ? remaining : 0);

        return summary;
    }

    /**
     * Returns the count of legacy booking records still pending backfill.
     *
     * @param requestInfo request metadata for employee authorization
     * @return map containing {@code remainingNullCount}
     */
    public Map<String, Object> getRemainingCount(RequestInfo requestInfo) {
        validateEmployeeCaller(requestInfo, "Caller is not authorized to view backfill count");
        Integer remaining = jdbcTemplate.queryForObject(
                BookingBackfillQueryBuilder.COUNT_REMAINING,
                Integer.class);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("remainingNullCount", remaining != null ? remaining : 0);
        return result;
    }

    /**
     * Validates that the caller is an {@code EMPLOYEE} with at least one role.
     *
     * @param requestInfo  request metadata containing caller {@code userInfo}
     * @param errorMessage error message if authorization fails
     */
    private void validateEmployeeCaller(RequestInfo requestInfo, String errorMessage) {
        var caller = requestInfo != null ? requestInfo.getUserInfo() : null;
        boolean isAuthorizedEmployee = caller != null
                && BookingConstants.EMPLOYEE.equalsIgnoreCase(caller.getType())
                && !CollectionUtils.isEmpty(caller.getRoles());
        if (!isAuthorizedEmployee) {
            throw new CustomException(BookingConstants.UNAUTHORIZED_USER_UUID, errorMessage);
        }
    }

    /**
     * Processes an individual booking by resolving its user and address
     * information and updating the corresponding database records.
     *
     * <p>External identity resolution operations are performed before
     * starting the database transaction. The main booking and audit
     * updates are then executed atomically.
     *
     * @param requestInfo request metadata for downstream service calls
     * @param row legacy booking, applicant and address information
     * @param bookingId unique booking identifier
     * @param tenantId tenant identifier associated with the booking
     */
    private void processBooking(
            RequestInfo requestInfo,
            Map<String, Object> row,
            String bookingId,
            String tenantId) {

        ApplicantDetail encryptedApplicant = ApplicantDetail.builder()
                .bookingId(bookingId)
                .applicantName(getString(row, "applicant_name"))
                .applicantMobileNo(getString(row, "applicant_mobile_no"))
                .applicantEmailId(getString(row, "applicant_email_id"))
                .build();

        BookingDetail bookingDetail = BookingDetail.builder()
                .bookingId(bookingId)
                .applicantDetail(encryptedApplicant)
                .build();

        BookingDetail decryptedBooking = encryptionService.decryptObject(
                bookingDetail, requestInfo);

        if (decryptedBooking == null || decryptedBooking.getApplicantDetail() == null) {
            throw new IllegalStateException(
                    "Unable to decrypt applicant details for booking: " + bookingId);
        }

        ApplicantDetail decryptedApplicant = decryptedBooking.getApplicantDetail();

        Address legacyAddress = Address.builder()
                .houseNo(getString(row, "house_no"))
                .streetName(getString(row, "street_name"))
                .addressLine1(getString(row, "address_line_1"))
                .addressLine2(getString(row, "address_line_2"))
                .landmark(getString(row, "landmark"))
                .localityCode(getString(row, "locality"))
                .cityCode(getString(row, "city"))
                .pincode(getString(row, "pincode"))
                .build();

        String userUuid = userIdentityResolutionService.resolveOrCreateUserUuid(
                requestInfo,
                null,
                userAddressMapper.toUserInput(decryptedApplicant),
                tenantId,
                true);

        if (userUuid == null || userUuid.isBlank()) {
            throw new IllegalStateException(
                    "Unable to resolve user UUID for booking: " + bookingId);
        }

        // Partial legacy addresses may lack mandatory egov-user fields; leave address_id NULL
        // rather than failing the user_uuid backfill. Note: egov-user does not currently require
        // filestoreId on /address/_create, though if it becomes mandatory in the future, address
        // creation will fall back to NULL here as well.
        Long addressId = null;
        try {
            addressId = userIdentityResolutionService.resolveOrCreateAddressId(
                    requestInfo,
                    null,
                    userUuid,
                    userAddressMapper.toAddressV2Input(legacyAddress, tenantId),
                    tenantId,
                    true);
        } catch (Exception ex) {
            log.warn("Could not create address for legacy bookingId: {}; leaving address_id NULL. Reason: {}",
                    bookingId, ex.getMessage());
        }

        final Long resolvedAddressId = addressId;
        transactionTemplate.executeWithoutResult(status -> {

            int bookingUpdated = jdbcTemplate.update(
                    BookingBackfillQueryBuilder.UPDATE_BOOKING,
                    userUuid, resolvedAddressId, bookingId);

            if (bookingUpdated != 1) {
                throw new IllegalStateException(
                        "Expected one booking row to be updated for bookingId: "
                                + bookingId + ", actual: " + bookingUpdated);
            }

            jdbcTemplate.update(
                    BookingBackfillQueryBuilder.UPDATE_BOOKING_AUDIT,
                    userUuid, resolvedAddressId, bookingId);
        });
    }

    /**
     * Retrieves a value from a database result row as a String.
     *
     * <p>Returns null when the database value is null.
     *
     * @param row database result row
     * @param column column name
     * @return string representation of the column value, or null
     */
    private String getString(Map<String, Object> row, String column) {
        Object value = row.get(column);
        return value != null ? value.toString() : null;
    }
}