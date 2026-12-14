package org.upyog.sv.web.controllers;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Generated;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.service.PaymentService;
import org.upyog.sv.service.SchedulerService;
import org.upyog.sv.service.StreetVendingService;
import org.upyog.sv.util.StreetVendingUtil;
import org.upyog.sv.validator.StreetVendingValidationService;
import org.upyog.sv.web.models.StreetVendingDetail;
import org.upyog.sv.web.models.StreetVendingListResponse;
import org.upyog.sv.web.models.StreetVendingRequest;
import org.upyog.sv.web.models.StreetVendingResponse;
import org.upyog.sv.web.models.StreetVendingSearchCriteria;
import org.upyog.sv.web.models.common.RequestInfoWrapper;
import org.upyog.sv.web.models.common.ResponseInfo;
import org.upyog.sv.web.models.common.ResponseInfo.StatusEnum;

import io.swagger.v3.oas.annotations.tags.Tag;


/**
 * REST controller exposing street-vending application lifecycle endpoints
 * ({@code _create}, {@code _search}, {@code _detailsearch}, {@code _update},
 * {@code _backfill}, draft, and scheduler triggers).
 */
@Generated(value = "org.egov.codegen.SpringBootCodegen", date = "2024-10-16T13:19:19.125+05:30")
@Tag(name = "Street Vending Service", description = "APIs for Street Vending service operations")
@Controller
@RequestMapping("/street-vending")
public class StreetVendingController {

	@Autowired
	private StreetVendingService streetVendingService;

	@Autowired
	private SchedulerService schedulerService;

	private final StreetVendingValidationService validationService;
	
	 @Autowired
	    private PaymentService paymentService;

	public StreetVendingController(StreetVendingValidationService validationService) {
		this.validationService = validationService;
	}

	/**
	 * Creates a new street-vending application or saves/updates a draft application.
	 *
	 * @param vendingRequest street-vending create request payload
	 * @return {@link StreetVendingResponse} with the created application or draft
	 */
	@RequestMapping(value = "/_create", method = RequestMethod.POST)
	@Operation(summary = "Street vending create Payload", description = "Create Street vending application with valid info")
	public ResponseEntity<StreetVendingResponse> createStreetVendingApplication(
			@RequestBody StreetVendingRequest vendingRequest) {

		StreetVendingDetail streetVendingDetail = null;
		validationService.validateRequest(vendingRequest); /// To validate the Create application request
		if (vendingRequest.isDraftApplication()) {
			streetVendingDetail = streetVendingService.createStreetVendingDraftApplication(vendingRequest);
		} else {
			streetVendingDetail = streetVendingService.createStreetVendingApplication(vendingRequest);
		}

		StreetVendingResponse response = StreetVendingResponse.builder().streetVendingDetail(streetVendingDetail)
				.responseInfo(StreetVendingUtil.createReponseInfo(vendingRequest.getRequestInfo(),
						StreetVendingConstants.APPLICATION_CREATED, StatusEnum.SUCCESSFUL))
				.build();

		return new ResponseEntity<StreetVendingResponse>(response, HttpStatus.OK);
	}

