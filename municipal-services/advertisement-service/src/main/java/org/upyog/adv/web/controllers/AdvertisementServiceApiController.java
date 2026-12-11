package org.upyog.adv.web.controllers;

import java.util.List;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.upyog.adv.config.BookingConfiguration;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.upyog.adv.constants.BookingConstants;
import org.upyog.adv.enums.BookingStatusEnum;
import org.upyog.adv.service.AdvertisementValidationService;
import org.upyog.adv.service.BookingBackfillService;
import org.upyog.adv.service.BookingService;
import org.upyog.adv.service.DemandService;
import org.upyog.adv.util.BookingUtil;
import org.upyog.adv.web.models.AdvertisementDemandEstimationCriteria;
import org.upyog.adv.web.models.AdvertisementDemandEstimationResponse;
import org.upyog.adv.web.models.AdvertisementResponse;
import org.upyog.adv.web.models.AdvertisementSearchCriteria;
import org.upyog.adv.web.models.AdvertisementSlotAvailabilityDetail;
import org.upyog.adv.web.models.AdvertisementSlotAvailabilityResponse;
import org.upyog.adv.web.models.BookingDetail;
import org.upyog.adv.web.models.BookingRequest;
import org.upyog.adv.web.models.ResponseInfo;
import org.upyog.adv.web.models.ResponseInfo.StatusEnum;
import org.upyog.adv.web.models.SlotSearchRequest;
import org.upyog.adv.web.models.billing.Demand;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import digit.models.coremodels.RequestInfoWrapper;
import lombok.extern.slf4j.Slf4j;

@jakarta.annotation.Generated(value = "org.egov.codegen.SpringBootCodegen", date = "2024-10-15T13:40:01.245+05:30")

@RestController
@Tag(name = "Advertisement Controller", description = "Operations related to Advertisement Booking")
@RequestMapping("/booking")
@Slf4j
@RequiredArgsConstructor
public class AdvertisementServiceApiController {

	private final AdvertisementValidationService validationService;
	private final BookingService bookingService;
	private final DemandService demandService;
	private final BookingBackfillService bookingBackfillService;
	private final BookingConfiguration bookingConfiguration;

	@Operation(summary = "Create Advertisement Booking", description = "Creates a new advertisement booking with all the required details")
	@RequestMapping(value = "/v1/_create", method = RequestMethod.POST)
	public ResponseEntity<AdvertisementResponse> createBooking(
			@Valid @RequestBody BookingRequest bookingRequest) {
		log.info("bookingRequest : {}" , bookingRequest);
		log.info("bookingRequest.isDraftApplication() {} ", bookingRequest.isDraftApplication());
		validationService.validateRequest(bookingRequest);
		BookingDetail bookingDetail = null;
		if (bookingRequest.isDraftApplication()) {
			bookingDetail = bookingService.createAdvertisementDraftApplication(bookingRequest);
		} else {

			bookingDetail = bookingService.createBooking(bookingRequest);
		}
		ResponseInfo info = BookingUtil.createReponseInfo(bookingRequest.getRequestInfo(),
				BookingConstants.BOOKING_CREATED, StatusEnum.SUCCESSFUL);
		AdvertisementResponse response = AdvertisementResponse.builder().responseInfo(info).build();
		response.addNewBookingApplication(bookingDetail);
		return new ResponseEntity<>(response, HttpStatus.OK);
	}
	
