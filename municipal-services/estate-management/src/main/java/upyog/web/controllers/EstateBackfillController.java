package upyog.web.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import upyog.service.EstateBackfillService;
import upyog.service.EstateBackfillService.BackfillBatchResult;
import upyog.web.models.RequestInfoWrapper;

import java.util.Collections;
import java.util.Map;

/**
 * Controller exposing keyset-paginated user-profile backfill endpoints for estate allotments.
 */
@RestController
@RequestMapping("/estate/allotment/v1")
@RequiredArgsConstructor
public class EstateBackfillController {

    private final EstateBackfillService backfillService;

    /**
     * Triggers a keyset-paginated backfill batch for {@code user_uuid} and encrypted PII.
     *
     * @param requestInfoWrapper the request info wrapper
     * @param tenantId           optional tenant filter
     * @param lastId             optional last processed {@code allotment_id}
     * @param batchSize          optional batch size
     * @return backfill batch summary
     */
    @PostMapping("/_backfill")
    public ResponseEntity<BackfillBatchResult> backfill(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
            @RequestParam(required = false) String tenantId,
            @RequestParam(required = false) String lastId,
            @RequestParam(required = false) Integer batchSize) {
        BackfillBatchResult result = backfillService.runBackfillBatch(
                requestInfoWrapper.getRequestInfo(), tenantId, lastId, batchSize);
        return new ResponseEntity<>(result, HttpStatus.OK);
    }

    /**
     * Returns the count of legacy allotments still needing {@code user_uuid} backfill.
     *
     * @param requestInfoWrapper the request info wrapper
     * @param tenantId           optional tenant filter
     * @return map containing {@code remainingCount}
     */
    @PostMapping("/_backfill/count")
    public ResponseEntity<Map<String, Long>> getRemainingCount(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
            @RequestParam(required = false) String tenantId) {
        long remaining = backfillService.getRemainingCount(requestInfoWrapper.getRequestInfo(), tenantId);
        return new ResponseEntity<>(Collections.singletonMap("remainingCount", remaining), HttpStatus.OK);
    }
}
