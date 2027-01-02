package org.egov.ewst.service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.ewst.config.EwasteConfiguration;
import digit.models.coremodels.user.AddressV2;
import org.egov.ewst.models.Applicant;
import org.egov.ewst.models.user.User;
import org.egov.ewst.repository.EwasteBackfillRepository;
import org.egov.ewst.user.mapper.UserAddressMapper;
import digit.models.coremodels.user.AddressV2;
import org.egov.ewst.user.service.UserIdentityResolutionService;
import org.springframework.stereotype.Service;

/**
 * Service for batch-backfilling {@code user_uuid} and {@code address_id} on legacy
 * {@code eg_ew_requests} rows.
 */
@Service
@Slf4j
public class EwasteBackfillService {

    private final EwasteBackfillRepository backfillRepository;
    private final UserIdentityResolutionService userIdentityResolutionService;
    private final UserAddressMapper userAddressMapper;
    private final EwasteConfiguration config;

    /**
     * Constructs {@link EwasteBackfillService} with backfill repository, user resolution, and configuration collaborators.
     *
     * @param backfillRepository            backfill repository
     * @param userIdentityResolutionService user and address resolution service
     * @param userAddressMapper             user and address DTO mapper
     * @param config                        service configuration
     */
    public EwasteBackfillService(EwasteBackfillRepository backfillRepository,
                                 UserIdentityResolutionService userIdentityResolutionService,
                                 UserAddressMapper userAddressMapper,
                                 EwasteConfiguration config) {
        this.backfillRepository = backfillRepository;
        this.userIdentityResolutionService = userIdentityResolutionService;
        this.userAddressMapper = userAddressMapper;
        this.config = config;
    }

    /**
     * Counts legacy {@code eg_ew_requests} rows for {@code tenantId} where {@code user_uuid IS NULL}.
     *
     * @param tenantId tenant identifier
     * @return count of pending rows
     */
    public long countPending(String tenantId) {
        return backfillRepository.countPending(tenantId);
    }

    /**
     * Backfills up to {@code batchSize} legacy records and returns summary metrics.
     *
     * @param requestInfo request metadata
     * @param tenantId    tenant identifier
     * @param batchSize   maximum number of rows to process
     * @param lastId      optional keyset cursor
     * @return map containing {@code processed}, {@code failed}, and {@code lastId}
     */
    public Map<String, Object> backfillBatchSummary(RequestInfo requestInfo, String tenantId, int batchSize, String lastId) {
        List<Map<String, Object>> rows = backfillRepository.findLegacyBatch(tenantId, lastId, batchSize);
        int updated = 0;
        int failed = 0;
        String lastProcessedId = lastId;
        for (Map<String, Object> row : rows) {
            String id = (String) row.get("id");
            lastProcessedId = id;
            try {
                String mobileNumber = (String) row.get("mobilenumber");
                String createdBy = (String) row.get("createdby");
                String userUuid;
                Long addressId = null;

                if (StringUtils.isBlank(mobileNumber) && StringUtils.isNotBlank(createdBy)) {
                    Map<String, User> users = userIdentityResolutionService.fetchUsersByUuids(
                            requestInfo, Collections.singleton(createdBy), tenantId);
                    if (!users.containsKey(createdBy)) {
                        throw new IllegalStateException("createdby user not found in egov-user: " + createdBy);
                    }
                    userUuid = createdBy;
                    Map<Long, AddressV2> addresses = userIdentityResolutionService.fetchAddressesByUuids(
                            requestInfo, Collections.singleton(userUuid), tenantId);
                    if (!addresses.isEmpty()) {
                        addressId = addresses.keySet().iterator().next();
                    }
                } else {
                    Applicant applicant = Applicant.builder()
                            .applicantName((String) row.get("applicantname"))
                            .mobileNumber(mobileNumber)
                            .emailId((String) row.get("emailid"))
                            .build();
                    AddressV2 addr = AddressV2.builder()
                            .houseName((String) row.get("buildingname"))
                            .streetName((String) row.get("street"))
                            .address((String) row.get("addressline1"))
                            .address2((String) row.get("addressline2"))
                            .landmark((String) row.get("landmark"))
                            .city((String) row.get("city"))
                            .pinCode((String) row.get("pincode"))
                            .build();
                    User userInput = userAddressMapper.toUserInput(applicant);
                    AddressV2 addrInput = userAddressMapper.toAddressV2Input(addr, tenantId);
                    userUuid = userIdentityResolutionService.resolveOrCreateUserUuid(
                            requestInfo, null, userInput, addrInput, tenantId, config.isUserAutoCreate());
                    try {
                        addressId = userIdentityResolutionService.resolveOrCreateAddressId(
                                requestInfo, null, userUuid, addrInput, tenantId, config.isAddressAutoCreate());
                    } catch (Exception addrEx) {
                        log.warn("Backfill address resolution skipped for ewId={}: {}", id, addrEx.getMessage());
                    }
                }
                backfillRepository.updateUserAndAddressRef(userUuid, addressId, id);
                updated++;
            } catch (Exception ex) {
                failed++;
                log.warn("Backfill failed for ewId={}: {}", id, ex.getMessage());
            }
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("processed", updated);
        summary.put("failed", failed);
        summary.put("lastId", lastProcessedId);
        return summary;
    }

    /**
     * Backfills up to {@code batchSize} legacy records and returns the count of updated rows.
     *
     * @param requestInfo request metadata
     * @param tenantId    tenant identifier
     * @param batchSize   maximum number of rows to process
     * @param lastId      optional keyset cursor
     * @return number of rows updated
     */
    public int backfillBatch(RequestInfo requestInfo, String tenantId, int batchSize, String lastId) {
        return (int) backfillBatchSummary(requestInfo, tenantId, batchSize, lastId).get("processed");
    }
}
