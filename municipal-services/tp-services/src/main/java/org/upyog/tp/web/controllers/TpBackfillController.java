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
     * Triggers a keyset-paginated backfill batch for {@code user_uuid} and {@code address_id}.
     *
     * @param requestInfoWrapper the request info wrapper
     * @param lastId             optional last processed {@code booking_id}
     * @param batchSize          optional batch size
     * @return backfill batch summary
     */
    @PostMapping("/tree-pruning/v1/_backfill")
    @Operation(summary = "Backfill user_uuid and address_id", description = "Runs a keyset-paginated backfill batch")
    public ResponseEntity<Map<String, Object>> backfill(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
            @RequestParam(required = false) String lastId,
            @RequestParam(required = false) Integer batchSize) {
        Map<String, Object> result = backfillService.runBackfillBatch(
                requestInfoWrapper.getRequestInfo(), lastId, batchSize);
        return new ResponseEntity<>(result, HttpStatus.OK);
    }

    @PostMapping("/tree-pruning/v1/_backfill/count")
    @Operation(summary = "Count remaining bookings for backfill", description = "Returns the count of bookings still needing backfill")
    public ResponseEntity<Map<String, Object>> backfillCount(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper) {
        long remaining = backfillService.getRemainingCount();
        return new ResponseEntity<>(Collections.singletonMap("remainingCount", remaining), HttpStatus.OK);
    }
}
