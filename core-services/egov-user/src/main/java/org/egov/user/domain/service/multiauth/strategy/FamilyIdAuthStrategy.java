package org.egov.user.domain.service.multiauth.strategy;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.Role;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserSearchCriteria;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.UserService;
import org.egov.user.persistence.repository.OtpRepository;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.web.contract.Otp;
import org.egov.user.web.contract.OtpValidateRequest;
import org.egov.user.web.contract.multiauth.AuthType;
import org.egov.user.web.contract.multiauth.LoginV2Request;
import org.egov.common.contract.request.RequestInfo;
import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.service.utils.EncryptionDecryptionUtil;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.util.MaskUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Authentication strategy for Family ID and member OTP resolution.
 *
 * <p>Validates the member's OTP under the given family unit, resolves the associated
 * individual citizen profile, or provisions a new lightweight citizen account.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Slf4j
public class FamilyIdAuthStrategy implements MultiAuthStrategy {

    private final UserService userService;
    private final UserRepository userRepository;
    private final OtpRepository otpRepository;
    private final EncryptionDecryptionUtil encryptionDecryptionUtil;
    private final UserConfiguration userConfiguration;
    private final Map<String, Integer> invalidOtpAttempts = new ConcurrentHashMap<>();

    /**
     * Primary constructor injecting repositories, utilities, and configuration.
     *
     * @param userService              user domain service for provisioning
     * @param userRepository           user repository for persistence lookups
     * @param otpRepository            OTP repository for OTP validation
     * @param encryptionDecryptionUtil utility for encrypted criteria and decryption
     * @param userConfiguration        application configuration properties
     */
    @Autowired
    public FamilyIdAuthStrategy(UserService userService,
                                UserRepository userRepository,
                                OtpRepository otpRepository,
                                EncryptionDecryptionUtil encryptionDecryptionUtil,
                                @Autowired(required = false) UserConfiguration userConfiguration) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.otpRepository = otpRepository;
        this.encryptionDecryptionUtil = encryptionDecryptionUtil;
        this.userConfiguration = userConfiguration;
    }

    /**
     * Minimal constructor for legacy unit tests.
     *
     * @param userService              user domain service for provisioning
     * @param userRepository           user repository for persistence lookups
     * @param otpRepository            OTP repository for OTP validation
     * @param encryptionDecryptionUtil utility for encrypted criteria and decryption
     */
    public FamilyIdAuthStrategy(UserService userService,
                                UserRepository userRepository,
                                OtpRepository otpRepository,
                                EncryptionDecryptionUtil encryptionDecryptionUtil) {
        this(userService, userRepository, otpRepository, encryptionDecryptionUtil, null);
    }

    private boolean isFixedOTPEnabled() {
        return userConfiguration != null && Boolean.TRUE.equals(userConfiguration.getCitizenLoginPasswordOtpFixedEnabled());
    }

    private String getFixedOTPPassword() {
        if (userConfiguration == null || StringUtils.isBlank(userConfiguration.getCitizenLoginPasswordOtpFixedValue())) {
            throw new CustomException(UserConstants.ERROR_FIXED_OTP_NOT_CONFIGURED, UserConstants.MSG_FIXED_OTP_NOT_CONFIGURED);
        }
        return userConfiguration.getCitizenLoginPasswordOtpFixedValue();
    }

    private boolean isRoleStateLevel() {
        return userConfiguration == null || Boolean.TRUE.equals(userConfiguration.getRolesStateLevelEnabled());
    }

    private int getMaxOtpAttempts() {
        return (userConfiguration != null && userConfiguration.getOtpMaxInvalidAttempts() != null)
                ? userConfiguration.getOtpMaxInvalidAttempts()
                : 3;
    }

    /**
     * Checks if this strategy supports the given authentication channel type.
     *
     * @param authType the authentication channel type
     * @return true if authType is FAMILY_ID, false otherwise
     */
    @Override
    public boolean supports(AuthType authType) {
        return AuthType.FAMILY_ID.equals(authType);
    }

    /**
     * Determines whether this strategy can handle the incoming login request based on presence of familyId.
     *
     * @param request the login request payload
     * @return true if request contains familyId
     */
    @Override
    public boolean canHandle(LoginV2Request request) {
        return request != null && StringUtils.isNotBlank(request.getFamilyId());
    }

    /**
     * Authenticates the citizen via family member OTP, resolves or auto-provisions profile,
     * triggers JIT family membership mapping, and strictly blocks inactive user accounts.
     *
     * @param request the login request payload
     * @return result containing authenticated domain user or list of candidates
     * @throws CustomException if validation fails or account is inactive
     */
    @Override
    public AuthenticatedUserResult authenticateAndResolveUser(LoginV2Request request) {
        String familyId = request.getFamilyId();
        validateFamilyLoginRequest(familyId, request.getOtp());
        String effectiveIdentifier = resolveEffectiveIdentifier(request, familyId);
        log.info("[FAMILY-AUTH-STRATEGY] Initiating family login: familyId={}, mobile={}, aadhaar={}, effectiveIdentifier={}, tenant={}",
                familyId, MaskUtils.maskMobile(request.getMobileNumber()), MaskUtils.maskAadhaar(request.getAadhaarNumber()),
                MaskUtils.maskIdentifier(effectiveIdentifier), request.getTenantId());

        validateOtp(effectiveIdentifier, request.getOtp(), request.getTenantId(), request);
        String stateTenant = resolveStateTenant(request.getTenantId());
        List<User> matchedUsers = resolveMatchedFamilyUsers(request, familyId, stateTenant);

        if (StringUtils.isNotBlank(request.getSelectedUserUuid())) {
            return resolveSelectedFamilyUser(request, matchedUsers, effectiveIdentifier);
        }
        if (!CollectionUtils.isEmpty(matchedUsers) && matchedUsers.size() > 1) {
            return buildMultipleFamilyUsersResult(matchedUsers, familyId, effectiveIdentifier);
        }
        if (!CollectionUtils.isEmpty(matchedUsers) && matchedUsers.size() == 1) {
            return buildSingleFamilyUserResult(request, matchedUsers.get(0), familyId);
        }
        return provisionNewFamilyCitizen(request, effectiveIdentifier, stateTenant, request.getMobileNumber());
    }

    private void validateFamilyLoginRequest(String familyId, String otp) {
        if (StringUtils.isBlank(familyId)) {
            log.error("[FAMILY-AUTH-STRATEGY] Validation failed: familyId is blank");
            throw new CustomException(UserConstants.ERROR_INVALID_FAMILY_ID, UserConstants.MSG_FAMILY_ID_REQUIRED);
        }
        if (StringUtils.isBlank(otp)) {
            log.error("[FAMILY-AUTH-STRATEGY] Validation failed: OTP is blank for family: {}", familyId);
            throw new CustomException(UserConstants.ERROR_INVALID_OTP, UserConstants.MSG_LOGIN_OTP_REQUIRED);
        }
    }

    private String resolveEffectiveIdentifier(LoginV2Request request, String familyId) {
        if (StringUtils.isNotBlank(request.getMobileNumber())) {
            return request.getMobileNumber();
        }
        if (StringUtils.isNotBlank(request.getAadhaarNumber())) {
            return request.getAadhaarNumber();
        }
        return familyId;
    }

    private List<User> resolveMatchedFamilyUsers(LoginV2Request request, String familyId, String stateTenant) {
        List<User> matchedUsers = Collections.emptyList();
        if (StringUtils.isNotBlank(request.getMobileNumber())) {
            matchedUsers = findUsersByMobile(request.getMobileNumber(), stateTenant, request.getRequestInfo());
        }
        if (CollectionUtils.isEmpty(matchedUsers) && StringUtils.isNotBlank(familyId)) {
            matchedUsers = findUsersByUserName(familyId, stateTenant, request.getRequestInfo());
        }
        return matchedUsers;
    }

    private AuthenticatedUserResult resolveSelectedFamilyUser(LoginV2Request request, List<User> matchedUsers,
                                                              String effectiveIdentifier) {
        log.info("[FAMILY-AUTH-STRATEGY] Resolving selected user UUID: {} for effective identifier: {}",
                request.getSelectedUserUuid(), MaskUtils.maskIdentifier(effectiveIdentifier));
        User selectedUser = matchedUsers.stream()
                .filter(u -> request.getSelectedUserUuid().equals(u.getUuid()))
                .findFirst()
                .orElse(null);
        if (selectedUser == null) {
            log.error("[FAMILY-AUTH-STRATEGY] Selected citizen profile not found or does not belong to verified identifier: {}",
                    request.getSelectedUserUuid());
            throw new CustomException(UserConstants.ERROR_USER_NOT_FOUND, UserConstants.MSG_SELECTED_USER_NOT_FOUND);
        }
        ensureFamilyUserActive(selectedUser);
        applyFamilyLoginToUser(selectedUser, request);
        return familyUserResult(selectedUser, false);
    }

    private AuthenticatedUserResult buildMultipleFamilyUsersResult(List<User> matchedUsers, String familyId,
                                                                   String effectiveIdentifier) {
        boolean allInactive = matchedUsers.stream().allMatch(u -> Boolean.FALSE.equals(u.getActive()));
        if (allInactive) {
            log.error("[FAMILY-AUTH-STRATEGY] All matching citizen accounts for familyId {} are inactive", familyId);
            throw new CustomException(UserConstants.ERROR_ACCOUNT_INACTIVE, UserConstants.MSG_ACCOUNT_INACTIVE);
        }
        log.info("[FAMILY-AUTH-STRATEGY] Found {} citizen profiles linked to effective identifier: {}. Returning list for selection.",
                matchedUsers.size(), MaskUtils.maskIdentifier(effectiveIdentifier));
        return AuthenticatedUserResult.builder()
                .multipleUsersFound(true)
                .matchedUsers(matchedUsers)
                .authType(AuthType.FAMILY_ID)
                .build();
    }

    private AuthenticatedUserResult buildSingleFamilyUserResult(LoginV2Request request, User user, String familyId) {
        ensureFamilyUserActive(user);
        log.info("[FAMILY-AUTH-STRATEGY] Matched single citizen ID: {}, UUID: {} for familyId: {}",
                user.getId(), user.getUuid(), familyId);
        applyFamilyLoginToUser(user, request);
        return familyUserResult(user, false);
    }

    private AuthenticatedUserResult provisionNewFamilyCitizen(LoginV2Request request, String effectiveIdentifier,
                                                                String stateTenant, String mobileNumber) {
        log.info("[FAMILY-AUTH-STRATEGY] Citizen account not found for identifier: {}. Auto-provisioning citizen profile.",
                MaskUtils.maskIdentifier(effectiveIdentifier));
        String defaultName;
        if (StringUtils.isNotBlank(mobileNumber)) {
            defaultName = "Family Member";
        } else if (StringUtils.isNotBlank(request.getAadhaarNumber())) {
            defaultName = "Aadhaar Citizen";
        } else {
            defaultName = "Family Citizen";
        }
        String name = StringUtils.isNotBlank(request.getName()) ? request.getName().trim() : defaultName;
        boolean hasAadhaar = StringUtils.isNotBlank(request.getAadhaarNumber());

        User newUser = User.builder()
                .username(effectiveIdentifier)
                .name(name)
                .mobileNumber(StringUtils.isNotBlank(mobileNumber) ? mobileNumber : null)
                .aadhaarNumber(hasAadhaar ? request.getAadhaarNumber() : null)
                .isIdentityVerified(hasAadhaar)
                .identityVerifiedDate(hasAadhaar ? new Date() : null)
                .identityVerifiedSource(hasAadhaar ? UserConstants.IDENTITY_SOURCE_FAMILY_ID : null)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .active(true)
                .lastLoginMethod(AuthType.FAMILY_ID.name())
                .roles(Collections.singleton(Role.getCitizenRole()))
                .otpValidationMandatory(false)
                .build();

        User createdUser = userService.createUser(newUser, request.getRequestInfo());
        log.info("[FAMILY-AUTH-STRATEGY] Successfully provisioned new family citizen ID: {}, UUID: {}",
                createdUser.getId(), createdUser.getUuid());
        if (!Boolean.TRUE.equals(createdUser.getActive())) {
            log.error("[FAMILY-AUTH-STRATEGY] Existing family citizen account ID {} is inactive", createdUser.getId());
            throw new CustomException(UserConstants.ERROR_ACCOUNT_INACTIVE, UserConstants.MSG_ACCOUNT_INACTIVE);
        }
        return familyUserResult(createdUser, true);
    }

    private void ensureFamilyUserActive(User user) {
        if (Boolean.FALSE.equals(user.getActive())) {
            log.error("[FAMILY-AUTH-STRATEGY] Citizen profile {} is inactive", user.getUuid());
            throw new CustomException(UserConstants.ERROR_ACCOUNT_INACTIVE, UserConstants.MSG_ACCOUNT_INACTIVE);
        }
    }

    private void applyFamilyLoginToUser(User user, LoginV2Request request) {
        user.setLastLoginMethod(AuthType.FAMILY_ID.name());
        if (StringUtils.isBlank(request.getAadhaarNumber()) || Boolean.TRUE.equals(user.getIsIdentityVerified())) {
            return;
        }
        user.setIsIdentityVerified(true);
        user.setIdentityVerifiedDate(new Date());
        user.setIdentityVerifiedSource(UserConstants.IDENTITY_SOURCE_FAMILY_ID);
        if (StringUtils.isBlank(user.getAadhaarNumber())) {
            user.setAadhaarNumber(request.getAadhaarNumber());
        }
        try {
            userRepository.update(user, user, user.getId(), user.getUuid());
        } catch (Exception e) {
            log.warn("[FAMILY-AUTH-STRATEGY] Could not persist updated verification fields for user {}: {}",
                    user.getId(), e.getMessage());
        }
    }

    private AuthenticatedUserResult familyUserResult(User user, boolean isNewUser) {
        return AuthenticatedUserResult.builder()
                .user(user)
                .isNewUser(isNewUser)
                .authType(AuthType.FAMILY_ID)
                .build();
    }

    /**
     * Validates OTP for the specified identity (mobile number or family ID) against egov-otp service or configured fixed test OTP.
     *
     * @param identity the member's 10-digit mobile number or family ID
     * @param otp      entered OTP string
     * @param tenantId tenant identifier
     * @param request  authentication request containing RequestInfo
     * @throws CustomException if OTP verification is rejected
     */
    private void validateOtp(String identity, String otp, String tenantId, LoginV2Request request) {
        log.debug("[FAMILY-AUTH-STRATEGY] Validating OTP for identity: {}", MaskUtils.maskIdentifier(identity));
        ensureIdentityOtpAttemptsNotExceeded(identity);
        if (tryFixedFamilyOtp(identity, otp)) {
            return;
        }
        if (!validateOtpWithRepository(identity, otp, tenantId, request)) {
            recordInvalidFamilyOtpAttempt(identity);
            log.error("[FAMILY-AUTH-STRATEGY] OTP verification rejected by egov-otp for identity: {}",
                    MaskUtils.maskIdentifier(identity));
            throw new CustomException(UserConstants.ERROR_INVALID_OTP,
                    "Invalid or expired OTP for family identity: " + MaskUtils.maskIdentifier(identity));
        }
        clearInvalidFamilyOtpAttempts(identity);
        log.info("[FAMILY-AUTH-STRATEGY] OTP verified successfully for family identity: {}", MaskUtils.maskIdentifier(identity));
    }

    private void ensureIdentityOtpAttemptsNotExceeded(String identity) {
        if (StringUtils.isBlank(identity)) {
            return;
        }
        int currentAttempts = invalidOtpAttempts.getOrDefault(identity, 0);
        if (currentAttempts >= getMaxOtpAttempts()) {
            log.error("[FAMILY-AUTH-STRATEGY] Locked: identity {} has exceeded maximum allowed OTP attempts ({})",
                    MaskUtils.maskIdentifier(identity), getMaxOtpAttempts());
            throw new CustomException(UserConstants.ERROR_MAX_OTP_ATTEMPTS_EXCEEDED, UserConstants.MSG_MAX_OTP_ATTEMPTS_EXCEEDED);
        }
    }

    private boolean tryFixedFamilyOtp(String identity, String otp) {
        if (!isFixedOTPEnabled() || StringUtils.isBlank(getFixedOTPPassword()) || !getFixedOTPPassword().equals(otp)) {
            return false;
        }
        log.info("[FAMILY-AUTH-STRATEGY] Fixed OTP matched for family identity: {}", MaskUtils.maskIdentifier(identity));
        clearInvalidFamilyOtpAttempts(identity);
        return true;
    }

    private boolean validateOtpWithRepository(String identity, String otp, String tenantId, LoginV2Request request) {
        Otp otpContract = Otp.builder().otp(otp).identity(identity).tenantId(tenantId).build();
        OtpValidateRequest otpValidateRequest = OtpValidateRequest.builder()
                .requestInfo(request.getRequestInfo())
                .otp(otpContract)
                .build();
        return otpRepository.validateOtp(otpValidateRequest);
    }

    private void recordInvalidFamilyOtpAttempt(String identity) {
        if (StringUtils.isBlank(identity)) {
            return;
        }
        int attempts = invalidOtpAttempts.compute(identity, (k, v) -> (v == null ? 1 : v + 1));
        if (attempts >= getMaxOtpAttempts()) {
            log.error("[FAMILY-AUTH-STRATEGY] Identity {} reached max invalid OTP attempts ({}). Lockout triggered.",
                    MaskUtils.maskIdentifier(identity), getMaxOtpAttempts());
            throw new CustomException(UserConstants.ERROR_MAX_OTP_ATTEMPTS_EXCEEDED, UserConstants.MSG_MAX_OTP_ATTEMPTS_EXCEEDED);
        }
    }

    private void clearInvalidFamilyOtpAttempts(String identity) {
        if (StringUtils.isNotBlank(identity)) {
            invalidOtpAttempts.remove(identity);
        }
    }

    /**
     * Resolves all citizen users matching a member mobile number (searching encrypted mobile and username columns).
     *
     * @param mobileNumber the 10-digit member mobile number
     * @param stateTenant  the state-level tenant identifier
     * @param requestInfo  UPYOG request context for decryption
     * @return list of decrypted domain {@link User} profiles matching the mobile number
     */
    private List<User> findUsersByMobile(String mobileNumber, String stateTenant, RequestInfo requestInfo) {
        Map<String, User> userMap = new LinkedHashMap<>();
        mergeFamilyUsersByCriteria(userMap, UserSearchCriteria.builder()
                .mobileNumber(mobileNumber)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build(), "mobile");
        mergeFamilyUsersByCriteria(userMap, UserSearchCriteria.builder()
                .userName(mobileNumber)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build(), "userName");
        List<User> result = new ArrayList<>();
        for (User u : userMap.values()) {
            result.add(decryptFamilyUser(u, requestInfo));
        }
        return result;
    }

    private void mergeFamilyUsersByCriteria(Map<String, User> userMap, UserSearchCriteria criteria, String queryLabel) {
        try {
            UserSearchCriteria encCriteria = encryptionDecryptionUtil.encryptObject(
                    criteria, UserConstants.USER_ENCRYPTION_KEY, UserSearchCriteria.class);
            List<User> users = userRepository.findAll(encCriteria != null ? encCriteria : criteria);
            if (CollectionUtils.isEmpty(users)) {
                return;
            }
            for (User u : users) {
                if (u.getUuid() != null) {
                    userMap.put(u.getUuid(), u);
                }
            }
        } catch (Exception e) {
            log.warn("[FAMILY-AUTH-STRATEGY] Error querying member by {}: {}", queryLabel, e.getMessage());
        }
    }

    private User decryptFamilyUser(User u, RequestInfo requestInfo) {
        try {
            User decrypted = encryptionDecryptionUtil.decryptObject(u, UserConstants.USER_ENCRYPTION_KEY, User.class, requestInfo);
            return decrypted != null ? decrypted : u;
        } catch (Exception e) {
            log.warn("[FAMILY-AUTH-STRATEGY] Failed to decrypt citizen record UUID: {}", u.getUuid());
            return u;
        }
    }

    /**
     * Resolves citizen profiles matching a username (such as the State Family ID).
     *
     * @param userName    the username or family ID string
     * @param stateTenant the state-level tenant identifier
     * @param requestInfo UPYOG request context for decryption
     * @return list of decrypted domain {@link User} profiles matching the username
     */
    private List<User> findUsersByUserName(String userName, String stateTenant, RequestInfo requestInfo) {
        if (StringUtils.isBlank(userName)) {
            return Collections.emptyList();
        }
        UserSearchCriteria userCriteria = UserSearchCriteria.builder()
                .userName(userName)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build();
        try {
            UserSearchCriteria encCriteria = encryptionDecryptionUtil.encryptObject(userCriteria, UserConstants.USER_ENCRYPTION_KEY, UserSearchCriteria.class);
            List<User> usersByUserName = userRepository.findAll(encCriteria != null ? encCriteria : userCriteria);
            if (CollectionUtils.isEmpty(usersByUserName)) {
                return Collections.emptyList();
            }
            List<User> result = new ArrayList<>();
            for (User u : usersByUserName) {
                try {
                    User decrypted = encryptionDecryptionUtil.decryptObject(u, UserConstants.USER_ENCRYPTION_KEY, User.class, requestInfo);
                    result.add(decrypted != null ? decrypted : u);
                } catch (Exception e) {
                    log.warn("[FAMILY-AUTH-STRATEGY] Failed to decrypt citizen record UUID: {}", u.getUuid());
                    result.add(u);
                }
            }
            return result;
        } catch (Exception e) {
            log.warn("[FAMILY-AUTH-STRATEGY] Error querying citizen by userName: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Resolves the state-level tenant ID when state-level roles are enabled.
     *
     * @param tenantId city or state tenant ID
     * @return state-level tenant identifier
     */
    private String resolveStateTenant(String tenantId) {
        if (isRoleStateLevel() && StringUtils.isNotBlank(tenantId) && tenantId.contains(".")) {
            return tenantId.split("\\.")[0];
        }
        return tenantId;
    }
}
