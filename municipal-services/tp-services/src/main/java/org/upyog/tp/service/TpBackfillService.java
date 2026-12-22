package org.upyog.tp.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.repository.TpBackfillRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for keyset-paginated backfill of {@code user_uuid} and {@code address_id} on legacy bookings.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TpBackfillService {

    private final TreePruningConfiguration config;
    private final TpBackfillRepository backfillRepository;
    private final UserIdentityResolutionService userIdentityResolutionService;

    /**
     * Executes a single keyset-paginated backfill batch.
     *
     * @param requestInfo the request info
     * @param lastId      the last processed {@code booking_id}, or {@code null} to start from the beginning
     * @param batchSize   requested batch size (capped by {@code tp.backfill.max.batch.size})
     * @return summary map containing {@code processed}, {@code failed}, {@code lastId}, and {@code remaining}
     */
    public long getRemainingCount() {
        return backfillRepository.countRemaining();
    }

    public Map<String, Object> runBackfillBatch(RequestInfo requestInfo, String lastId, Integer batchSize) {
        if (requestInfo == null || requestInfo.getUserInfo() == null
                || TreePruningConstants.CITIZEN.equalsIgnoreCase(requestInfo.getUserInfo().getType())) {
            throw new CustomException("UNAUTHORIZED", "Only authorized employees may run backfill");
        }
        if (!config.isBackfillEnabled()) {
            throw new CustomException("BACKFILL_DISABLED", "Backfill is disabled in configuration");
        }
        int effectiveLimit = Math.min(
                batchSize != null && batchSize > 0 ? batchSize : config.getBackfillMaxBatchSize(),
                config.getBackfillMaxBatchSize());

        List<Map<String, Object>> batch = backfillRepository.fetchBatch(lastId, effectiveLimit);
        int processed = 0;
        int failed = 0;
        String currentLastId = lastId;

        for (Map<String, Object> row : batch) {
            String bookingId = (String) row.get("booking_id");
            currentLastId = bookingId;
            try {
                String tenantId = (String) row.get("tenant_id");
                String mobileNumber = (String) row.get("mobile_number");
                String applicantUuid = (String) row.get("applicant_uuid");
                String addressDetailId = (String) row.get("address_detail_id");

                if (!StringUtils.hasText(applicantUuid) && StringUtils.hasText(mobileNumber)) {
                    List<String> uuids = userIdentityResolutionService.searchUserUuidsByMobile(
                            requestInfo, mobileNumber, tenantId);
                    if (!uuids.isEmpty()) {
                        applicantUuid = uuids.get(0);
                    } else if (config.isUserAutoCreate()) {
                        log.debug("User auto-create enabled for booking {}", bookingId);
                    }
                }

                if (StringUtils.hasText(applicantUuid) && !StringUtils.hasText(addressDetailId)) {
                    List<org.upyog.tp.web.models.user.AddressV2> addresses =
                            userIdentityResolutionService.searchAddresses(requestInfo, applicantUuid, tenantId);
                    if (addresses != null && !addresses.isEmpty() && addresses.get(0).getId() != null) {
                        addressDetailId = String.valueOf(addresses.get(0).getId());
                    }
                }

                if (StringUtils.hasText(applicantUuid) || StringUtils.hasText(addressDetailId)) {
                    backfillRepository.updateUserProfile(bookingId, applicantUuid, addressDetailId);
                    processed++;
                } else {
                    failed++;
                }
            } catch (Exception e) {
                log.error("Backfill failed for booking {}: {}", bookingId, e.getMessage(), e);
                failed++;
            }
        }

        long remaining = backfillRepository.countRemaining();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("processed", processed);
        result.put("failed", failed);
        result.put("lastId", currentLastId);
        result.put("remaining", remaining);
        return result;
    }
}
