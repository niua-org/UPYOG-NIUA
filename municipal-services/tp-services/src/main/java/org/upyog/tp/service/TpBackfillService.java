package org.upyog.tp.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.repository.TpBackfillRepository;
import org.upyog.tp.repository.TpBackfillRepository.BackfillBookingRow;
import digit.models.coremodels.user.AddressV2;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import digit.models.coremodels.user.AddressV2;

import java.util.List;
import java.util.Objects;

/**
 * Service for keyset-paginated backfill of {@code applicant_uuid} and {@code address_detail_id} on legacy bookings.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TpBackfillService {

    private final TreePruningConfiguration config;
    private final TpBackfillRepository backfillRepository;
    private final UserIdentityResolutionService userIdentityResolutionService;

    /**
     * Returns the number of legacy bookings that still need {@code applicant_uuid} or {@code address_detail_id} backfill.
     *
     * @param requestInfo the request info of the caller
     * @return remaining booking count
     */
    public long getRemainingCount(RequestInfo requestInfo) {
        authorizeEmployee(requestInfo);
        return backfillRepository.getRemainingCount();
    }

    /**
     * Executes a single keyset-paginated backfill batch.
     *
     * @param requestInfo the request info
     * @param lastId      the last processed {@code booking_id}, or {@code null} to start from the beginning
     * @param batchSize   requested batch size (capped by {@code tp.backfill.max.batch.size})
     * @return typed {@link BackfillBatchResult} summary
     */
    public BackfillBatchResult runBackfillBatch(RequestInfo requestInfo, String lastId, Integer batchSize) {
        authorizeEmployee(requestInfo);
        if (!config.isBackfillEnabled()) {
            throw new CustomException(TreePruningConstants.BACKFILL_DISABLED, "Backfill is disabled in configuration");
        }
        int effectiveLimit = Math.min(
                batchSize != null && batchSize > 0 ? batchSize : config.getBackfillMaxBatchSize(),
                config.getBackfillMaxBatchSize());

        List<BackfillBookingRow> batch = backfillRepository.fetchBatch(lastId, effectiveLimit);
        int processed = 0;
        int failed = 0;
        String currentLastId = lastId;

        for (BackfillBookingRow row : batch) {
            String bookingId = row.bookingId();
            currentLastId = bookingId;
            try {
                String tenantId = row.tenantId();
                String mobileNumber = row.mobileNumber();
                String applicantUuid = row.applicantUuid();
                String addressDetailId = row.addressDetailId();

                if (!StringUtils.hasText(applicantUuid) && StringUtils.hasText(mobileNumber)) {
                    List<String> uuids = userIdentityResolutionService.searchUserUuidsByMobile(
                            requestInfo, mobileNumber, tenantId);
                    if (!uuids.isEmpty()) {
                        applicantUuid = uuids.get(0);
                    } else if (config.isUserAutoCreate()) {
                        ApplicantDetail legacyApplicant = backfillRepository.fetchLegacyApplicant(bookingId);
                        ApplicantDetail toCreate = legacyApplicant != null
                                ? legacyApplicant
                                : ApplicantDetail.builder().name(mobileNumber).mobileNumber(mobileNumber).build();
                        applicantUuid = userIdentityResolutionService.createCitizenUser(
                                requestInfo, toCreate, tenantId);
                    }
                }

                if (StringUtils.hasText(applicantUuid) && !StringUtils.hasText(addressDetailId)) {
                    addressDetailId = resolveAddressDetailId(requestInfo, bookingId, applicantUuid, tenantId);
                }

                // Only persist and count as processed when at least one profile reference actually changed
                boolean changed = !Objects.equals(applicantUuid, row.applicantUuid())
                        || !Objects.equals(addressDetailId, row.addressDetailId());
                if (changed && (StringUtils.hasText(applicantUuid) || StringUtils.hasText(addressDetailId))) {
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

        long remaining = backfillRepository.getRemainingCount();
        return new BackfillBatchResult(processed, failed, currentLastId, remaining);
    }

    /**
     * Resolves an {@code address_detail_id} for a legacy booking by matching existing profile addresses
     * against the legacy address row before auto-creating or falling back.
     */
    private String resolveAddressDetailId(RequestInfo requestInfo, String bookingId, String applicantUuid, String tenantId) {
        TreePruningBookingDetail legacyDetail = backfillRepository.fetchLegacyAddressDetail(bookingId);
        AddressV2 legacyAddress = legacyDetail != null ? legacyDetail.getAddress() : null;
        List<AddressV2> addresses = userIdentityResolutionService.searchAddresses(requestInfo, applicantUuid, tenantId);

        if (legacyAddress != null) {
            Long matchedId = findMatchingAddressId(addresses, legacyAddress);
            if (matchedId != null) {
                return String.valueOf(matchedId);
            }
            if (config.isAddressAutoCreate()) {
                Long createdId = userIdentityResolutionService.createAddressForUser(
                        requestInfo, applicantUuid, legacyDetail, tenantId);
                return createdId != null ? String.valueOf(createdId) : null;
            }
            // Do not attach an unrelated profile address when a legacy address exists but auto-create is disabled
            return null;
        }

        if (addresses != null && !addresses.isEmpty() && addresses.get(0).getId() != null) {
            return String.valueOf(addresses.get(0).getId());
        }
        return null;
    }

    /**
     * Finds the first profile address whose populated fields match the legacy booking address.
     */
    private Long findMatchingAddressId(List<AddressV2> addresses, AddressV2 legacyAddress) {
        if (addresses == null || addresses.isEmpty() || legacyAddress == null) {
            return null;
        }
        String legacyLocality = StringUtils.hasText(legacyAddress.getLocality())
                ? legacyAddress.getLocality()
                : legacyAddress.getLocality();
        boolean hasComparableField = StringUtils.hasText(legacyAddress.getHouseNumber())
                || StringUtils.hasText(legacyAddress.getStreetName())
                || StringUtils.hasText(legacyAddress.getAddress())
                || StringUtils.hasText(legacyLocality)
                || StringUtils.hasText(legacyAddress.getPinCode())
                || StringUtils.hasText(legacyAddress.getCity());
        if (!hasComparableField) {
            return null;
        }
        for (AddressV2 candidate : addresses) {
            if (candidate == null || candidate.getId() == null) {
                continue;
            }
            if (fieldMatchesIfPresent(legacyAddress.getHouseNumber(), candidate.getHouseNumber())
                    && fieldMatchesIfPresent(legacyAddress.getStreetName(), candidate.getStreetName())
                    && fieldMatchesIfPresent(legacyAddress.getAddress(), candidate.getAddress())
                    && fieldMatchesIfPresent(legacyLocality, candidate.getLocality())
                    && fieldMatchesIfPresent(legacyAddress.getPinCode(), candidate.getPinCode())
                    && fieldMatchesIfPresent(legacyAddress.getCity(), candidate.getCity())) {
                return candidate.getId();
            }
        }
        return null;
    }

    /**
     * Compares an expected legacy field value against an actual profile address field when expected is non-blank.
     */
    private boolean fieldMatchesIfPresent(String expected, String actual) {
        if (!StringUtils.hasText(expected)) {
            return true;
        }
        return StringUtils.hasText(actual) && expected.trim().equalsIgnoreCase(actual.trim());
    }

    /**
     * Enforces that backfill and backfill-count callers are EMPLOYEE users holding the SUPERUSER role.
     */
    private void authorizeEmployee(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(TreePruningConstants.UNAUTHORIZED, "Only authorized superuser employees may run backfill");
        }
        var caller = requestInfo.getUserInfo();
        boolean hasSuperuserRole = !CollectionUtils.isEmpty(caller.getRoles())
                && caller.getRoles().stream()
                        .filter(Objects::nonNull)
                        .map(Role::getCode)
                        .filter(StringUtils::hasText)
                        .anyMatch(code -> TreePruningConstants.SUPERUSER.equalsIgnoreCase(code.trim()));
        if (!TreePruningConstants.EMPLOYEE.equalsIgnoreCase(caller.getType()) || !hasSuperuserRole) {
            throw new CustomException(TreePruningConstants.UNAUTHORIZED, "Only authorized superuser employees may run backfill");
        }
    }

    /**
     * Typed summary returned by a single backfill batch execution.
     */
    public record BackfillBatchResult(int processed, int failed, String lastId, long remaining) {
    }
}
