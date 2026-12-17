
package org.egov.ptr.web.controllers;

import java.util.Collections;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.PetBackfillCountResponse;
import org.egov.ptr.models.PetBackfillResponse;
import org.egov.ptr.models.PetApplicationSearchCriteria;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.models.PetRegistrationRequest;
import org.egov.ptr.models.PetRegistrationResponse;
import org.egov.ptr.service.PetBackfillService;
import org.egov.ptr.service.PetRegistrationService;
import org.egov.ptr.service.PetSchedulerService;
import org.egov.ptr.util.PTRConstants;
import org.egov.ptr.util.ResponseInfoFactory;
import org.egov.ptr.web.contracts.RequestInfoWrapper;
import org.egov.tracer.model.CustomException;
import org.springframework.util.CollectionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;


/**
 * Controller for handling pet registration-related operations.
 */
@Tag(name = "Pet Registration", description = "APIs for pet registration operations")
@RestController
@RequestMapping("/pet-registration")
public class PetController {

	@Autowired
	private PetRegistrationService petRegistrationService;

	@Autowired
	private PetSchedulerService petSchedulerService;

	@Autowired
	private ResponseInfoFactory responseInfoFactory;

	@Autowired
	private PetBackfillService petBackfillService;

	@Autowired
	private PetConfiguration petConfiguration;

	/**
	 * Handles the creation of new pet registration applications.
	 *
	 * @param petRegistrationRequest The request containing application details and metadata.
	 * @return Response containing the created applications and response info.
	 */
	@Operation(summary = "Create pet registration application", description = "Creates a new pet registration application")
	@RequestMapping("/_create")
	public ResponseEntity<PetRegistrationResponse> petRegistrationCreate(
			@Valid @RequestBody PetRegistrationRequest petRegistrationRequest)
			throws JsonMappingException, JsonProcessingException {
		List<PetRegistrationApplication> applications = petRegistrationService
				.registerPtrRequest(petRegistrationRequest);
		ResponseInfo responseInfo = responseInfoFactory
				.createResponseInfoFromRequestInfo(petRegistrationRequest.getRequestInfo(), true);
		PetRegistrationResponse response = PetRegistrationResponse.builder().petRegistrationApplications(applications)
				.responseInfo(responseInfo).build();
		return new ResponseEntity<>(response, HttpStatus.OK);
	}


	/**
	 * Handles searching for pet registration applications based on criteria. Returns a summary (ids, number,
	 * status, dates and applicant name); full details are returned by {@code /_detailsearch}.
	 *
	 * @param requestInfoWrapper       The request containing metadata.
	 * @param petApplicationSearchCriteria The search criteria for filtering applications.
	 * @return Response containing the matching applications.
	 */
	@Operation(summary = "Search pet registration applications", description = "Searches for pet registration applications based on criteria")
	@RequestMapping(value = "/_search", method = RequestMethod.POST)
	public ResponseEntity<PetRegistrationResponse> petRegistrationSearch(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@Valid @ModelAttribute PetApplicationSearchCriteria petApplicationSearchCriteria) {
		List<PetRegistrationApplication> applications = petRegistrationService
				.searchPtrApplications(requestInfoWrapper.getRequestInfo(), petApplicationSearchCriteria);
		Integer count = petRegistrationService.countPtrApplications(requestInfoWrapper.getRequestInfo(),
				petApplicationSearchCriteria);
		ResponseInfo responseInfo = responseInfoFactory
				.createResponseInfoFromRequestInfo(requestInfoWrapper.getRequestInfo(), true);
		PetRegistrationResponse response = PetRegistrationResponse.builder().petRegistrationApplications(applications)
				.count(count).responseInfo(responseInfo).build();
		return new ResponseEntity<>(response, HttpStatus.OK);
	}


	/**
	 * Handles searching for full pet registration applications. The application number or ids are mandatory.
	 *
	 * @param requestInfoWrapper           The request containing metadata.
	 * @param petApplicationSearchCriteria The search criteria carrying applicationNumber or ids.
	 * @return Response containing full application details, including personal details held by egov-user.
	 */
	@Operation(summary = "Detail search pet registration applications", description = "Returns full details of pet registration applications; applicationNumber or ids is required")
	@RequestMapping(value = "/_detailsearch", method = RequestMethod.POST)
	public ResponseEntity<PetRegistrationResponse> petRegistrationDetailSearch(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@Valid @ModelAttribute PetApplicationSearchCriteria petApplicationSearchCriteria) {
		List<PetRegistrationApplication> applications = petRegistrationService
				.detailSearchPtrApplications(requestInfoWrapper.getRequestInfo(), petApplicationSearchCriteria);
		Integer count = applications.size();
		ResponseInfo responseInfo = responseInfoFactory
				.createResponseInfoFromRequestInfo(requestInfoWrapper.getRequestInfo(), true);
		PetRegistrationResponse response = PetRegistrationResponse.builder().petRegistrationApplications(applications)
				.count(count).responseInfo(responseInfo).build();
		return new ResponseEntity<>(response, HttpStatus.OK);
	}