	/**
	 * Searches street-vending applications (summary view) or draft applications.
	 *
	 * @param requestInfoWrapper          request metadata wrapper
	 * @param streetVendingSearchCriteria search criteria
	 * @return {@link StreetVendingListResponse} with matching applications and total count
	 */
	@RequestMapping(value = "/_search", method = RequestMethod.POST)
	@Operation(summary = "Street vending Search Payload", description = "Street vending search application details with valid info")
	public ResponseEntity<StreetVendingListResponse> streetVendingSearch(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@ModelAttribute StreetVendingSearchCriteria streetVendingSearchCriteria) {
		List<StreetVendingDetail> applications = null;
		Integer count = 0;
		if ("true".equals(streetVendingSearchCriteria.getIsDraftApplication())) {
			applications = streetVendingService.getStreetVendingDraftApplicationDetails(
					requestInfoWrapper.getRequestInfo(), streetVendingSearchCriteria);
			count = applications != null ? applications.size() : 0;

		} else {

			applications = streetVendingService.getStreetVendingSummaryDetails(requestInfoWrapper.getRequestInfo(),
					streetVendingSearchCriteria);
			count = streetVendingService.getApplicationsCount(streetVendingSearchCriteria,
					requestInfoWrapper.getRequestInfo());
		}

		ResponseInfo responseInfo = StreetVendingUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
				StreetVendingConstants.APPLICATIONS_FOUND, StatusEnum.SUCCESSFUL);
		StreetVendingListResponse response = StreetVendingListResponse.builder().streetVendingDetail(applications)
				.responseInfo(responseInfo).count(count).build();
		return new ResponseEntity<>(response, HttpStatus.OK);
	}

	/**
	 * Fetches full street-vending application details (including enriched primary vendor
	 * and personal addresses from {@code egov-user}) for a specific application number.
	 *
	 * @param requestInfoWrapper          request metadata wrapper
	 * @param streetVendingSearchCriteria search criteria (requires {@code applicationNumber})
	 * @return {@link StreetVendingListResponse} containing the full application detail(s)
	 */
	@RequestMapping(value = "/_detailsearch", method = RequestMethod.POST)
	@Operation(summary = "Street vending Detail Search", description = "Fetch full street vending application details by applicationNumber")
	public ResponseEntity<StreetVendingListResponse> streetVendingDetailSearch(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@ModelAttribute StreetVendingSearchCriteria streetVendingSearchCriteria) {
		if (streetVendingSearchCriteria.getApplicationNumber() == null
				|| streetVendingSearchCriteria.getApplicationNumber().isBlank()) {
			throw new CustomException(StreetVendingConstants.INVALID_APPLICATION,
					"applicationNumber is required for _detailsearch");
		}
		List<StreetVendingDetail> applications = streetVendingService.getStreetVendingDetails(
				requestInfoWrapper.getRequestInfo(), streetVendingSearchCriteria);
		Integer count = applications != null ? applications.size() : 0;
		ResponseInfo responseInfo = StreetVendingUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
				StreetVendingConstants.APPLICATIONS_FOUND, StatusEnum.SUCCESSFUL);
		StreetVendingListResponse response = StreetVendingListResponse.builder().streetVendingDetail(applications)
				.responseInfo(responseInfo).count(count).build();
		return new ResponseEntity<>(response, HttpStatus.OK);
	}

	/**
	 * Backfills {@code vendor_uuid}, {@code permanent_address_id}, and {@code correspondence_address_id}
	 * for legacy street-vending applications from {@code eg_sv_vendor_detail} and
	 * {@code eg_sv_address_detail_archive}.
	 *
	 * @param requestInfoWrapper request metadata wrapper
	 * @param tenantId           optional tenant filter
	 * @return summary counts of processed, updated, and failed applications
	 */
	@RequestMapping(value = "/_backfill", method = RequestMethod.POST)
	@Operation(summary = "Backfill legacy street vending applications", description = "Backfills vendor_uuid and address IDs from archive tables")
	public ResponseEntity<Map<String, Object>> backfillLegacyApplications(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@RequestParam(value = "tenantId", required = false) String tenantId,
			@RequestParam(value = "limit", defaultValue = "100") int limit) {
		Map<String, Integer> result = streetVendingService.backfillLegacyApplications(
				requestInfoWrapper.getRequestInfo(), tenantId, limit);
		ResponseInfo responseInfo = StreetVendingUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
				StreetVendingConstants.APPLICATIONS_FOUND, StatusEnum.SUCCESSFUL);
		Map<String, Object> body = new HashMap<>();
		body.put("ResponseInfo", responseInfo);
		body.put("backfillSummary", result);
		return new ResponseEntity<>(body, HttpStatus.OK);
	}

	/**
	 * Updates an existing street-vending application (workflow transition or renewal).
	 *
	 * @param vendingRequest street-vending update request payload
	 * @return {@link StreetVendingResponse} with the updated application
	 */
	@RequestMapping(value = "/_update", method = RequestMethod.POST)
	@Operation(summary = "Street vending Update Details", description = "Updated Street vending details and RequestInfo meta data.")
	public ResponseEntity<StreetVendingResponse> streetVendingUpdate(
			@RequestBody StreetVendingRequest vendingRequest) {
		validationService.validateRequest(vendingRequest); /// To validate the Update application request
		StreetVendingDetail streetVendingDetail = streetVendingService.updateStreetVendingApplication(vendingRequest);

		StreetVendingResponse response = StreetVendingResponse.builder().streetVendingDetail(streetVendingDetail)
				.responseInfo(StreetVendingUtil.createReponseInfo(vendingRequest.getRequestInfo(),
						StreetVendingConstants.APPLICATION_UPDATED, StatusEnum.SUCCESSFUL))
				.build();
		return new ResponseEntity<StreetVendingResponse>(response, HttpStatus.OK);
	}

	/**
	 * Deletes a draft street-vending application by {@code draftId}.
	 *
	 * @param requestInfoWrapper request metadata wrapper
	 * @param draftId            identifier of the draft to delete
	 * @return {@link StreetVendingResponse} with deletion status
	 */
	@RequestMapping(value = "/_deletedraft", method = RequestMethod.POST)
	@Operation(summary = "Street vending delete Draft", description = "Details for draft deletion and RequestInfo meta data.")
	public ResponseEntity<StreetVendingResponse> streetVendingDeleteDraft(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@RequestParam(value = "draftId", required = true) String draftId) {
		String draftDiscardResponse = streetVendingService.deleteStreetVendingDraft(draftId);
		ResponseInfo responseInfo = StreetVendingUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
				draftDiscardResponse, StatusEnum.SUCCESSFUL);
		StreetVendingResponse response = StreetVendingResponse.builder().responseInfo(responseInfo).build();
		return new ResponseEntity<StreetVendingResponse>(response, HttpStatus.OK);
	}

