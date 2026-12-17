package org.egov.ptr.web.controllers;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.PetBackfillCountResponse;
import org.egov.ptr.models.PetBackfillResponse;
import org.egov.ptr.service.PetBackfillService;
import org.egov.ptr.util.PTRConstants;
import org.egov.ptr.web.contracts.RequestInfoWrapper;
import org.egov.tracer.model.CustomException;
import org.springframework.http.ResponseEntity;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;

/**
 * Provides protected, bounded endpoints for migrating legacy pet identity references.
 */
@RestController
@RequestMapping("/pet-registration")
public class PetBackfillController {

	private final PetBackfillService petBackfillService;
	private final PetConfiguration petConfiguration;

	/**
	 * Creates the backfill controller.
	 *
	 * @param petBackfillService service that migrates legacy registrations
	 * @param petConfiguration backfill feature and batch-size configuration
	 */
	public PetBackfillController(PetBackfillService petBackfillService, PetConfiguration petConfiguration) {
		this.petBackfillService = petBackfillService;
		this.petConfiguration = petConfiguration;
	}

	/**
	 * Processes one bounded batch of legacy registrations.
	 *
	 * @param requestInfoWrapper authenticated request metadata
	 * @param batchSize maximum number of registrations to process
	 * @param lastRegistrationId cursor from the preceding batch, or empty to start
	 * @return batch progress, failures, next cursor, and remaining count
	 */
	@Operation(summary = "Backfill legacy pet applications",
			description = "Populates user_uuid and address_id for legacy applications")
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
	 * Counts legacy registrations that still need identity or address references.
	 *
	 * @param requestInfoWrapper authenticated request metadata
	 * @return number of registrations still requiring backfill
	 */
	@Operation(summary = "Count legacy pet applications pending backfill")
	@PostMapping("/_backfill/count")
	public ResponseEntity<PetBackfillCountResponse> countLegacyApplicationsPendingBackfill(
			@RequestBody RequestInfoWrapper requestInfoWrapper) {
		authorizeBackfill(requestInfoWrapper);
		return ResponseEntity.ok(new PetBackfillCountResponse(petBackfillService.countRemaining()));
	}

	/**
	 * Ensures backfill is enabled and the caller is an employee with the state-level approver role.
	 *
	 * @param requestInfoWrapper request metadata to authorize
	 */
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

	/**
	 * Checks that a role is PTR_APPROVER at the configured state tenant or one of its cities.
	 *
	 * @param role role supplied by the authenticated request
	 * @return whether the role is valid for this backfill operation
	 */
	private boolean isBackfillApproverRole(Role role) {
		if (role == null || !PTRConstants.BACKFILL_EMPLOYEE_ROLE.equalsIgnoreCase(role.getCode())) {
			return false;
		}
		String stateTenantId = petConfiguration.getStateLevelTenantId();
		String roleTenantId = role.getTenantId();
		return StringUtils.isNotBlank(stateTenantId) && StringUtils.isNotBlank(roleTenantId)
				&& (roleTenantId.equals(stateTenantId) || roleTenantId.startsWith(stateTenantId + "."));
	}
}
