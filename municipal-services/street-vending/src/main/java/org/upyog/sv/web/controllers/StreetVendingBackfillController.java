package org.upyog.sv.web.controllers;

import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.service.StreetVendingBackfillService;
import org.upyog.sv.util.StreetVendingUtil;
import org.upyog.sv.web.models.common.RequestInfoWrapper;
import org.upyog.sv.web.models.common.ResponseInfo;
import org.upyog.sv.web.models.common.ResponseInfo.StatusEnum;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;

/**
 * Controller exposing the legacy application backfill endpoint.
 */
@Controller
@RequestMapping("/street-vending")
@RequiredArgsConstructor
public class StreetVendingBackfillController {

	private final StreetVendingBackfillService backfillService;

	/**
	 * Backfills {@code vendor_uuid}, {@code permanent_address_id}, and
	 * {@code correspondence_address_id} for legacy street-vending applications.
	 *
	 * @param requestInfoWrapper request metadata wrapper
	 * @param tenantId           optional tenant filter
	 * @param limit              maximum number of applications to process (default 100)
	 * @param autoCreate         whether to auto-create missing users in {@code egov-user} (default false)
	 * @return summary counts of processed, updated, and failed applications
	 */
	@RequestMapping(value = "/_backfill", method = RequestMethod.POST)
	@Operation(summary = "Backfill legacy street vending applications", description = "Backfills vendor_uuid and address IDs from archive tables")
	public ResponseEntity<Map<String, Object>> backfillLegacyApplications(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@RequestParam(value = "tenantId", required = false) String tenantId,
			@RequestParam(value = "limit", defaultValue = "100") int limit,
			@RequestParam(value = "autoCreate", defaultValue = "false") boolean autoCreate) {
		Map<String, Integer> result = backfillService.backfillLegacyApplications(
				requestInfoWrapper.getRequestInfo(), tenantId, limit, autoCreate);
		ResponseInfo responseInfo = StreetVendingUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
				StreetVendingConstants.APPLICATIONS_FOUND, StatusEnum.SUCCESSFUL);
		Map<String, Object> body = new HashMap<>();
		body.put("ResponseInfo", responseInfo);
		body.put("backfillSummary", result);
		return new ResponseEntity<>(body, HttpStatus.OK);
	}

	/**
	 * Returns the count of legacy street-vending applications still needing backfill.
	 *
	 * @param requestInfoWrapper request metadata wrapper
	 * @param tenantId           optional tenant filter
	 * @return response containing {@code pendingCount}
	 */
	@RequestMapping(value = "/_backfillCount", method = RequestMethod.POST)
	@Operation(summary = "Count pending backfill applications", description = "Returns how many legacy applications still need backfill")
	public ResponseEntity<Map<String, Object>> getPendingBackfillCount(
			@RequestBody RequestInfoWrapper requestInfoWrapper,
			@RequestParam(value = "tenantId", required = false) String tenantId) {
		int pendingCount = backfillService.getPendingBackfillCount(requestInfoWrapper.getRequestInfo(), tenantId);
		ResponseInfo responseInfo = StreetVendingUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
				StreetVendingConstants.APPLICATIONS_FOUND, StatusEnum.SUCCESSFUL);
		Map<String, Object> body = new HashMap<>();
		body.put("ResponseInfo", responseInfo);
		body.put("pendingCount", pendingCount);
		return new ResponseEntity<>(body, HttpStatus.OK);
	}
}
