package org.upyog.tp.web.controllers;

import digit.models.coremodels.RequestInfoWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.upyog.tp.service.TpBackfillService;
import org.upyog.tp.service.TpBackfillService.BackfillBatchResult;

import java.util.Collections;
import java.util.Map;

/**
 * Controller exposing the user-profile backfill endpoint for Tree Pruning bookings.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Tree Pruning Backfill", description = "Backfill APIs for Tree Pruning")
public class TpBackfillController {

    private final TpBackfillService backfillService;

    /**
     * Triggers a keyset-paginated backfill batch for {@code applicant_uuid} and {@code address_detail_id}.
     *
     * @param requestInfoWrapper the request info wrapper
     * @param lastId             optional last processed {@code booking_id}
     * @param batchSize          optional batch size
     * @return backfill batch summary
     */
    @PostMapping("/tree-pruning/v1/_backfill")
    @Operation(summary = "Backfill applicant_uuid and address_detail_id", description = "Runs a keyset-paginated backfill batch")
    public ResponseEntity<BackfillBatchResult> backfill(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
            @RequestParam(required = false) String lastId,
            @RequestParam(required = false) Integer batchSize) {
        BackfillBatchResult result = backfillService.runBackfillBatch(
                requestInfoWrapper.getRequestInfo(), lastId, batchSize);
        return new ResponseEntity<>(result, HttpStatus.OK);
    }

    /**
     * Returns the count of legacy bookings still needing backfill.
     *
     * @param requestInfoWrapper the request info wrapper
     * @return map containing {@code remainingCount}
     */
    @PostMapping("/tree-pruning/v1/_backfill/count")
    @Operation(summary = "Count remaining bookings for backfill", description = "Returns the count of bookings still needing backfill")
    public ResponseEntity<Map<String, Long>> getRemainingCount(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper) {
        long remaining = backfillService.getRemainingCount(requestInfoWrapper.getRequestInfo());
        return new ResponseEntity<>(Collections.singletonMap("remainingCount", remaining), HttpStatus.OK);
    }
}
