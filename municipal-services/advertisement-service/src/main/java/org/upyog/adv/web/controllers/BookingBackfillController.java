package org.upyog.adv.web.controllers;

import java.util.Map;

import org.egov.tracer.model.CustomException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.upyog.adv.config.BookingConfiguration;
import org.upyog.adv.constants.BookingConstants;
import org.upyog.adv.service.BookingBackfillService;
import org.upyog.adv.web.models.RequestInfoWrapper;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * REST controller exposing legacy booking backfill endpoints.
 */
@RestController
@Tag(name = "Booking Backfill Controller", description = "Operations for backfilling legacy Advertisement Bookings")
@RequestMapping("/booking")
@RequiredArgsConstructor
public class BookingBackfillController {

	private final BookingBackfillService bookingBackfillService;
	private final BookingConfiguration bookingConfiguration;

	/**
	 * Triggers backfilling of legacy advertisement booking records with
	 * {@code user_uuid} and {@code address_id}.
	 *
	 * <p>Requires {@code adv.backfill.enabled=true} (throws {@code BACKFILL_DISABLED} otherwise)
	 * and an {@code EMPLOYEE} caller with roles.
	 *
	 * @param requestInfoWrapper request metadata required for downstream user
	 *                           and encryption service calls
	 * @param batchSize          maximum number of booking records to process
	 *                           (required, bounded by {@code adv.backfill.max.batch.size})
	 * @param lastBookingId      optional keyset cursor to resume after a specific booking ID
	 * @return HTTP response containing the backfill execution summary
	 */
	@Operation(
			summary = "Backfill Legacy Bookings",
			description = "Populates user_uuid and address_id for legacy advertisement bookings"
	)
	@PostMapping("/v1/_backfill")
	public ResponseEntity<Map<String, Object>> backfillLegacyBookings(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@RequestParam(value = "batchSize", defaultValue = "500") int batchSize,
			@RequestParam(value = "lastBookingId", required = false, defaultValue = "") String lastBookingId) {

		if (!bookingConfiguration.isBackfillEnabled()) {
			throw new CustomException(BookingConstants.BACKFILL_DISABLED,
					"Booking backfill endpoint is disabled");
		}

		int maxBatchSize = bookingConfiguration.getBackfillMaxBatchSize();
		if (batchSize <= 0 || batchSize > maxBatchSize) {
			throw new CustomException(BookingConstants.INVALID_BATCH_SIZE,
					"batchSize must be between 1 and " + maxBatchSize);
		}

		Map<String, Object> response = bookingBackfillService
				.backfill(requestInfoWrapper.getRequestInfo(), batchSize, lastBookingId);

		return ResponseEntity.ok(response);
	}

	/**
	 * Returns the number of legacy booking records still pending backfill.
	 *
	 * @param requestInfoWrapper request metadata for employee authorization
	 * @return HTTP response containing {@code remainingNullCount}
	 */
	@Operation(
			summary = "Count Remaining Legacy Bookings",
			description = "Returns the count of legacy advertisement bookings still pending backfill"
	)
	@PostMapping("/v1/_backfill/count")
	public ResponseEntity<Map<String, Object>> countRemainingBackfill(
			@RequestBody RequestInfoWrapper requestInfoWrapper) {

		if (!bookingConfiguration.isBackfillEnabled()) {
			throw new CustomException(BookingConstants.BACKFILL_DISABLED,
					"Booking backfill endpoint is disabled");
		}

		return ResponseEntity.ok(bookingBackfillService.getRemainingCount(requestInfoWrapper.getRequestInfo()));
	}

}
