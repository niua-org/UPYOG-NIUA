package org.upyog.family.domain.validator;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.upyog.family.domain.service.config.FamilyConfigurationService;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.LeaveFamilyRequest;

/**
 * Specialized validator validating business rules for a member leaving an existing Family Unit in UPYOG.
 *
 * <p>Ensures that the Head of Family cannot leave without designating a successor HoF unless the family unit is dissolving.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Slf4j
public class LeaveFamilyValidator {

    private final UserClient userClient;
    private final FamilyConfigurationService familyConfigurationService;

    /**
     * Constructs a LeaveFamilyValidator with the required UserClient and FamilyConfigurationService dependencies.
     *
     * @param userClient client for user profile lookups and identity verification
     * @param familyConfigurationService service validating state family configuration policy
     */
    @Autowired
    public LeaveFamilyValidator(UserClient userClient,
                                @Autowired(required = false) FamilyConfigurationService familyConfigurationService) {
        this.userClient = userClient;
        this.familyConfigurationService = familyConfigurationService;
    }

    /**
     * Backward-compatible constructor without dynamic family configuration.
     *
     * @param userClient client for user profile lookups and identity verification
     */
    public LeaveFamilyValidator(UserClient userClient) {
        this(userClient, null);
    }

    /**
     * Validates a member departure from a Family Unit in UPYOG.
     * Ensures target member exists and is active, validates exit reason,
     * and prevents a sole Head of Family from leaving without first transferring leadership.
     *
     * @param request leave family request containing member UUID and exit reason
     * @param existingFamily existing Family aggregate
     * @throws CustomException if member is not found or is the solitary HoF
     */
    public void validate(LeaveFamilyRequest request, Family existingFamily) {
        log.info("[UPYOG-LEAVE-FAMILY-VALIDATOR] Validating leave request: member={}, familyId={}",
                request.getMemberUserUuid(), request.getFamilyId());

        // Ensure caller is identity-verified in user registry database
        userClient.validateCallerIsVerified(request.getRequestInfo());

        // Validate state family configuration policy
        if (familyConfigurationService != null) {
            familyConfigurationService.validateUpyogNativeFamily(request.getRequestInfo(), request.getTenantId());
        }

        if (existingFamily == null) {
            throw new CustomException(FamilyConstants.ERROR_FAMILY_NOT_FOUND,
                    "Family with ID " + request.getFamilyId() + " not found.");
        }

        if (StringUtils.isBlank(request.getMemberUserUuid())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "Member userUuid is mandatory for leaving family.");
        }

        if (request.getExitReason() == null) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "Exit reason (MARRIAGE, DEMISE, RELOCATION, OTHER) is mandatory.");
        }

        requireCallerIsSelfOrHead(request, existingFamily);

        ActiveMemberLookup lookup = findActiveMemberToLeave(existingFamily, request.getMemberUserUuid());
        if (lookup.member() == null) {
            throw new CustomException(FamilyConstants.ERROR_MEMBER_NOT_FOUND,
                    "Member " + request.getMemberUserUuid() + " is not an active member of family " + existingFamily.getFamilyId());
        }

        rejectHeadLeavingWithRemainingMembers(lookup.member(), request, existingFamily, lookup.activeCount());

        log.info("[UPYOG-LEAVE-FAMILY-VALIDATOR] Successfully validated leave request for member: {}", request.getMemberUserUuid());
    }

    private void requireCallerIsSelfOrHead(LeaveFamilyRequest request, Family existingFamily) {
        if (request.getRequestInfo() == null || request.getRequestInfo().getUserInfo() == null) {
            return;
        }
        String callerUuid = request.getRequestInfo().getUserInfo().getUuid();
        if (StringUtils.isBlank(callerUuid) || FamilyConstants.SYSTEM_USER.equalsIgnoreCase(callerUuid)) {
            return;
        }
        boolean isSelf = callerUuid.equals(request.getMemberUserUuid());
        boolean isHof = callerUuid.equals(existingFamily.getHeadUserUuid());
        if (!isSelf && !isHof) {
            throw new CustomException(FamilyConstants.ERROR_UNAUTHORIZED_ACCESS,
                    "Only the member themselves or the Head of Family is authorized to leave/exit the family unit.");
        }
    }

    private ActiveMemberLookup findActiveMemberToLeave(Family existingFamily, String memberUserUuid) {
        int activeMembersCount = 0;
        FamilyMember memberToLeave = null;
        if (existingFamily.getMembers() == null) {
            return new ActiveMemberLookup(null, 0);
        }
        for (FamilyMember member : existingFamily.getMembers()) {
            if (!Boolean.TRUE.equals(member.getActive())) {
                continue;
            }
            activeMembersCount++;
            if (memberUserUuid.equals(member.getUserUuid())) {
                memberToLeave = member;
            }
        }
        return new ActiveMemberLookup(memberToLeave, activeMembersCount);
    }

    private record ActiveMemberLookup(FamilyMember member, int activeCount) {
    }

    private void rejectHeadLeavingWithRemainingMembers(FamilyMember memberToLeave, LeaveFamilyRequest request,
                                                       Family existingFamily, int activeMembersCount) {
        boolean leavingHead = Boolean.TRUE.equals(memberToLeave.getIsHead())
                || request.getMemberUserUuid().equals(existingFamily.getHeadUserUuid());
        if (leavingHead && activeMembersCount > 1) {
            throw new CustomException(FamilyConstants.ERROR_HEAD_CANNOT_LEAVE,
                    "Head of Family cannot leave the family without first transferring the HoF role to another active member.");
        }
    }
}
