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
import org.upyog.tp.repository.TpBackfillRepository.BackfillBookingRow;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.user.AddressV2;

import java.util.List;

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
                    List<AddressV2> addresses =
                            userIdentityResolutionService.searchAddresses(requestInfo, applicantUuid, tenantId);
                    if (addresses != null && !addresses.isEmpty() && addresses.get(0).getId() != null) {
                        addressDetailId = String.valueOf(addresses.get(0).getId());
                    } else if (config.isAddressAutoCreate()) {
                        TreePruningBookingDetail legacyDetail = backfillRepository.fetchLegacyAddressDetail(bookingId);
                        if (legacyDetail != null && legacyDetail.getAddress() != null) {
                            Long createdId = userIdentityResolutionService.createAddressForUser(
                                    requestInfo, applicantUuid, legacyDetail, tenantId);
                            if (createdId != null) {
                                addressDetailId = String.valueOf(createdId);
                            }
                        }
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

        long remaining = backfillRepository.getRemainingCount();
        return new BackfillBatchResult(processed, failed, currentLastId, remaining);
    }

    private void authorizeEmployee(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null
                || !TreePruningConstants.EMPLOYEE.equalsIgnoreCase(requestInfo.getUserInfo().getType())) {
            throw new CustomException(TreePruningConstants.UNAUTHORIZED, "Only authorized employees may run backfill");
        }
    }

    /**
     * Typed summary returned by a single backfill batch execution.
     */
    public record BackfillBatchResult(int processed, int failed, String lastId, long remaining) {
    }
}