	@Operation(summary = "Search Advertisement Bookings", description = "Searches for bookings based on parameters like application number, status, booking dates, and applicant details")
	@RequestMapping(value = "/v1/_slot-search", method = RequestMethod.POST)
	public ResponseEntity<AdvertisementSlotAvailabilityResponse> v1GetAdvertisementSlotAvailablity(
			@Valid @RequestBody SlotSearchRequest slotSearchRequest) {

		AdvertisementSlotAvailabilityResponse response = bookingService
				.getAdvertisementSlotAvailability(slotSearchRequest.getCriteria(), slotSearchRequest.getRequestInfo());

		ResponseInfo info = BookingUtil.createReponseInfo(slotSearchRequest.getRequestInfo(),
				BookingConstants.ADVERTISEMENT_AVAILABILITY_SEARCH, StatusEnum.SUCCESSFUL);

		response.setResponseInfo(info);

		return new ResponseEntity<>(response, HttpStatus.OK);
	}


	
	 @Operation(summary = "Update Advertisement Booking", description = "Updates an existing advertisement booking with modified information")
	 @RequestMapping(value = "/v1/_update", method = RequestMethod.POST)
	    public ResponseEntity<AdvertisementResponse> v1UpdateAdvertisementBooking(
	            @Valid @RequestBody BookingRequest advertisementBookingRequest) {
	        
	        /**
	         * This update booking method will be called for below two tasks : 
	         * 1.Update filestoreid for payment link and permission letter link
	         * 2. Update status when cancelled
	         * 
	         */
		 	validationService.validateRequest(advertisementBookingRequest);
	        BookingDetail bookingDetail = bookingService.updateBooking(advertisementBookingRequest, null, 
	                 BookingStatusEnum.valueOf(advertisementBookingRequest.getBookingApplication().getBookingStatus()));
	        ResponseInfo info = BookingUtil.createReponseInfo(advertisementBookingRequest.getRequestInfo(), BookingConstants.ADVERTISEMENT_BOOKING_UPDATED,
	                StatusEnum.SUCCESSFUL);
	        AdvertisementResponse advResponse = AdvertisementResponse.builder().responseInfo(info)
	                .build();
	        advResponse.addNewBookingApplication(bookingDetail);
	        return new ResponseEntity<>(advResponse, HttpStatus.OK);
	    }