//	@PostMapping("/_createdemand")
//	public ResponseEntity<StreetVendingDemandResponse> createDemandForRenewal(
//		@RequestBody StreetVendingRequest vendingRequest) {
//		List<Demand> demands = streetVendingService.demandCreation(vendingRequest);
//		ResponseInfo responseInfo = StreetVendingUtil.createReponseInfo(vendingRequest.getRequestInfo(),
//				StreetVendingConstants.RENEWAL_DEMAND_CREATED, StatusEnum.SUCCESSFUL);
//		StreetVendingDemandResponse response = StreetVendingDemandResponse.builder().responseInfo(responseInfo)
//				.demands(demands).build();
//		return new ResponseEntity<>(response, HttpStatus.OK);
//	}

	/**
	 * Manually triggers the scheduled job that expires eligible street-vending applications.
	 *
	 * @return status message indicating success or failure
	 */
	@RequestMapping(value = "/trigger-expire-streetvendingapplications", method = RequestMethod.POST)
	public ResponseEntity<String> triggerWorkflowUpdate() {
		try {
			schedulerService.processStreetVendingApplications();
			return ResponseEntity.ok("Expire Scheduler triggered successfully.");
		} catch (Exception e) {
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body("Failed to trigger scheduler: " + e.getMessage());
		}
	}

	/**
	 * Manually triggers the scheduled payment-schedule processing job.
	 *
	 * @return status message indicating success or failure
	 */
	@PostMapping("/trigger-payment-schedule")
    public ResponseEntity<String> triggerPaymentSchedule() {
        try {
        	paymentService.processDueVendorPayments(null); 
            return ResponseEntity.ok("Payment Scheduler triggered successfully.");
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Failed to trigger scheduler: " + e.getMessage());
        }
    }
	
}
