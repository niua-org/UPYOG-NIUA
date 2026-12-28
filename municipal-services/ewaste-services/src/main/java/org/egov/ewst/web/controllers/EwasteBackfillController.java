package org.egov.ewst.web.controllers;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.ewst.config.EwasteConfiguration;
import org.egov.ewst.service.EwasteBackfillService;
import org.egov.ewst.util.EwasteConstants;
import org.egov.ewst.web.contracts.RequestInfoWrapper;
import org.egov.tracer.model.CustomException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dedicated controller for backfilling {@code user_uuid} and {@code address_id}
 * on legacy {@code eg_ew_requests} records, gated by {@code ewaste.backfill.enabled}.
 */
@RestController
@RequestMapping("/ewaste-request")
@Slf4j
public class EwasteBackfillController {

    private final EwasteBackfillService backfillService;
    private final EwasteConfiguration config;

    /**
     * Constructs {@link EwasteBackfillController} with backfill service and configuration.
     *
     * @param backfillService backfill service
     * @param config          service configuration
     */
    public EwasteBackfillController(EwasteBackfillService backfillService, EwasteConfiguration config) {
        this.backfillService = backfillService;
        this.config = config;
    }

    /**
     * Triggers a batch backfill of {@code user_uuid} and {@code address_id} using keyset pagination.
     *
     * @param requestInfoWrapper request metadata (must be an {@code EMPLOYEE} caller)
     * @param tenantId           tenant identifier
     * @param batchSize          number of records to process (capped at configured maxBatchSize)
     * @param lastId             keyset cursor (last processed {@code eg_ew_requests.id})
     * @return summary of processed records
     */
    @PostMapping("/_backfill")
    public ResponseEntity<Map<String, Object>> backfill(
            @RequestBody RequestInfoWrapper requestInfoWrapper,
            @RequestParam String tenantId,
            @RequestParam(defaultValue = "50") int batchSize,
            @RequestParam(required = false) String lastId) {

        validateBackfillAccess(requestInfoWrapper);

        int cappedBatch = Math.min(Math.max(batchSize, 1), config.getBackfillMaxBatchSize());
        Map<String, Object> summary = backfillService.backfillBatchSummary(
                requestInfoWrapper.getRequestInfo(), tenantId, cappedBatch, lastId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tenantId", tenantId);
        result.put("batchSize", cappedBatch);
        result.putAll(summary);
        result.put("remaining", backfillService.countPending(tenantId));
        return new ResponseEntity<>(result, HttpStatus.OK);
    }

    /**
     * Returns the count of legacy {@code eg_ew_requests} rows pending backfill for {@code tenantId}.
     *
     * @param requestInfoWrapper request metadata (must be an {@code EMPLOYEE} caller)
     * @param tenantId           tenant identifier
     * @return pending row count
     */
    @PostMapping("/_backfill/count")
    public ResponseEntity<Map<String, Object>> backfillCount(
            @RequestBody RequestInfoWrapper requestInfoWrapper,
            @RequestParam String tenantId) {

        validateBackfillAccess(requestInfoWrapper);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tenantId", tenantId);
        result.put("pendingCount", backfillService.countPending(tenantId));
        return new ResponseEntity<>(result, HttpStatus.OK);
    }

    /**
     * Validates that the caller is an authenticated EMPLOYEE before running backfill.
     *
     * @param requestInfoWrapper request wrapper containing {@code RequestInfo}
     */
    private void validateBackfillAccess(RequestInfoWrapper requestInfoWrapper) {
        if (!config.isBackfillEnabled()) {
            throw new CustomException(EwasteConstants.BACKFILL_DISABLED,
                    "Ewaste backfill endpoint is disabled");
        }
        RequestInfo requestInfo = requestInfoWrapper != null ? requestInfoWrapper.getRequestInfo() : null;
        if (requestInfo == null || requestInfo.getUserInfo() == null
                || !EwasteConstants.USER_TYPE_EMPLOYEE.equalsIgnoreCase(requestInfo.getUserInfo().getType())) {
            throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
                    "Only EMPLOYEE callers may invoke backfill");
        }
    }
}
