package org.upyog.cdwm.web.controllers;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.upyog.cdwm.service.CndBackfillService;

import digit.models.coremodels.RequestInfoWrapper;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;

/**
 * Controller for triggering CND user/address backfill batches.
 */
@RestController
@RequestMapping("/v1/backfill")
public class CndBackfillController {

    private final CndBackfillService backfillService;

    /**
     * Constructs a {@link CndBackfillController}.
     *
     * @param backfillService Service for executing backfill batches.
     */
    public CndBackfillController(CndBackfillService backfillService) {
        this.backfillService = backfillService;
    }

    /**
     * Executes a single keyset-paginated backfill batch.
     *
     * @param requestInfoWrapper Wrapper containing {@code RequestInfo}.
     * @param lastId             Optional last processed {@code application_id} (exclusive).
     * @param batchSize          Optional batch size.
     * @return ResponseEntity with {@code processed}, {@code failed}, {@code lastId}, and {@code remaining}.
     */
    @PostMapping("/_run")
    @Operation(summary = "Run CND backfill batch", description = "Backfills user_uuid and address_id in batches.")
    public ResponseEntity<Map<String, Object>> runBackfill(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
            @RequestParam(required = false) String lastId,
            @RequestParam(required = false) Integer batchSize) {
        Map<String, Object> result = backfillService.runBackfillBatch(
                requestInfoWrapper.getRequestInfo(), lastId, batchSize);
        return new ResponseEntity<>(result, HttpStatus.OK);
    }
}