	/**
	 * Backfills legacy applicant identity and address references in bounded batches.
	 */
	@Operation(summary = "Backfill legacy pet applications", description = "Populates user_uuid and address_id for legacy applications")
	@PostMapping("/_backfill")
	public ResponseEntity<PetBackfillResponse> backfillLegacyApplications(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@RequestParam("batchSize") Integer batchSize,
			@RequestParam(value = "lastRegistrationId", required = false, defaultValue = "") String lastRegistrationId) {
		authorizeBackfill(requestInfoWrapper);
		int maxBatchSize = petConfiguration.getBackfillMaxBatchSize();
		if (batchSize == null || batchSize <= 0 || batchSize > maxBatchSize) {
			throw new CustomException(PTRConstants.INVALID_BACKFILL_BATCH_SIZE,
					"batchSize must be between 1 and " + maxBatchSize);
		}
		return ResponseEntity.ok(petBackfillService.backfill(requestInfoWrapper.getRequestInfo(), batchSize,
				lastRegistrationId));
	}

	/**
	 * Reports the number of legacy applications that still need identity/address references.
	 */
	@Operation(summary = "Count legacy pet applications pending backfill")
	@PostMapping("/_backfill/count")
	public ResponseEntity<PetBackfillCountResponse> countLegacyApplicationsPendingBackfill(
			@RequestBody RequestInfoWrapper requestInfoWrapper) {
		authorizeBackfill(requestInfoWrapper);
		return ResponseEntity.ok(new PetBackfillCountResponse(petBackfillService.countRemaining()));
	}

	private void authorizeBackfill(RequestInfoWrapper requestInfoWrapper) {
		if (!petConfiguration.isBackfillEnabled()) {
			throw new CustomException(PTRConstants.BACKFILL_DISABLED, "Pet application backfill is disabled");
		}
		RequestInfo requestInfo = requestInfoWrapper == null ? null : requestInfoWrapper.getRequestInfo();
		User user = requestInfo == null ? null : requestInfo.getUserInfo();
		boolean authorized = user != null && "EMPLOYEE".equalsIgnoreCase(user.getType())
				&& !CollectionUtils.isEmpty(user.getRoles())
				&& user.getRoles().stream().anyMatch(this::isBackfillApproverRole);
		if (!authorized) {
			throw new CustomException(PTRConstants.UNAUTHORIZED_BACKFILL,
					"An employee with PTR_APPROVER role is required");
		}
	}

	private boolean isBackfillApproverRole(Role role) {
		if (role == null || !PTRConstants.BACKFILL_EMPLOYEE_ROLE.equalsIgnoreCase(role.getCode())) {
			return false;
		}
		String stateTenantId = petConfiguration.getStateLevelTenantId();
		String roleTenantId = role.getTenantId();
		return StringUtils.isNotBlank(stateTenantId) && StringUtils.isNotBlank(roleTenantId)
				&& (roleTenantId.equals(stateTenantId) || roleTenantId.startsWith(stateTenantId + "."));
	}


	/**
	 * Handles updating an existing pet registration application.
	 *
	 * @param petRegistrationRequest The request containing updated application details.
	 * @return Response containing the updated application.
	 */
	@Operation(summary = "Update pet registration application", description = "Updates an existing pet registration application")
	@RequestMapping("/_update")
	public ResponseEntity<PetRegistrationResponse> petRegistrationUpdate(
			@Valid @RequestBody PetRegistrationRequest petRegistrationRequest)
			throws JsonMappingException, JsonProcessingException {
		PetRegistrationApplication application = petRegistrationService.updatePtrApplication(petRegistrationRequest);

		ResponseInfo responseInfo = responseInfoFactory
				.createResponseInfoFromRequestInfo(petRegistrationRequest.getRequestInfo(), true);
		PetRegistrationResponse response = PetRegistrationResponse.builder()
				.petRegistrationApplications(Collections.singletonList(application)).responseInfo(responseInfo).build();
		return new ResponseEntity<>(response, HttpStatus.OK);
	}


	/**
	 * Triggers the expiration process for pet applications.
	 *
	 * @return Response indicating the status of the scheduler trigger.
	 */
	@Operation(summary = "Trigger pet application expiration", description = "Triggers the expiration process for pet applications")
	@RequestMapping("/trigger-expire-petapplications")
	public ResponseEntity<String> triggerWorkflowUpdate() {
		try {
			petSchedulerService.expirePetApplications();
			return ResponseEntity.ok("Expire Scheduler triggered successfully.");
		} catch (Exception e) {
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body("Failed to trigger scheduler: " + e.getMessage());
		}
	}


	/**
	 * Triggers advance notification for upcoming pet application expirations.
	 *
	 * @return Response indicating the status of the notification trigger.
	 */
	@Operation(summary = "Trigger advance notification", description = "Triggers advance notification for upcoming pet application expirations")
	@RequestMapping("/trigger-advance-notification")
	public ResponseEntity<String> triggerAdvanceNotification() {
		try {
			petSchedulerService.sendNotificationBeforeExpiration();
			return ResponseEntity.ok("Advance notification Scheduler triggered successfully.");
		} catch (Exception e) {
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body("Failed to trigger scheduler: " + e.getMessage());
		}
	}
}
