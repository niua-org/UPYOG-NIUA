package org.egov.ewst.service;

import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.ewst.models.Address;
import org.egov.ewst.models.Applicant;
import org.egov.ewst.models.user.User;
import org.egov.ewst.repository.EwasteBackfillRepository;
import org.egov.ewst.user.mapper.UserAddressMapper;
import org.egov.ewst.user.model.AddressV2;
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

    public EwasteBackfillService(EwasteBackfillRepository backfillRepository,
                                 UserIdentityResolutionService userIdentityResolutionService,
                                 UserAddressMapper userAddressMapper) {
        this.backfillRepository = backfillRepository;
        this.userIdentityResolutionService = userIdentityResolutionService;
        this.userAddressMapper = userAddressMapper;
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
     * Backfills up to {@code batchSize} legacy records for {@code tenantId} starting after {@code lastId}.
     *
     * @param requestInfo request metadata
     * @param tenantId    tenant identifier
     * @param batchSize   maximum number of rows to process
     * @param lastId      optional keyset cursor
     * @return number of rows updated
     */
    public int backfillBatch(RequestInfo requestInfo, String tenantId, int batchSize, String lastId) {
        List<Map<String, Object>> rows = backfillRepository.findLegacyBatch(tenantId, lastId, batchSize);
        int updated = 0;
        for (Map<String, Object> row : rows) {
            String id = (String) row.get("id");
            try {
                Applicant applicant = Applicant.builder()
                        .applicantName((String) row.get("applicantname"))
                        .mobileNumber((String) row.get("mobilenumber"))
                        .emailId((String) row.get("emailid"))
                        .build();
                Address addr = Address.builder()
                        .buildingName((String) row.get("buildingname"))
                        .street((String) row.get("street"))
                        .addressLine1((String) row.get("addressline1"))
                        .addressLine2((String) row.get("addressline2"))
                        .landmark((String) row.get("landmark"))
                        .city((String) row.get("city"))
                        .pincode((String) row.get("pincode"))
                        .build();
                User userInput = userAddressMapper.toUserInput(applicant);
                AddressV2 addrInput = userAddressMapper.toAddressV2Input(addr, tenantId);
                String userUuid = userIdentityResolutionService.resolveOrCreateUserUuid(
                        requestInfo, null, userInput, addrInput, tenantId, true);
                Long addressId = null;
                try {
                    addressId = userIdentityResolutionService.resolveOrCreateAddressId(
                            requestInfo, null, userUuid, addrInput, tenantId, true);
                } catch (Exception addrEx) {
                    log.warn("Backfill address resolution skipped for ewId={}: {}", id, addrEx.getMessage());
                }
                backfillRepository.updateUserAndAddressRef(userUuid, addressId, id);
                updated++;
            } catch (Exception ex) {
                log.warn("Backfill failed for ewId={}: {}", id, ex.getMessage());
            }
        }
        return updated;
    }
}
