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

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Service for keyset-paginated backfill of {@code user_uuid} and encrypted PII on legacy estate allotments.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class EstateBackfillService {

    private final EstateConfiguration config;
    private final EstateBackfillRepository backfillRepository;
    private final UserIdentityResolutionService userIdentityResolutionService;
    private final EstateEncryptionService encryptionService;

    /**
     * Returns the number of legacy allotments still needing {@code user_uuid} backfill.
     *
     * @param requestInfo the request info of the caller
     * @param tenantId    optional tenant filter
     * @return remaining allotment count
     */
    public long getRemainingCount(RequestInfo requestInfo, String tenantId) {
        authorizeSuperuserEmployee(requestInfo);
        if (!config.isBackfillEnabled()) {
            throw new CustomException(ServiceConstants.BACKFILL_DISABLED, "Backfill is disabled in configuration");
        }
        return backfillRepository.getRemainingCount(tenantId);
    }

    /**
     * Executes a single keyset-paginated backfill batch.
     *
     * @param requestInfo the request info
     * @param tenantId    optional tenant filter
     * @param lastId      the last processed {@code allotment_id}, or {@code null} to start from the beginning
     * @param batchSize   requested batch size (capped by {@code estate.backfill.max.batch.size})
     * @return typed {@link BackfillBatchResult} summary
     */
    public BackfillBatchResult runBackfillBatch(RequestInfo requestInfo, String tenantId,
                                                String lastId, Integer batchSize) {
        authorizeSuperuserEmployee(requestInfo);
        if (!config.isBackfillEnabled()) {
            throw new CustomException(ServiceConstants.BACKFILL_DISABLED, "Backfill is disabled in configuration");
        }
        int effectiveLimit = Math.min(
                batchSize != null && batchSize > 0 ? batchSize : config.getBackfillMaxBatchSize(),
                config.getBackfillMaxBatchSize());

        List<BackfillAllotmentRow> batch = backfillRepository.fetchBatch(tenantId, lastId, effectiveLimit);
        int processed = 0;
        int failed = 0;
        String currentLastId = lastId;
        String operatorUuid = requestInfo.getUserInfo().getUuid();

        for (BackfillAllotmentRow row : batch) {
            String allotmentId = row.allotmentId();
            currentLastId = allotmentId;
            try {
                String rowTenantId = row.tenantId();
                String mobileNumber = row.mobileNumber();
                String userUuid = row.userUuid();

                String plainEmail = decryptIfEncrypted(row.emailId());
                String plainAltMobile = decryptIfEncrypted(row.alternateContactNo());

                if (!StringUtils.hasText(userUuid) && StringUtils.hasText(mobileNumber)) {
                    List<String> uuids = userIdentityResolutionService.searchUserUuidsByMobile(
                            requestInfo, mobileNumber, rowTenantId);
                    if (uuids.size() > 1) {
                        log.warn("Skipping backfill for allotment {} due to multiple user matches for mobile", allotmentId);
                        failed++;
                        continue;
                    } else if (uuids.size() == 1) {
                        if (!StringUtils.hasText(row.alloteeName())) {
                            log.warn("Skipping backfill for allotment {} due to blank legacy name", allotmentId);
                            failed++;
                            continue;
                        }
                        String candidateUuid = uuids.get(0);
                        var profile = userIdentityResolutionService.fetchUserByUuid(requestInfo, candidateUuid);
                        if (!normalizeName(row.alloteeName()).equals(normalizeName(profile.getName()))) {
                            log.warn("Skipping backfill for allotment {} due to name mismatch", allotmentId);
                            failed++;
                            continue;
                        }
                        userUuid = candidateUuid;
                    } else if (config.isUserAutoCreate()) {
                        ApplicantDetail toCreate = ApplicantDetail.builder()
                                .name(StringUtils.hasText(row.alloteeName()) ? row.alloteeName() : mobileNumber)
                                .mobileNumber(mobileNumber)
                                .emailId(plainEmail)
                                .alternateMobileNumber(plainAltMobile)
                                .build();
                        userUuid = userIdentityResolutionService.createCitizenUser(
                                requestInfo, toCreate, rowTenantId);
                    }
                }

                if (!Objects.equals(userUuid, row.userUuid()) && StringUtils.hasText(userUuid)) {
                    String encEmail = StringUtils.hasText(plainEmail) ? encryptionService.encrypt(plainEmail) : null;
                    String encAltMobile = StringUtils.hasText(plainAltMobile) ? encryptionService.encrypt(plainAltMobile) : null;
                    int updated = backfillRepository.updateUserProfile(
                            allotmentId, userUuid, encEmail, encAltMobile, operatorUuid, System.currentTimeMillis());
                    if (updated > 0) {
                        processed++;
                    } else {
                        failed++;
                    }
                } else {
                    failed++;
                }
            } catch (Exception e) {
                log.error("Backfill failed for allotment {}: {}", allotmentId, e.getMessage());
                failed++;
            }
        }

        long remaining = backfillRepository.getRemainingCount(tenantId);
        return new BackfillBatchResult(processed, failed, currentLastId, remaining);
    }

    /**
     * Decrypts a stored value if it is in {@code <keyId>|<ciphertext>} format; otherwise returns it as-is.
     */
    private String decryptIfEncrypted(String value) {
        if (!StringUtils.hasText(value) || !isEncryptedValue(value)) {
            return value;
        }
        List<String> decrypted = encryptionService.decryptBatch(Collections.singletonList(value));
        if (CollectionUtils.isEmpty(decrypted) || !StringUtils.hasText(decrypted.get(0))) {
            throw new CustomException(ServiceConstants.DECRYPTION_ERROR, "Failed to decrypt legacy field during backfill");
        }
        return decrypted.get(0);
    }

    private boolean isEncryptedValue(String value) {
        int pipeIdx = value.indexOf('|');
        if (pipeIdx <= 0 || pipeIdx == value.length() - 1) {
            return false;
        }
        for (int i = 0; i < pipeIdx; i++) {
            if (!Character.isDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Normalizes a person's name by trimming, collapsing internal whitespace, and lowercasing for comparison.
     */
    private String normalizeName(String name) {
        if (!StringUtils.hasText(name)) {
            return "";
        }
        return name.trim().replaceAll("\\s+", " ").toLowerCase();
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
