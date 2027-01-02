package org.egov.user.domain.service.multiauth.strategy;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.Role;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserSearchCriteria;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.UserService;
import org.egov.user.domain.service.utils.EncryptionDecryptionUtil;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.persistence.repository.OtpRepository;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.util.MaskUtils;
import org.egov.user.web.contract.Otp;
import org.egov.user.web.contract.OtpValidateRequest;
import org.egov.user.web.contract.multiauth.AuthType;
import org.egov.user.web.contract.multiauth.LoginV2Request;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.egov.user.config.UserConfiguration;

/**
 * Authentication strategy for standard mobile number and OTP verification.
 *
 * <p>Validates OTP against egov-otp service (or configured fixed OTP for testing),
 * resolves existing citizen accounts (supporting multiple profiles sharing a mobile number),
 * or auto-creates a lightweight citizen profile.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Slf4j
public class MobileAuthStrategy implements MultiAuthStrategy {

    private final UserService userService;
    private final UserRepository userRepository;
    private final OtpRepository otpRepository;
    private final EncryptionDecryptionUtil encryptionDecryptionUtil;

    private final UserConfiguration userConfiguration;
    private final Map<String, Integer> invalidOtpAttempts = new ConcurrentHashMap<>();

    /**
     * Primary constructor injecting repositories, encryption utility, and configuration.
     *
     * @param userService              user domain service for provisioning
     * @param userRepository           user repository for persistence lookups
     * @param otpRepository            OTP repository for OTP validation
     * @param encryptionDecryptionUtil utility for encrypted criteria and decryption
     * @param userConfiguration        application configuration properties
     */
    @Autowired
    public MobileAuthStrategy(UserService userService,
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
     * Constructor for unit tests without configuration properties.
     *
     * @param userService              user domain service for provisioning
     * @param userRepository           user repository for persistence lookups
     * @param otpRepository            OTP repository for OTP validation
     * @param encryptionDecryptionUtil utility for encrypted criteria and decryption
     */
    public MobileAuthStrategy(UserService userService,
                              UserRepository userRepository,
                              OtpRepository otpRepository,
                              EncryptionDecryptionUtil encryptionDecryptionUtil) {
        this(userService, userRepository, otpRepository, encryptionDecryptionUtil, null);
    }

    private boolean isFixedOTPEnabled() {
        return userConfiguration != null && Boolean.TRUE.equals(userConfiguration.getCitizenLoginPasswordOtpFixedEnabled());
    }

    private boolean isMultiAccountSelectionEnabled() {
        return userConfiguration != null && Boolean.TRUE.equals(userConfiguration.getCitizenMultiAccountSelectionEnabled());
    }

    private User selectPrimaryCitizenUser(List<User> matchedUsers, String mobileNumber) {
        if (CollectionUtils.isEmpty(matchedUsers)) {
            return null;
        }
        log.info("[MOBILE-AUTH-STRATEGY] Selecting primary citizen user for mobile: {} from {} candidates",
                MaskUtils.maskMobile(mobileNumber), matchedUsers.size());

        // 1. Prioritize active user whose username matches the login mobile number
        for (User u : matchedUsers) {
            if (isUsernameMatchingMobile(u.getUsername(), mobileNumber) && !Boolean.FALSE.equals(u.getActive())) {
                log.info("[MOBILE-AUTH-STRATEGY] Selected primary citizen user with matching username: {} (UUID: {})",
                        MaskUtils.maskIdentifier(u.getUsername()), u.getUuid());
                return u;
            }
        }

        // 2. If user whose username matches mobile number exists but is inactive, enforce inactive error
        for (User u : matchedUsers) {
            if (isUsernameMatchingMobile(u.getUsername(), mobileNumber) && Boolean.FALSE.equals(u.getActive())) {
                log.error("[MOBILE-AUTH-STRATEGY] Primary citizen profile (username={}) for mobile {} is inactive",
                        MaskUtils.maskIdentifier(u.getUsername()), MaskUtils.maskMobile(mobileNumber));
                throw new CustomException(UserConstants.ERROR_ACCOUNT_INACTIVE, UserConstants.MSG_ACCOUNT_INACTIVE);
            }
        }

        // 3. Fallback: if no user has username == mobileNumber, pick the first active user
        for (User u : matchedUsers) {
            if (!Boolean.FALSE.equals(u.getActive())) {
                log.warn("[MOBILE-AUTH-STRATEGY] No candidate has username matching mobile {}. Falling back to active candidate: {} (UUID: {})",
                        MaskUtils.maskMobile(mobileNumber), MaskUtils.maskIdentifier(u.getUsername()), u.getUuid());
                return u;
            }
        }

        log.error("[MOBILE-AUTH-STRATEGY] All matching citizen accounts for mobile {} are inactive", MaskUtils.maskMobile(mobileNumber));
        throw new CustomException(UserConstants.ERROR_ACCOUNT_INACTIVE, UserConstants.MSG_ACCOUNT_INACTIVE);
    }

    private boolean isUsernameMatchingMobile(String username, String mobileNumber) {
        if (StringUtils.isBlank(username) || StringUtils.isBlank(mobileNumber)) {
            return false;
        }
        String uTrim = username.trim();
        String mTrim = mobileNumber.trim();
        if (uTrim.equalsIgnoreCase(mTrim)) {
            return true;
        }
        String stdMobile = extractStandard10DigitMobile(mTrim);
        String stdUser = extractStandard10DigitMobile(uTrim);
        return stdMobile != null && stdUser != null && stdMobile.equals(stdUser) && uTrim.matches("^[0-9+ ]+$");
    }

    private String extractStandard10DigitMobile(String input) {
        if (StringUtils.isBlank(input)) {
            return null;
        }
        String digits = input.replaceAll("[^0-9]", "");
        if (digits.length() == 10) {
            return digits;
        }
        if (digits.length() > 10 && (digits.startsWith("91") || digits.startsWith("0"))) {
            return digits.substring(digits.length() - 10);
        }
        return digits;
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
     * @return true if authType is MOBILE_NUMBER, false otherwise
     */
    @Override
    public boolean supports(AuthType authType) {
        return AuthType.MOBILE_NUMBER.equals(authType);
    }

    /**
     * Determines whether this strategy can handle the incoming login request based on presence of mobileNumber alone.
     *
     * @param request the login request payload
     * @return true if request has mobileNumber and no third-party identifiers (Aadhaar/Family)
     */
    @Override
    public boolean canHandle(LoginV2Request request) {
        return request != null
                && StringUtils.isNotBlank(request.getMobileNumber())
                && StringUtils.isBlank(request.getFamilyId())
                && StringUtils.isBlank(request.getAadhaarNumber())
                && StringUtils.isBlank(request.getTxnId())
                && StringUtils.isBlank(request.getReferenceId());
    }

    /**
     * Authenticates the citizen via mobile OTP, handles multi-account selection,
     * auto-provisions new profiles, and strictly blocks inactive user accounts.
     *
     * @param request the login request payload
     * @return result containing authenticated domain user or candidate list
     * @throws CustomException if validation fails or account is inactive
     */
    @Override
    public AuthenticatedUserResult authenticateAndResolveUser(LoginV2Request request) {
        String mobileNumber = request.getMobileNumber();
        validateMobileLoginRequest(mobileNumber, request.getOtp());
        log.info("[MOBILE-AUTH-STRATEGY] Processing login for mobile: {}, tenant: {}",
                MaskUtils.maskMobile(mobileNumber), request.getTenantId());

        validateOtp(mobileNumber, request.getOtp(), request.getTenantId(), request);
        String stateTenant = resolveStateTenant(request.getTenantId());
        log.debug("[MOBILE-AUTH-STRATEGY] Querying citizen profiles for mobile: {} in tenant: {}",
                MaskUtils.maskMobile(mobileNumber), stateTenant);
        List<User> matchedUsers = findUsersByMobile(mobileNumber, stateTenant, request.getRequestInfo());

        if (StringUtils.isNotBlank(request.getSelectedUserUuid())) {
            return resolveSelectedMobileUser(request, matchedUsers, mobileNumber);
        }
        if (!CollectionUtils.isEmpty(matchedUsers) && matchedUsers.size() > 1) {
            return resolveMultipleMobileUsers(matchedUsers, mobileNumber);
        }
        if (!CollectionUtils.isEmpty(matchedUsers) && matchedUsers.size() == 1) {
            return resolveSingleMobileUser(matchedUsers.get(0), mobileNumber);
        }
        return provisionNewMobileCitizen(request, mobileNumber, stateTenant);
    }

    private void validateMobileLoginRequest(String mobileNumber, String otp) {
        if (StringUtils.isBlank(mobileNumber)) {
            log.error("[MOBILE-AUTH-STRATEGY] Validation failed: mobileNumber is blank");
            throw new CustomException(UserConstants.ERROR_INVALID_MOBILE_NUMBER, UserConstants.MSG_MOBILE_AUTH_MOBILE_REQUIRED);
        }
        if (StringUtils.isBlank(otp)) {
            log.error("[MOBILE-AUTH-STRATEGY] Validation failed: OTP is blank for mobile: {}", MaskUtils.maskMobile(mobileNumber));
            throw new CustomException(UserConstants.ERROR_INVALID_OTP, UserConstants.MSG_LOGIN_OTP_REQUIRED);
        }
    }

    private AuthenticatedUserResult resolveSelectedMobileUser(LoginV2Request request, List<User> matchedUsers, String mobileNumber) {
        log.info("[MOBILE-AUTH-STRATEGY] Resolving selected user UUID: {} for mobile: {}",
                request.getSelectedUserUuid(), MaskUtils.maskMobile(mobileNumber));
        User selectedUser = matchedUsers.stream()
                .filter(u -> request.getSelectedUserUuid().equals(u.getUuid()))
                .findFirst()
                .orElse(null);
        if (selectedUser == null) {
            log.error("[MOBILE-AUTH-STRATEGY] Selected citizen profile not found or does not belong to verified mobile: {}",
                    request.getSelectedUserUuid());
            throw new CustomException(UserConstants.ERROR_USER_NOT_FOUND, UserConstants.MSG_SELECTED_USER_NOT_FOUND);
        }
        ensureMobileUserActive(selectedUser, mobileNumber);
        selectedUser.setLastLoginMethod(AuthType.MOBILE_NUMBER.name());
        return mobileUserResult(selectedUser, false);
    }

    private AuthenticatedUserResult resolveMultipleMobileUsers(List<User> matchedUsers, String mobileNumber) {
        boolean allInactive = matchedUsers.stream().allMatch(u -> !Boolean.TRUE.equals(u.getActive()));
        if (allInactive) {
            log.error("[MOBILE-AUTH-STRATEGY] All matching citizen accounts for mobile {} are inactive",
                    MaskUtils.maskMobile(mobileNumber));
            throw new CustomException(UserConstants.ERROR_ACCOUNT_INACTIVE, UserConstants.MSG_ACCOUNT_INACTIVE);
        }
        if (isMultiAccountSelectionEnabled()) {
            log.info("[MOBILE-AUTH-STRATEGY] Found {} citizen profiles linked to mobile: {}. Returning list for selection.",
                    matchedUsers.size(), MaskUtils.maskMobile(mobileNumber));
            return AuthenticatedUserResult.builder()
                    .multipleUsersFound(true)
                    .matchedUsers(matchedUsers)
                    .authType(AuthType.MOBILE_NUMBER)
                    .build();
        }
        log.info("[MOBILE-AUTH-STRATEGY] Found {} citizen profiles linked to mobile: {}. Multi-account selection disabled, returning single user.",
                matchedUsers.size(), MaskUtils.maskMobile(mobileNumber));
        User user = selectPrimaryCitizenUser(matchedUsers, mobileNumber);
        user.setLastLoginMethod(AuthType.MOBILE_NUMBER.name());
        return mobileUserResult(user, false);
    }

    private AuthenticatedUserResult resolveSingleMobileUser(User user, String mobileNumber) {
        ensureMobileUserActive(user, mobileNumber);
        log.info("[MOBILE-AUTH-STRATEGY] Matched single citizen ID: {}, UUID: {} for mobile: {}",
                user.getId(), user.getUuid(), MaskUtils.maskMobile(mobileNumber));
        user.setLastLoginMethod(AuthType.MOBILE_NUMBER.name());
        return mobileUserResult(user, false);
    }

    private void ensureMobileUserActive(User user, String mobileNumber) {
        if (!Boolean.TRUE.equals(user.getActive())) {
            log.error("[MOBILE-AUTH-STRATEGY] Citizen profile ID {} for mobile {} is inactive",
                    user.getId(), MaskUtils.maskMobile(mobileNumber));
            throw new CustomException(UserConstants.ERROR_ACCOUNT_INACTIVE, UserConstants.MSG_ACCOUNT_INACTIVE);
        }
    }

    private AuthenticatedUserResult provisionNewMobileCitizen(LoginV2Request request, String mobileNumber, String stateTenant) {
        log.info("[MOBILE-AUTH-STRATEGY] Citizen account not found for mobile: {}. Auto-provisioning lightweight profile.",
                MaskUtils.maskMobile(mobileNumber));
        String name = StringUtils.isNotBlank(request.getName()) ? request.getName().trim() : "Citizen";
        String uniqueUsername = !userRepository.isUserPresent(mobileNumber, stateTenant, UserType.CITIZEN)
                ? mobileNumber
                : mobileNumber + "_" + UUID.randomUUID().toString().substring(0, 8);
        User newUser = User.builder()
                .username(uniqueUsername)
                .name(name)
                .mobileNumber(mobileNumber)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .active(true)
                .lastLoginMethod(AuthType.MOBILE_NUMBER.name())
                .roles(Collections.singleton(Role.getCitizenRole()))
                .otpValidationMandatory(false)
                .build();
        User createdUser = userService.createUser(newUser, request.getRequestInfo());
        log.info("[MOBILE-AUTH-STRATEGY] Successfully provisioned new citizen ID: {}, UUID: {}",
                createdUser.getId(), createdUser.getUuid());
        ensureMobileUserActive(createdUser, mobileNumber);
        return mobileUserResult(createdUser, true);
    }

    private AuthenticatedUserResult mobileUserResult(User user, boolean isNewUser) {
        return AuthenticatedUserResult.builder()
                .user(user)
                .isNewUser(isNewUser)
                .authType(AuthType.MOBILE_NUMBER)
                .build();
    }

    /**
     * Validates the supplied OTP against egov-otp service, or matches against configured fixed test OTP.
     *
     * @param mobileNumber the 10-digit mobile number receiving OTP
     * @param otp          the OTP string entered by citizen
     * @param tenantId     the tenant identifier
     * @param request      the incoming authentication request containing request context
     * @throws CustomException if OTP verification is rejected or expired
     */
    private void validateOtp(String mobileNumber, String otp, String tenantId, LoginV2Request request) {
        log.debug("[MOBILE-AUTH-STRATEGY] Validating OTP (length: {}) for mobile: {}", otp.length(), MaskUtils.maskMobile(mobileNumber));
        ensureMobileOtpAttemptsNotExceeded(mobileNumber);
        if (tryFixedMobileOtp(mobileNumber, otp)) {
            return;
        }
        if (!validateMobileOtpWithRepository(mobileNumber, otp, tenantId, request)) {
            recordInvalidMobileOtpAttempt(mobileNumber);
            log.error("[MOBILE-AUTH-STRATEGY] OTP verification rejected by egov-otp for mobile: {}",
                    MaskUtils.maskMobile(mobileNumber));
            throw new CustomException(UserConstants.ERROR_INVALID_OTP,
                    "Invalid or expired OTP entered for mobile: " + MaskUtils.maskMobile(mobileNumber));
        }
        clearInvalidMobileOtpAttempts(mobileNumber);
        log.info("[MOBILE-AUTH-STRATEGY] OTP verified successfully via egov-otp for mobile: {}",
                MaskUtils.maskMobile(mobileNumber));
    }

    private void ensureMobileOtpAttemptsNotExceeded(String mobileNumber) {
        if (StringUtils.isBlank(mobileNumber)) {
            return;
        }
        int currentAttempts = invalidOtpAttempts.getOrDefault(mobileNumber, 0);
        if (currentAttempts >= getMaxOtpAttempts()) {
            log.error("[MOBILE-AUTH-STRATEGY] Locked: mobile {} has exceeded maximum allowed OTP attempts ({})",
                    MaskUtils.maskMobile(mobileNumber), getMaxOtpAttempts());
            throw new CustomException(UserConstants.ERROR_MAX_OTP_ATTEMPTS_EXCEEDED, UserConstants.MSG_MAX_OTP_ATTEMPTS_EXCEEDED);
        }
    }

    private boolean tryFixedMobileOtp(String mobileNumber, String otp) {
        if (!isFixedOTPEnabled() || StringUtils.isBlank(getFixedOTPPassword()) || !getFixedOTPPassword().equals(otp)) {
            return false;
        }
        log.info("[MOBILE-AUTH-STRATEGY] Fixed OTP matched successfully for mobile: {}", MaskUtils.maskMobile(mobileNumber));
        clearInvalidMobileOtpAttempts(mobileNumber);
        return true;
    }

    private boolean validateMobileOtpWithRepository(String mobileNumber, String otp, String tenantId, LoginV2Request request) {
        Otp otpContract = Otp.builder().otp(otp).identity(mobileNumber).tenantId(tenantId).build();
        OtpValidateRequest otpValidateRequest = OtpValidateRequest.builder()
                .requestInfo(request.getRequestInfo())
                .otp(otpContract)
                .build();
        return otpRepository.validateOtp(otpValidateRequest);
    }

    private void recordInvalidMobileOtpAttempt(String mobileNumber) {
        if (StringUtils.isBlank(mobileNumber)) {
            return;
        }
        int attempts = invalidOtpAttempts.compute(mobileNumber, (k, v) -> (v == null ? 1 : v + 1));
        if (attempts >= getMaxOtpAttempts()) {
            log.error("[MOBILE-AUTH-STRATEGY] Mobile {} reached max invalid OTP attempts ({}). Invalidation triggered.",
                    MaskUtils.maskMobile(mobileNumber), getMaxOtpAttempts());
            throw new CustomException(UserConstants.ERROR_MAX_OTP_ATTEMPTS_EXCEEDED, UserConstants.MSG_MAX_OTP_ATTEMPTS_EXCEEDED);
        }
    }

    private void clearInvalidMobileOtpAttempts(String mobileNumber) {
        if (StringUtils.isNotBlank(mobileNumber)) {
            invalidOtpAttempts.remove(mobileNumber);
        }
    }

    /**
     * Resolves all citizen users matching a mobile number (searching encrypted mobile and username columns).
     *
     * @param mobileNumber the 10-digit mobile number
     * @param stateTenant  the state-level tenant identifier
     * @param requestInfo  UPYOG request context for decryption
     * @return list of decrypted domain {@link User} profiles matching the mobile number
     */
    private List<User> findUsersByMobile(String mobileNumber, String stateTenant, RequestInfo requestInfo) {
        Map<String, User> userMap = new LinkedHashMap<>();
        mergeMobileUsersByCriteria(userMap, UserSearchCriteria.builder()
                .mobileNumber(mobileNumber)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build(), "mobile");
        mergeMobileUsersByCriteria(userMap, UserSearchCriteria.builder()
                .userName(mobileNumber)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build(), "userName");
        if (userMap.isEmpty()) {
            return Collections.emptyList();
        }
        return decryptUserList(new ArrayList<>(userMap.values()), requestInfo);
    }

    private void mergeMobileUsersByCriteria(Map<String, User> userMap, UserSearchCriteria criteria, String queryLabel) {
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
            log.warn("[MOBILE-AUTH-STRATEGY] Error querying by {}: {}", queryLabel, e.getMessage());
        }
    }

    /**
     * Decrypts a list of users using UserSelf or default encryption key.
     *
     * @param users       list of users with encrypted demographic fields
     * @param requestInfo UPYOG RequestInfo context
     * @return list of decrypted users
     */
    private List<User> decryptUserList(List<User> users, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(users)) {
            return Collections.emptyList();
        }
        try {
            List<User> decrypted = encryptionDecryptionUtil.decryptObject(users, UserConstants.USER_SELF_ENCRYPTION_KEY, User.class, requestInfo);
            return !CollectionUtils.isEmpty(decrypted) ? decrypted : users;
        } catch (Exception e) {
            log.warn("[MOBILE-AUTH-STRATEGY] Failed to decrypt user list using UserSelf: {}. Attempting fallback key.", e.getMessage());
            try {
                List<User> decrypted = encryptionDecryptionUtil.decryptObject(users, null, User.class, requestInfo);
                return !CollectionUtils.isEmpty(decrypted) ? decrypted : users;
            } catch (Exception ex) {
                log.warn("[MOBILE-AUTH-STRATEGY] Decryption fallback returned raw user list: {}", ex.getMessage());
                return users;
            }
        }
    }

    /**
     * Resolves tenant ID to state-level tenant if state-level roles are enabled.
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
