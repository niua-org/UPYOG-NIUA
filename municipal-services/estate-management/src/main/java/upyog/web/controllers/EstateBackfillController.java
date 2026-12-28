package upyog.web.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.egov.common.contract.response.ResponseInfo;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import upyog.service.EstateBackfillService;
import upyog.service.EstateBackfillService.BackfillBatchResult;
import upyog.util.ResponseInfoFactory;
import upyog.web.models.BackfillCountResponse;
import upyog.web.models.BackfillResponse;
import upyog.web.models.RequestInfoWrapper;

/**
 * Controller exposing keyset-paginated user-profile backfill endpoints for estate allotments.
 */
@RestController
@RequestMapping("/estate/allotment/v1")
@RequiredArgsConstructor
public class EstateBackfillController {

    private final EstateBackfillService backfillService;
    private final ResponseInfoFactory responseInfoFactory;

    /**
     * Triggers a keyset-paginated backfill batch for {@code user_uuid} and encrypted PII.
     *
     * @param requestInfoWrapper the request info wrapper
     * @param tenantId           optional tenant filter
     * @param lastId             optional last processed {@code allotment_id}
     * @param batchSize          optional batch size
     * @return backfill batch summary with {@link ResponseInfo}
     */
    @PostMapping("/_backfill")
    public ResponseEntity<BackfillResponse> backfill(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
            @RequestParam(required = false) String tenantId,
            @RequestParam(required = false) String lastId,
            @RequestParam(required = false) Integer batchSize) {
        BackfillBatchResult result = backfillService.runBackfillBatch(
                requestInfoWrapper.getRequestInfo(), tenantId, lastId, batchSize);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(
                requestInfoWrapper.getRequestInfo(), true);
        return new ResponseEntity<>(BackfillResponse.builder()
                .responseInfo(responseInfo)
                .processed(result.processed())
                .skipped(result.skipped())
                .failed(result.failed())
                .lastId(result.lastId())
                .remaining(result.remaining())
                .build(), HttpStatus.OK);
    }

    /**
     * Returns the count of legacy allotments still needing {@code user_uuid} backfill.
     *
     * @param requestInfoWrapper the request info wrapper
     * @param tenantId           optional tenant filter
     * @return {@link BackfillCountResponse} containing {@code remainingCount} and {@link ResponseInfo}
     */
    @PostMapping("/_backfill/count")
    public ResponseEntity<BackfillCountResponse> getRemainingCount(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
            @RequestParam(required = false) String tenantId) {
        long remaining = backfillService.getRemainingCount(requestInfoWrapper.getRequestInfo(), tenantId);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(
                requestInfoWrapper.getRequestInfo(), true);
        return new ResponseEntity<>(BackfillCountResponse.builder()
                .responseInfo(responseInfo)
                .remainingCount(remaining)
                .build(), HttpStatus.OK);
    }
}
