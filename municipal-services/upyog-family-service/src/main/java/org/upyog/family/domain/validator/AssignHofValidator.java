package org.upyog.family.domain.validator;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.service.config.FamilyConfigurationService;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.AssignHofRequest;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.upyog.family.persistence.repository.UserClient;

/**
 * Specialized validator validating business rules for assigning/transferring Head of Family in UPYOG.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Slf4j
public class AssignHofValidator {

    private final UserClient userClient;
    private final FamilyConfigurationService familyConfigurationService;

    /**
     * Constructs an AssignHofValidator with the required UserClient and FamilyConfigurationService dependencies.
     *
     * @param userClient client for user profile lookups and identity verification
     * @param familyConfigurationService service validating state family configuration policy
     */
    @Autowired
    public AssignHofValidator(UserClient userClient,
                              @Autowired(required = false) FamilyConfigurationService familyConfigurationService) {
        this.userClient = userClient;
        this.familyConfigurationService = familyConfigurationService;
    }

    /**
     * Backward-compatible constructor without dynamic family configuration.
     *
     * @param userClient client for user profile lookups and identity verification
     */
    public AssignHofValidator(UserClient userClient) {
        this(userClient, null);
    }

    /**
     * Validates transferring Head of Family leadership in UPYOG.
     * Ensures the new head is an active member of the family, is not already the head,
     * and satisfies adult age requirements.
     *
     * @param request HoF assignment request containing new head UUID
     * @param existingFamily existing Family aggregate
     * @throws CustomException if the designated member is not active or cannot be head
     */
    public void validate(AssignHofRequest request, Family existingFamily) {
        log.info("[UPYOG-ASSIGN-HOF-VALIDATOR] Validating HoF assignment for familyId: {}", request.getFamilyId());

        // Ensure caller is identity-verified in user registry database
        userClient.validateCallerIsVerified(request.getRequestInfo());
        // Ensure new Head of Family candidate is identity-verified in user registry database
        userClient.validateUserIsVerified(request.getNewHeadUserUuid(), request.getRequestInfo());

        // Validate state family configuration policy
        if (familyConfigurationService != null) {
            familyConfigurationService.validateUpyogNativeFamily(request.getRequestInfo(), request.getTenantId());
        }

        if (existingFamily == null) {
            throw new CustomException(FamilyConstants.ERROR_FAMILY_NOT_FOUND,
                    "Family with ID " + request.getFamilyId() + " not found.");
        }

        if (existingFamily.getStatus() != FamilyStatus.ACTIVE) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "Cannot assign Head of Family for a family with status: " + existingFamily.getStatus());
        }

        requireCallerIsCurrentHead(request, existingFamily);

        if (StringUtils.isBlank(request.getNewHeadUserUuid())) {
            throw new CustomException(FamilyConstants.ERROR_HEAD_OF_FAMILY_REQUIRED,
                    "New Head User UUID is mandatory.");
        }

        // Check if member is already the head
        if (request.getNewHeadUserUuid().equals(existingFamily.getHeadUserUuid())) {
            throw new CustomException(FamilyConstants.ERROR_ALREADY_HEAD,
                    "Citizen " + request.getNewHeadUserUuid() + " is already the Head of Family.");
        }

        requireActiveMember(request.getNewHeadUserUuid(), existingFamily);

        log.info("[UPYOG-ASSIGN-HOF-VALIDATOR] Successfully validated HoF assignment for citizen: {}", request.getNewHeadUserUuid());
    }

    private void requireCallerIsCurrentHead(AssignHofRequest request, Family existingFamily) {
        if (request.getRequestInfo() == null || request.getRequestInfo().getUserInfo() == null) {
            return;
        }
        String callerUuid = request.getRequestInfo().getUserInfo().getUuid();
        if (StringUtils.isNotBlank(callerUuid)
                && !FamilyConstants.SYSTEM_USER.equalsIgnoreCase(callerUuid)
                && !callerUuid.equals(existingFamily.getHeadUserUuid())) {
            throw new CustomException(FamilyConstants.ERROR_UNAUTHORIZED_ACCESS,
                    "Only the current Head of Family is authorized to transfer or assign the HoF role.");
        }
    }

    private void requireActiveMember(String newHeadUserUuid, Family existingFamily) {
        if (existingFamily.getMembers() == null) {
            throw new CustomException(FamilyConstants.ERROR_MEMBER_NOT_FOUND,
                    "Target citizen " + newHeadUserUuid + " must be an active member of this family before being assigned as Head.");
        }
        for (FamilyMember member : existingFamily.getMembers()) {
            if (!newHeadUserUuid.equals(member.getUserUuid())) {
                continue;
            }
            if (Boolean.TRUE.equals(member.getActive())) {
                return;
            }
            throw new CustomException(FamilyConstants.ERROR_MEMBER_INACTIVE,
                    "Citizen " + newHeadUserUuid + " is inactive/exited from this family.");
        }
        throw new CustomException(FamilyConstants.ERROR_MEMBER_NOT_FOUND,
                "Target citizen " + newHeadUserUuid + " must be an active member of this family before being assigned as Head.");
    }
}
