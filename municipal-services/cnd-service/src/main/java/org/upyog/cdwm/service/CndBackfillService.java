package org.upyog.cdwm.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import java.util.Objects;
import org.upyog.cdwm.web.models.CNDAddressDetail;
import org.upyog.cdwm.web.models.CNDApplicantDetail;
import org.upyog.cdwm.web.models.CNDApplicationDetail;
import org.upyog.cdwm.web.models.user.enums.AddressType;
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
        int skipped = 0;
        int failed = 0;
        String currentLastId = lastId;

        for (Map<String, Object> row : rows) {
            String applicationId = (String) row.get("application_id");
            currentLastId = applicationId;
            try {
                String tenantId = (String) row.get("tenant_id");
                String originalUserUuid = (String) row.get("user_uuid");
                Long originalAddressId = row.get("address_id") != null ? ((Number) row.get("address_id")).longValue() : null;
                String userUuid = originalUserUuid;
                Long addressId = originalAddressId;
                String mobileNumber = (String) row.get("applicant_mobile_number");

                if (!StringUtils.hasText(userUuid) && StringUtils.hasText(mobileNumber)) {
                    List<String> uuids = identityResolutionService.fetchUserUuidsByMobile(
                            requestInfo, mobileNumber, tenantId);
                    if (uuids.size() == 1) {
                        userUuid = uuids.get(0);
                    } else if (uuids.size() > 1) {
                        log.warn("Multiple users found for applicationId={}, skipping ambiguous mobile match", applicationId);
                    } else if (config.isUserAutoCreate()) {
                        CNDApplicantDetail applicant = CNDApplicantDetail.builder()
                                .nameOfApplicant((String) row.get("name_of_applicant"))
                                .mobileNumber(mobileNumber)
                                .emailId((String) row.get("email_id"))
                                .alternateMobileNumber((String) row.get("alternate_mobile_number"))
                                .build();
                        CNDAddressDetail addr = buildLegacyAddress(row);
                        CNDApplicationDetail detail = CNDApplicationDetail.builder()
                                .tenantId(tenantId)
                                .applicantDetail(applicant)
                                .addressDetail(addr)
                                .build();
                        identityResolutionService.resolveAndValidateUserAndAddress(requestInfo, detail);
                        userUuid = detail.getUserUuid();
                        if (addressId == null) {
                            addressId = detail.getAddressId();
                        }
                    }
                }
                if (addressId == null && StringUtils.hasText(userUuid) && config.isAddressAutoCreate()) {
                    CNDAddressDetail addr = buildLegacyAddress(row);
                    if (addr != null) {
                        CNDApplicationDetail detail = CNDApplicationDetail.builder()
                                .tenantId(tenantId)
                                .userUuid(userUuid)
                                .applicantDetailId(userUuid)
                                .addressDetail(addr)
                                .build();
                        identityResolutionService.resolveAndValidateUserAndAddress(requestInfo, detail);
                        addressId = detail.getAddressId();
                    }
                }
                boolean changed = !Objects.equals(originalUserUuid, userUuid)
                        || !Objects.equals(originalAddressId, addressId);
                if (changed) {
                    backfillRepository.updateUserAndAddress(applicationId, userUuid, addressId);
                    processed++;
                } else {
                    skipped++;
                }
            } catch (Exception ex) {
                failed++;
                log.error("Backfill failed for applicationId={}: {}", applicationId, ex.getMessage());
            }
        }

        long remaining = backfillRepository.countRemaining(currentLastId);
        Map<String, Object> result = new HashMap<>();
        result.put("processed", processed);
        result.put("skipped", skipped);
        result.put("failed", failed);
        result.put("lastId", currentLastId);
        result.put("remaining", remaining);
        return result;
    }

    /**
     * Builds a {@link org.upyog.cdwm.web.models.CNDAddressDetail} from legacy {@code ug_cnd_address_details_archive}
     * columns selected in the backfill query, or returns {@code null} if both addressLine1 and locality are blank.
     *
     * @param row backfill result row map
     * @return mapped {@link org.upyog.cdwm.web.models.CNDAddressDetail}, or {@code null}
     */
    private CNDAddressDetail buildLegacyAddress(Map<String, Object> row) {
        String addressLine1 = (String) row.get("address_line_1");
        String locality = (String) row.get("locality");
        if (!StringUtils.hasText(addressLine1) && !StringUtils.hasText(locality)) {
            return null;
        }
        AddressType type = AddressType.CORRESPONDENCE;
        if (row.get("address_type") instanceof String rawType && StringUtils.hasText(rawType)) {
            try {
                type = AddressType.valueOf(rawType);
            } catch (IllegalArgumentException ignored) {
                type = AddressType.CORRESPONDENCE;
            }
        }
        return CNDAddressDetail.builder()
                .houseNumber((String) row.get("house_number"))
                .addressLine1(addressLine1)
                .addressLine2((String) row.get("address_line_2"))
                .landmark((String) row.get("landmark"))
                .city((String) row.get("city"))
                .locality(locality)
                .pinCode((String) row.get("pincode"))
                .addressType(type)
                .build();
    }
}