	/**
	 * Searches advertisement bookings returning only summary fields
	 * (bookingNo, applicantName, bookingStatus, applicationDate, ads locality, bookingId, userUuid).
	 * Citizen callers are restricted to their own bookings.
	 */
	@Operation(summary = "Search Advertisement Bookings (Summary)", description = "Searches advertisement bookings with limited summary fields")
	@RequestMapping(value = "/v1/_search", method = RequestMethod.POST)
	public ResponseEntity<AdvertisementResponse> searchSummary(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@ModelAttribute AdvertisementSearchCriteria advertisementSearchCriteria) {

		List<BookingDetail> applications;
		Integer count;
		if (Boolean.TRUE.toString().equals(advertisementSearchCriteria.getIsDraftApplication())) {
			applications = bookingService.getAdvertisementDraftApplicationDetails(
					requestInfoWrapper.getRequestInfo(), advertisementSearchCriteria);
			count = applications.size();
		} else {
			applications = bookingService.getBookingSummary(
					advertisementSearchCriteria, requestInfoWrapper.getRequestInfo());
			count = bookingService.getBookingCount(
					advertisementSearchCriteria, requestInfoWrapper.getRequestInfo());
		}

		ResponseInfo info = BookingUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
				BookingConstants.ADVERTISEMENT_BOOKING_LIST, StatusEnum.SUCCESSFUL);
		AdvertisementResponse response = AdvertisementResponse.builder()
				.bookingApplication(applications)
				.count(count)
				.responseInfo(info)
				.build();
		return new ResponseEntity<>(response, HttpStatus.OK);
	}

	/**
	 * Fetches full advertisement booking details for a specific {@code bookingNo} or {@code bookingIds},
	 * or draft applications when {@code isDraftApplication=true}.
	 *
	 * @param requestInfoWrapper request metadata
	 * @param criteria           search criteria (must include {@code bookingNo} or {@code bookingIds} for non-draft detail search)
	 * @return HTTP response containing full booking details and count
	 */
	@Operation(summary = "Detail Search Advertisement Bookings", description = "Fetches full advertisement booking details by bookingNo or bookingIds")
	@RequestMapping(value = "/v1/_detailsearch", method = RequestMethod.POST)
	public ResponseEntity<AdvertisementResponse> v1SearchAdvertisement(@Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
	        @Valid @ModelAttribute AdvertisementSearchCriteria criteria) {
		
		List<BookingDetail> applications = null;
		Integer count = 0;
		if (Boolean.TRUE.toString().equals(criteria.getIsDraftApplication())) {
			applications = bookingService.getAdvertisementDraftApplicationDetails(
					requestInfoWrapper.getRequestInfo(), criteria);
			count = applications.size();
		} else {
			boolean hasBookingKey = StringUtils.isNotBlank(criteria.getBookingNo())
					|| !CollectionUtils.isEmpty(criteria.getBookingIds());
			if (!hasBookingKey) {
				throw new CustomException(BookingConstants.INVALID_SEARCH,
						"bookingNo or bookingIds is required for detail search");
			}
			applications = bookingService.getBookingDetails(criteria, requestInfoWrapper.getRequestInfo());
			count = bookingService.getBookingCount(criteria, requestInfoWrapper.getRequestInfo());
		}
		
		ResponseInfo info = BookingUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(), BookingConstants.ADVERTISEMENT_BOOKING_LIST,
				StatusEnum.SUCCESSFUL);
		AdvertisementResponse response = AdvertisementResponse.builder().bookingApplication(applications).count(count)
				.responseInfo(info).build();
		return new ResponseEntity<>(response, HttpStatus.OK);
	}
	
	 //This calculates the estimate amount to be paid for the advetisement booking :
	 // Gets the demand 
	 @Operation(summary = "Get Cost Estimate", description = "Generates a cost estimate for the selected advertisement slot before booking")
	 @RequestMapping(value = "/v1/_estimate", method = RequestMethod.POST)
		public ResponseEntity<AdvertisementDemandEstimationResponse> v1GetEstimateDemand(
				@Valid @RequestBody AdvertisementDemandEstimationCriteria estimationCriteria) {
			List<Demand> demands = demandService.getDemand(estimationCriteria);
			ResponseInfo info = BookingUtil.createReponseInfo(estimationCriteria.getRequestInfo(), BookingConstants.ADVERTISEMENT_DEMAND_ESTIMATION,
					StatusEnum.SUCCESSFUL);
			AdvertisementDemandEstimationResponse response = AdvertisementDemandEstimationResponse.builder()
					.demands(demands)
					.responseInfo(info).build();
			return new ResponseEntity<>(response, HttpStatus.OK);
		}
	 
	 @Operation(summary = "Delete Draft", description = "Deletes a draft advertisement booking")
	 @RequestMapping(value = "/_deletedraft", method = RequestMethod.POST)
		public ResponseEntity<AdvertisementResponse> advertisementDeleteDraft(
				@RequestBody RequestInfoWrapper requestInfoWrapper,
                @RequestParam(value = "draftId", required = true) String draftId) {
			String draftDiscardResponse = bookingService.deleteAdvertisementDraft(draftId);
			ResponseInfo responseInfo = BookingUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
					draftDiscardResponse, StatusEnum.SUCCESSFUL);
			AdvertisementResponse response = AdvertisementResponse.builder().responseInfo(responseInfo).build();
			return new ResponseEntity<>(response, HttpStatus.OK);
		}

	
	/**
	 * Triggers a batch backfill of legacy advertisement bookings to populate
	 * missing user UUID and address ID references.
	 *
	 * <p>The backfill process decrypts legacy applicant information, resolves
	 * the corresponding user and address records, and updates the booking
	 * and audit tables.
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
			@RequestParam(value = "batchSize") Integer batchSize,
			@RequestParam(value = "lastBookingId", required = false, defaultValue = "") String lastBookingId) {

		if (!bookingConfiguration.isBackfillEnabled()) {
			throw new CustomException(BookingConstants.BACKFILL_DISABLED,
					"Booking backfill endpoint is disabled");
		}

		int maxBatchSize = bookingConfiguration.getBackfillMaxBatchSize();
		if (batchSize == null || batchSize <= 0 || batchSize > maxBatchSize) {
			throw new CustomException(BookingConstants.INVALID_BATCH_SIZE,
					"batchSize must be between 1 and " + maxBatchSize);
		}

		Map<String, Object> response = bookingBackfillService
				.backfill(requestInfoWrapper.getRequestInfo(), batchSize, lastBookingId);

		return ResponseEntity.ok(response);
	}

}
