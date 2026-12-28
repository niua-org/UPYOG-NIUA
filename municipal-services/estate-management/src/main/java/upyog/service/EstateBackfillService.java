package upyog.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import upyog.config.EstateConfiguration;
import upyog.config.ServiceConstants;
import upyog.repository.EstateBackfillRepository;
import upyog.repository.EstateBackfillRepository.BackfillAllotmentRow;
import upyog.web.models.ApplicantDetail;

import java.util.List;
import java.util.Objects;

/**
 * Service for keyset-paginated backfill of {@code user_uuid} on legacy estate allotments.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class EstateBackfillService {

    private final EstateConfiguration config;
    private final EstateBackfillRepository backfillRepository;
    private final UserIdentityResolutionService userIdentityResolutionService;

    /**
     * Returns the number of legacy allotments still needing {@code user_uuid} backfill.
     *
     * @param requestInfo the request info of the caller
     * @return remaining allotment count
     */
    public long getRemainingCount(RequestInfo requestInfo) {
        authorizeSuperuserEmployee(requestInfo);
        return backfillRepository.getRemainingCount();
    }

    /**
     * Executes a single keyset-paginated backfill batch.
     *
     * @param requestInfo the request info
     * @param lastId      the last processed {@code allotment_id}, or {@code null} to start from the beginning
     * @param batchSize   requested batch size (capped by {@code estate.backfill.max.batch.size})
     * @return typed {@link BackfillBatchResult} summary
     */
    public BackfillBatchResult runBackfillBatch(RequestInfo requestInfo, String lastId, Integer batchSize) {
        authorizeSuperuserEmployee(requestInfo);
        if (!config.isBackfillEnabled()) {
            throw new CustomException(ServiceConstants.BACKFILL_DISABLED, "Backfill is disabled in configuration");
        }
        int effectiveLimit = Math.min(
                batchSize != null && batchSize > 0 ? batchSize : config.getBackfillMaxBatchSize(),
                config.getBackfillMaxBatchSize());

        List<BackfillAllotmentRow> batch = backfillRepository.fetchBatch(lastId, effectiveLimit);
        int processed = 0;
        int failed = 0;
        String currentLastId = lastId;

        for (BackfillAllotmentRow row : batch) {
            String allotmentId = row.allotmentId();
            currentLastId = allotmentId;
            try {
                String tenantId = row.tenantId();
                String mobileNumber = row.mobileNumber();
                String userUuid = row.userUuid();

                if (!StringUtils.hasText(userUuid) && StringUtils.hasText(mobileNumber)) {
                    List<String> uuids = userIdentityResolutionService.searchUserUuidsByMobile(
                            requestInfo, mobileNumber, tenantId);
                    if (uuids.size() > 1) {
                        log.warn("Skipping backfill for allotment {} due to multiple user matches for mobile", allotmentId);
                        failed++;
                        continue;
                    } else if (uuids.size() == 1) {
                        userUuid = uuids.get(0);
                    } else if (config.isUserAutoCreate()) {
                        ApplicantDetail toCreate = ApplicantDetail.builder()
                                .name(StringUtils.hasText(row.alloteeName()) ? row.alloteeName() : mobileNumber)
                                .mobileNumber(mobileNumber)
                                .emailId(row.emailId())
                                .alternateMobileNumber(row.alternateContactNo())
                                .build();
                        userUuid = userIdentityResolutionService.createCitizenUser(
                                requestInfo, toCreate, tenantId);
                    }
                }

                if (!Objects.equals(userUuid, row.userUuid()) && StringUtils.hasText(userUuid)) {
                    backfillRepository.updateUserProfile(allotmentId, userUuid);
                    processed++;
                } else {
                    failed++;
                }
            } catch (Exception e) {
                log.error("Backfill failed for allotment {}: {}", allotmentId, e.getMessage());
                failed++;
            }
        }

        long remaining = backfillRepository.getRemainingCount();
        return new BackfillBatchResult(processed, failed, currentLastId, remaining);
    }

    /**
     * Enforces that backfill and backfill-count callers are {@code EMPLOYEE} users holding the {@code SUPERUSER} role.
     */
    private void authorizeSuperuserEmployee(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED,
                    "Only authorized superuser employees may run backfill");
        }
        var caller = requestInfo.getUserInfo();
        boolean hasSuperuserRole = !CollectionUtils.isEmpty(caller.getRoles())
                && caller.getRoles().stream()
                .filter(Objects::nonNull)
                .map(Role::getCode)
                .filter(StringUtils::hasText)
                .anyMatch(code -> ServiceConstants.SUPERUSER.equalsIgnoreCase(code.trim()));
        if (!ServiceConstants.EMPLOYEE.equalsIgnoreCase(caller.getType()) || !hasSuperuserRole) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED,
                    "Only authorized superuser employees may run backfill");
        }
    }

    /**
     * Typed summary returned by a single backfill batch execution.
     */
    public record BackfillBatchResult(int processed, int failed, String lastId, long remaining) {
    }
}
