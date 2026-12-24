package org.upyog.cdwm.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.upyog.cdwm.config.CNDConfiguration;
import org.upyog.cdwm.repository.CndBackfillRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Service for backfilling {@code user_uuid} and {@code address_id} on legacy CND applications.
 */
@Slf4j
@Service
public class CndBackfillService {

    private final CndBackfillRepository backfillRepository;
    private final UserIdentityResolutionService identityResolutionService;
    private final CNDConfiguration config;

    /**
     * Constructs a {@link CndBackfillService}.
     *
     * @param backfillRepository        Repository for keyset-paginated backfill reads/writes.
     * @param identityResolutionService Service for resolving user UUIDs.
     * @param config                    CND configuration.
     */
    public CndBackfillService(CndBackfillRepository backfillRepository,
                              UserIdentityResolutionService identityResolutionService,
                              CNDConfiguration config) {
        this.backfillRepository = backfillRepository;
        this.identityResolutionService = identityResolutionService;
        this.config = config;
    }

    /**
     * Runs a single keyset-paginated backfill batch.
     *
     * @param requestInfo The request info.
     * @param lastId      The last processed {@code application_id} (exclusive), or {@code null}.
     * @param batchSize   Requested batch size (capped by {@code config.getBackfillMaxBatchSize()}).
     * @return Summary map containing {@code processed}, {@code failed}, {@code lastId}, and {@code remaining}.
     */
    public Map<String, Object> runBackfillBatch(RequestInfo requestInfo, String lastId, Integer batchSize) {
        if (!config.isBackfillEnabled()) {
            throw new CustomException("BACKFILL_DISABLED", "CND backfill is disabled in configuration");
        }
        int effectiveBatchSize = (batchSize != null && batchSize > 0)
                ? Math.min(batchSize, config.getBackfillMaxBatchSize())
                : config.getBackfillMaxBatchSize();

        List<Map<String, Object>> rows = backfillRepository.fetchBackfillBatch(lastId, effectiveBatchSize);
        int processed = 0;
        int failed = 0;
        String currentLastId = lastId;

        for (Map<String, Object> row : rows) {
            String applicationId = (String) row.get("application_id");
            currentLastId = applicationId;
            try {
                String tenantId = (String) row.get("tenant_id");
                String userUuid = (String) row.get("user_uuid");
                Long addressId = row.get("address_id") != null ? ((Number) row.get("address_id")).longValue() : null;
                String mobileNumber = (String) row.get("applicant_mobile_number");

                if (!StringUtils.hasText(userUuid) && StringUtils.hasText(mobileNumber)) {
                    List<String> uuids = identityResolutionService.fetchUserUuidsByMobile(
                            requestInfo, mobileNumber, tenantId);
                    if (uuids.size() == 1) {
                        userUuid = uuids.get(0);
                    } else if (uuids.size() > 1) {
                        log.warn("Multiple users found for applicationId={}, skipping ambiguous mobile match", applicationId);
                    } else if (config.isUserAutoCreate()) {
                        log.info("User auto-create enabled for applicationId={}", applicationId);
                    }
                }
                if (addressId == null && config.isAddressAutoCreate() && StringUtils.hasText(userUuid)) {
                    log.info("Address auto-create enabled for applicationId={}, userUuid={}", applicationId, userUuid);
                }
                if (StringUtils.hasText(userUuid) || addressId != null) {
                    backfillRepository.updateUserAndAddress(applicationId, userUuid, addressId);
                }
                processed++;
            } catch (Exception ex) {
                failed++;
                log.error("Backfill failed for applicationId={}: {}", applicationId, ex.getMessage());
            }
        }

        long remaining = backfillRepository.countRemaining(currentLastId);
        Map<String, Object> result = new HashMap<>();
        result.put("processed", processed);
        result.put("failed", failed);
        result.put("lastId", currentLastId);
        result.put("remaining", remaining);
        return result;
    }
}
