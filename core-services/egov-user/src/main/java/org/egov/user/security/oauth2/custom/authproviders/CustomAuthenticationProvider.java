package org.egov.user.security.oauth2.custom.authproviders;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.exception.DuplicateUserNameException;
import org.egov.user.domain.exception.MultipleUsersFoundException;
import org.egov.user.domain.exception.UserNotFoundException;
import org.egov.user.domain.model.SecureUser;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserSearchCriteria;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.UserService;
import org.egov.user.domain.service.utils.EncryptionDecryptionUtil;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.web.contract.auth.Role;
import org.egov.user.web.contract.multiauth.UserAccountSummary;
import org.egov.user.util.MaskUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

import static java.util.Objects.isNull;
import static org.egov.user.config.UserServiceConstants.IP_HEADER_NAME;
@Component("customAuthProvider")
@Slf4j
public class CustomAuthenticationProvider implements AuthenticationProvider {

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final EncryptionDecryptionUtil encryptionDecryptionUtil;
    private final UserRepository userRepository;
    private final HttpServletRequest request;
    private final UserConfiguration userConfiguration;

    /**
     * Primary constructor injecting user services, encoders, repositories, and configurations.
     *
     * @param userService              user domain service
     * @param passwordEncoder          password hashing and validation encoder
     * @param encryptionDecryptionUtil utility for PII decryption
     * @param userRepository           user persistence repository
     * @param request                  incoming HTTP servlet request
     * @param userConfiguration        application properties
     */
    @Autowired
    public CustomAuthenticationProvider(UserService userService,
                                        PasswordEncoder passwordEncoder,
                                        EncryptionDecryptionUtil encryptionDecryptionUtil,
                                        UserRepository userRepository,
                                        @Autowired(required = false) HttpServletRequest request,
                                        @Autowired(required = false) UserConfiguration userConfiguration) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.encryptionDecryptionUtil = encryptionDecryptionUtil;
        this.userRepository = userRepository;
        this.request = request;
        this.userConfiguration = userConfiguration;
    }

    private boolean isCitizenLoginPasswordOtpEnabled() {
        return userConfiguration != null && Boolean.TRUE.equals(userConfiguration.getCitizenLoginPasswordOtpEnabled());
    }

    private boolean isEmployeeLoginPasswordOtpEnabled() {
        return userConfiguration != null && Boolean.TRUE.equals(userConfiguration.getEmployeeLoginPasswordOtpEnabled());
    }

    private boolean isFixedOTPEnabled() {
        return userConfiguration != null && Boolean.TRUE.equals(userConfiguration.getCitizenLoginPasswordOtpFixedEnabled());
    }

    private String getFixedOTPPassword() {
        if (userConfiguration == null || userConfiguration.getCitizenLoginPasswordOtpFixedValue() == null || userConfiguration.getCitizenLoginPasswordOtpFixedValue().trim().isEmpty()) {
            log.error("Citizen login fixed OTP is enabled, but citizen.login.password.otp.fixed.value is not configured");
            throw new CustomException(UserConstants.ERROR_FIXED_OTP_NOT_CONFIGURED, UserConstants.MSG_FIXED_OTP_NOT_CONFIGURED);
        }
        return userConfiguration.getCitizenLoginPasswordOtpFixedValue();
    }

    private boolean isMultiAccountSelectionEnabled() {
        return userConfiguration != null && Boolean.TRUE.equals(userConfiguration.getCitizenMultiAccountSelectionEnabled());
    }

    /**
     * Authenticates the user against database credentials, verifies account active status,
     * validates password or OTP, and constructs authenticated principal {@link org.egov.user.security.oauth2.custom.models.SecureUser}.
     *
     * @param authentication authentication token containing username, credentials, and details
     * @return fully authenticated {@link UsernamePasswordAuthenticationToken}
     * @throws AuthenticationException if authentication fails, account is locked, or account is inactive
     */
    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String username = authentication.getName();
        String password = (String) authentication.getCredentials();
        logAuthenticationAttempt(authentication, username, password);

        String tenantId;
        String userType;
        try {
            tenantId = getTenantId(authentication);
            userType = getUserType(authentication);
            log.info("Extracted - TenantId: {}, UserType: {}", tenantId, userType);
        } catch (Exception e) {
            log.error("Failed to extract tenantId/userType: {}", e.getMessage());
            throw new BadCredentialsException("Failed to extract authentication details: " + e.getMessage());
        }

        try {
            RequestInfo requestInfo = RequestInfo.builder()
                    .action("authenticate")
                    .ts(System.currentTimeMillis())
                    .build();
            UserType userTypeEnum = UserType.fromValue(userType);
            User user = resolveUserForAuthentication(authentication, username, password, tenantId, userTypeEnum, requestInfo);
            ensureUserCanAuthenticate(username, user);
            user = unlockUserIfRequired(username, user);
            validateCredentials(username, password, user, userTypeEnum, authentication);
            user = decryptAuthenticatedUser(user);
            return buildAuthenticatedToken(username, password, user);
        } catch (MultipleUsersFoundException e) {
            log.info("MultipleUsersFoundException for username: {} - propagating for account selection",
                    MaskUtils.maskIdentifier(username));
            throw e;
        } catch (UserNotFoundException e) {
            log.error("UserNotFoundException for username: {}, tenantId: {}, userType: {} - {}",
                    MaskUtils.maskIdentifier(username), tenantId, userType, e.getMessage());
            throw new BadCredentialsException("User not found: " + e.getMessage());
        } catch (DuplicateUserNameException e) {
            log.error("DuplicateUserNameException for username: {}, tenantId: {}, userType: {} - {}",
                    MaskUtils.maskIdentifier(username), tenantId, userType, e.getMessage());
            throw new BadCredentialsException("Duplicate user found: " + e.getMessage());
        } catch (BadCredentialsException e) {
            log.error("BadCredentialsException: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("Unexpected authentication error for user: {} - {}", MaskUtils.maskIdentifier(username), e.getMessage(), e);
            throw new BadCredentialsException("Authentication failed: " + e.getMessage());
        }
    }

    private void logAuthenticationAttempt(Authentication authentication, String username, String password) {
        log.info("=== Authentication Debug Info ===");
        log.info("Username: {}", MaskUtils.maskIdentifier(username));
        log.info("Password length: {}", password != null ? password.length() : "null");
        log.info("Authentication details: {}", authentication.getDetails());
    }

    private User resolveUserForAuthentication(Authentication authentication, String username, String password,
                                              String tenantId, UserType userTypeEnum, RequestInfo requestInfo) {
        log.info("Looking up user in database...");
        final Map<String, Object> details = (Map<String, Object>) authentication.getDetails();
        String selectedUserUuid = details != null ? (String) details.get("selectedUserUuid") : null;
        if (selectedUserUuid != null) {
            return resolveUserBySelectedUuid(selectedUserUuid);
        }
        if (userTypeEnum == UserType.CITIZEN && isCitizenLoginPasswordOtpEnabled()) {
            return resolveCitizenUserForOtpLogin(username, password, tenantId, requestInfo);
        }
        return userService.getUniqueUser(username, tenantId, userTypeEnum, requestInfo);
    }

    private User resolveUserBySelectedUuid(String selectedUserUuid) {
        log.info("Resolving user by selectedUserUuid: {}", selectedUserUuid);
        User user = userService.getUserByUuid(selectedUserUuid);
        if (user == null) {
            log.error("Selected user account not found for uuid: {}", selectedUserUuid);
            throw new BadCredentialsException("Selected user account not found");
        }
        return user;
    }

    private User resolveCitizenUserForOtpLogin(String username, String password, String tenantId, RequestInfo requestInfo) {
        String stateTenant = tenantId != null && tenantId.contains(".") ? tenantId.split("\\.")[0] : tenantId;
        List<User> matchedUsers = findCitizenUsersByMobile(username, stateTenant);
        if (CollectionUtils.isEmpty(matchedUsers)) {
            return userService.getUniqueUser(username, tenantId, UserType.CITIZEN, requestInfo);
        }
        if (matchedUsers.size() == 1) {
            return matchedUsers.get(0);
        }
        return resolveMultiCitizenAccount(username, password, tenantId, requestInfo, matchedUsers);
    }

    private User resolveMultiCitizenAccount(String username, String password, String tenantId, RequestInfo requestInfo,
                                            List<User> matchedUsers) {
        boolean allInactive = matchedUsers.stream().allMatch(u -> !Boolean.TRUE.equals(u.getActive()));
        if (allInactive) {
            log.error("All citizen accounts for mobile {} are inactive", MaskUtils.maskMobile(username));
            throw new BadCredentialsException("Account inactive");
        }
        if (isMultiAccountSelectionEnabled()) {
            validateOtpBeforeMultiAccountSelection(username, password, tenantId, matchedUsers, requestInfo);
        }
        log.info("Multiple ({}) citizen accounts found for mobile: {}. Multi-account selection {}.",
                matchedUsers.size(), MaskUtils.maskMobile(username),
                isMultiAccountSelectionEnabled() ? "enabled, prompting selection" : "disabled, selecting single user");
        if (isMultiAccountSelectionEnabled()) {
            throwMultipleUsersFound(username, matchedUsers, requestInfo);
        }
        return selectPrimaryCitizenUser(matchedUsers, username);
    }

    private void validateOtpBeforeMultiAccountSelection(String username, String password, String tenantId,
                                                          List<User> matchedUsers, RequestInfo requestInfo) {
        boolean isOtpValid = isMultiAccountOtpValid(username, password, tenantId);
        if (!isOtpValid) {
            log.error("Invalid OTP entered for multi-user mobile: {}", MaskUtils.maskMobile(username));
            throw new BadCredentialsException("Invalid password");
        }
    }

    private boolean isMultiAccountOtpValid(String username, String password, String tenantId) {
        if (isFixedOTPEnabled() && getFixedOTPPassword() != null && getFixedOTPPassword().equals(password)) {
            return true;
        }
        User tempUser = User.builder()
                .username(username)
                .mobileNumber(username)
                .tenantId(tenantId)
                .otpReference(password)
                .build();
        try {
            return userService.validateOtp(tempUser);
        } catch (Exception e) {
            log.error("OTP validation error during multi-user check for mobile {}: {}",
                    MaskUtils.maskMobile(username), e.getMessage());
            return false;
        }
    }

    private void throwMultipleUsersFound(String username, List<User> matchedUsers, RequestInfo requestInfo) {
        List<User> decryptedUsers = decryptUserList(matchedUsers, requestInfo);
        List<UserAccountSummary> summaries = (decryptedUsers != null ? decryptedUsers : matchedUsers)
                .stream()
                .map(UserAccountSummary::fromUser)
                .toList();
        log.info("Prompting user to select from {} accounts linked to mobile: {}", summaries.size(),
                MaskUtils.maskMobile(username));
        throw new MultipleUsersFoundException(username, summaries);
    }

    private void ensureUserCanAuthenticate(String username, User user) {
        if (user == null) {
            log.error("User not found in database for username: {}", MaskUtils.maskIdentifier(username));
            throw new BadCredentialsException("User not found");
        }
        log.info("User found - ID: {}, UUID: {}, Active: {}", user.getId(), user.getUuid(), user.getActive());
        if (!Boolean.TRUE.equals(user.getActive())) {
            log.warn("Account is inactive for user: {}", MaskUtils.maskIdentifier(username));
            throw new BadCredentialsException("Account inactive");
        }
    }

    private User unlockUserIfRequired(String username, User user) {
        if (user.getAccountLocked() == null || !user.getAccountLocked()) {
            return user;
        }
        log.warn("Account is locked for user: {}", MaskUtils.maskIdentifier(username));
        if (!userService.isAccountUnlockAble(user)) {
            throw new BadCredentialsException("Account locked");
        }
        log.info("Account is unlockable, attempting to unlock...");
        RequestInfo unlockRequestInfo = RequestInfo.builder()
                .action("unlock")
                .ts(System.currentTimeMillis())
                .build();
        return unlockAccount(user, unlockRequestInfo);
    }

    private void validateCredentials(String username, String password, User user, UserType userTypeEnum,
                                     Authentication authentication) {
        boolean isOtpBased = (userTypeEnum == UserType.CITIZEN && isCitizenLoginPasswordOtpEnabled())
                || (userTypeEnum == UserType.EMPLOYEE && isEmployeeLoginPasswordOtpEnabled());
        log.info("Password validation - OTP based: {}, UserType: {}", isOtpBased, userTypeEnum);
        boolean isPasswordMatched = isCitizenFixedOtpMatch(userTypeEnum, isOtpBased, password)
                || isPasswordMatch(isOtpBased, password, user, authentication);
        if (!isPasswordMatched) {
            log.error("Password validation failed for user: {}", MaskUtils.maskIdentifier(username));
            throw new BadCredentialsException("Invalid password");
        }
        log.info("Password validation successful");
    }

    private boolean isCitizenFixedOtpMatch(UserType userTypeEnum, boolean isOtpBased, String password) {
        if (userTypeEnum != UserType.CITIZEN || !isOtpBased) {
            return false;
        }
        if (isFixedOTPEnabled() && getFixedOTPPassword() != null && !getFixedOTPPassword().isEmpty()
                && getFixedOTPPassword().equals(password)) {
            log.info("Fixed OTP validation successful for citizen user");
            return true;
        }
        return false;
    }

    private User decryptAuthenticatedUser(User user) {
        log.info("Decrypting user data after authentication with UserSelf key");
        try {
            RequestInfo decryptRequestInfo = buildDecryptRequestInfo(user);
            List<User> decryptedUserList = encryptionDecryptionUtil.decryptObject(
                    Collections.singletonList(user), "UserSelf", User.class, decryptRequestInfo);
            if (decryptedUserList != null && !decryptedUserList.isEmpty()) {
                log.info("User data decrypted successfully after authentication");
                return decryptedUserList.get(0);
            }
        } catch (Exception e) {
            log.warn("Failed to decrypt user data after authentication: {}. Continuing with encrypted data.", e.getMessage());
        }
        return user;
    }

    private RequestInfo buildDecryptRequestInfo(User user) {
        List<org.egov.common.contract.request.Role> contractRoles = new ArrayList<>();
        Set<org.egov.user.domain.model.Role> domainRoles = user.getRoles();
        if (domainRoles != null) {
            for (org.egov.user.domain.model.Role role : domainRoles) {
                contractRoles.add(org.egov.common.contract.request.Role.builder()
                        .code(role.getCode())
                        .name(role.getName())
                        .tenantId(role.getTenantId())
                        .build());
            }
        }
        org.egov.common.contract.request.User userInfo = org.egov.common.contract.request.User.builder()
                .uuid(user.getUuid())
                .id(user.getId())
                .type(user.getType() != null ? user.getType().name() : null)
                .tenantId(user.getTenantId())
                .roles(contractRoles)
                .build();
        return RequestInfo.builder()
                .userInfo(userInfo)
                .action("authenticate")
                .ts(System.currentTimeMillis())
                .build();
    }

    private Authentication buildAuthenticatedToken(String username, String password, User user) {
        log.info("Creating SecureUser...");
        org.egov.user.web.contract.auth.User authUser = getUser(user);
        SecureUser secureUser = new SecureUser(authUser);
        log.info("Authentication successful for user: {}", MaskUtils.maskIdentifier(username));
        return new UsernamePasswordAuthenticationToken(secureUser, password, secureUser.getAuthorities());
    }
    
    private boolean isPasswordMatch(Boolean isOtpBased, String password, User user, Authentication authentication) {
        final Map<String, String> details = (Map<String, String>) authentication.getDetails();
        String isCallInternal = details != null ? details.get("isInternal") : null;
        log.info("Password validation - OTP based: {}, Internal call: {}, User: {}",
                isOtpBased, isCallInternal, user != null ? MaskUtils.maskIdentifier(user.getUsername()) : "null");
        if (Boolean.TRUE.equals(isOtpBased)) {
            return validateOtpCredential(password, user, isCallInternal);
        }
        return validatePasswordCredential(password, user, isCallInternal);
    }

    private boolean validateOtpCredential(String password, User user, String isCallInternal) {
        if ("true".equals(isCallInternal)) {
            log.warn("Skipping OTP validation for internal system call - User: {}",
                    user != null ? MaskUtils.maskIdentifier(user.getUsername()) : "null");
            return true;
        }
        user.setOtpReference(password);
        try {
            boolean otpValid = userService.validateOtp(user);
            log.info("OTP validation result for user {}: {}",
                    user != null ? MaskUtils.maskIdentifier(user.getUsername()) : "null", otpValid);
            return otpValid;
        } catch (ServiceCallException e) {
            log.error("OTP validation failed for user {}: {}",
                    user != null ? MaskUtils.maskIdentifier(user.getUsername()) : "null", e.getMessage());
            return false;
        }
    }

    private boolean validatePasswordCredential(String password, User user, String isCallInternal) {
        if ("true".equals(isCallInternal)) {
            log.warn("Internal call detected but still validating password for security - User: {}",
                    user != null ? MaskUtils.maskIdentifier(user.getUsername()) : "null");
        }
        boolean passwordValid = passwordEncoder.matches(password, user.getPassword());
        log.info("Password validation result for user {}: {}",
                user != null ? MaskUtils.maskIdentifier(user.getUsername()) : "null", passwordValid);
        return passwordValid;
    }

    @SuppressWarnings("unchecked")
    private String getTenantId(Authentication authentication) {
        final Object details = authentication.getDetails();
        
        if (details == null) {
            throw new BadCredentialsException("Authentication details are missing");
        }
        
        Map<String, String> detailsMap;
        
        // Handle both HashMap and LinkedHashMap
        if (details instanceof Map) {
            detailsMap = (Map<String, String>) details;
        } else {
            throw new BadCredentialsException("Authentication details are not in expected format");
        }

        log.debug("Authentication details: {}", detailsMap);
        log.debug("TenantId in CustomAuthenticationProvider: {}", detailsMap.get("tenantId"));

        final String tenantId = detailsMap.get("tenantId");
        if (!org.springframework.util.StringUtils.hasText(tenantId)) {
            throw new BadCredentialsException("TenantId is mandatory");
        }
        return tenantId;
    }

    @SuppressWarnings("unchecked")
    private String getUserType(Authentication authentication) {
        final Object details = authentication.getDetails();
        
        Map<String, String> detailsMap;
        
        // Handle both HashMap and LinkedHashMap
        if (details instanceof Map) {
            detailsMap = (Map<String, String>) details;
        } else {
            // Default to CITIZEN if details are not available
            return "CITIZEN";
        }
        
        String userType = detailsMap.get("userType");
        
        // Default to CITIZEN if not provided
        if (!org.springframework.util.StringUtils.hasText(userType)) {
            userType = "CITIZEN";
        }
        return userType;
    }

    private org.egov.user.web.contract.auth.User getUser(User user) {
        // CRITICAL: Log role information from domain user
        log.info("ROLE FLOW: Domain user has {} roles",
                 user.getRoles() != null ? user.getRoles().size() : "null");
        if (user.getRoles() != null) {
            user.getRoles().forEach(role ->
                log.info("ROLE FLOW: Domain role - code: {}, name: {}, tenantId: {}",
                         role.getCode(), role.getName(), role.getTenantId())
            );
        }

        // Convert domain roles to auth roles
        Set<Role> authRoles = toAuthRole(user.getRoles());
        log.info("ROLE FLOW: Converted to {} auth roles", authRoles.size());
        authRoles.forEach(role ->
            log.info("ROLE FLOW: Auth role - code: {}, name: {}, tenantId: {}",
                     role.getCode(), role.getName(), role.getTenantId())
        );

        // Use the Lombok builder pattern
        org.egov.user.web.contract.auth.User.UserBuilder builder = org.egov.user.web.contract.auth.User.builder()
                .id(user.getId())
                .uuid(user.getUuid())
                .userName(user.getUsername())
                .name(user.getName())
                .mobileNumber(user.getMobileNumber())
                .emailId(user.getEmailId())
                .locale(user.getLocale())
                .active(Boolean.TRUE.equals(user.getActive()))
                .type(user.getType() != null ? user.getType().name() : null)
                .roles(authRoles)
                .tenantId(user.getTenantId());

        // Add permanent city if address exists
        if (user.getPermanentAddress() != null && user.getPermanentAddress().getCity() != null) {
            builder.permanentCity(user.getPermanentAddress().getCity());
        }

        org.egov.user.web.contract.auth.User authUser = builder.build();
        log.info("ROLE FLOW: Built auth user with {} roles",
                 authUser.getRoles() != null ? authUser.getRoles().size() : "null");

        return authUser;
    }
    
    /**
     * Remove the setUserProperties method since we're using builder pattern
     */

    private Set<Role> toAuthRole(Set<org.egov.user.domain.model.Role> domainRoles) {
        if (domainRoles == null)
            return new HashSet<>();
        return domainRoles.stream().map(org.egov.user.web.contract.auth.Role::new).collect(Collectors.toSet());
    }

    @Override
    public boolean supports(final Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }

    /**
     * Unlock account and disable existing failed login attempts for the user
     * @param user to be unlocked
     * @return Updated user
     */
    private User unlockAccount(User user, RequestInfo requestInfo) {
        User userToBeUpdated = user.toBuilder()
                .accountLocked(false)
                .password(null)
                .build();

        User updatedUser = userService.updateWithoutOtpValidation(userToBeUpdated, requestInfo);
        
        // Use the contract user for resetFailedLoginAttempts
        org.egov.user.web.contract.auth.User contractUser = getUser(updatedUser);
        userService.resetFailedLoginAttempts(contractUser);

        return updatedUser;
    }

    /**
     * Resolves all citizen users matching a mobile number across encrypted mobile and username columns.
     *
     * @param mobileNumber the 10-digit mobile number
     * @param stateTenant  the state-level tenant identifier
     * @return list of domain {@link User} profiles matching the mobile number
     */
    private List<User> findCitizenUsersByMobile(String mobileNumber, String stateTenant) {
        Map<String, User> userMap = new LinkedHashMap<>();
        mergeCitizenUsersByCriteria(userMap, UserSearchCriteria.builder()
                .mobileNumber(mobileNumber)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build(), "mobile");
        mergeCitizenUsersByCriteria(userMap, UserSearchCriteria.builder()
                .userName(mobileNumber)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build(), "userName");
        return new ArrayList<>(userMap.values());
    }

    private void mergeCitizenUsersByCriteria(Map<String, User> userMap, UserSearchCriteria criteria, String queryLabel) {
        try {
            UserSearchCriteria encCriteria = encryptionDecryptionUtil.encryptObject(criteria, "User", UserSearchCriteria.class);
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
            log.warn("Error querying citizen users by {}: {}", queryLabel, e.getMessage());
        }
    }

    /**
     * Decrypts a list of users using UserSelf key or fallback.
     *
     * @param users       list of users with encrypted fields
     * @param requestInfo RequestInfo context
     * @return list of decrypted users
     */
    private List<User> decryptUserList(List<User> users, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(users)) {
            return Collections.emptyList();
        }
        try {
            List<User> decrypted = encryptionDecryptionUtil.decryptObject(users, "UserSelf", User.class, requestInfo);
            return !CollectionUtils.isEmpty(decrypted) ? decrypted : users;
        } catch (Exception e) {
            log.warn("Failed to decrypt user list using UserSelf: {}. Attempting fallback key.", e.getMessage());
            try {
                List<User> decrypted = encryptionDecryptionUtil.decryptObject(users, null, User.class, requestInfo);
                return !CollectionUtils.isEmpty(decrypted) ? decrypted : users;
            } catch (Exception ex) {
                log.warn("Decryption fallback returned raw user list: {}", ex.getMessage());
                return users;
            }
        }
    }

    /**
     * Selects a single primary user when multiple citizen accounts exist for a mobile number.
     * When citizen.multi.account.selection.enabled=false, prioritizes the account whose username
     * equals the mobile number.
     *
     * @param matchedUsers list of matched citizen users
     * @param mobileNumber the login mobile number / username
     * @return the primary citizen user
     */
    private User selectPrimaryCitizenUser(List<User> matchedUsers, String mobileNumber) {
        if (CollectionUtils.isEmpty(matchedUsers)) {
            return null;
        }
        log.info("Selecting primary citizen user for mobile: {} from {} candidates",
                MaskUtils.maskMobile(mobileNumber), matchedUsers.size());

        // 1. Look for active user whose username matches the mobile number
        for (User u : matchedUsers) {
            if (isUsernameMatchingMobile(u.getUsername(), mobileNumber) && !Boolean.FALSE.equals(u.getActive())) {
                log.info("Selected primary citizen user with matching username: {} (UUID: {})",
                        MaskUtils.maskIdentifier(u.getUsername()), u.getUuid());
                return u;
            }
        }

        // 2. If user whose username matches mobile number exists but is inactive, reject with account inactive
        for (User u : matchedUsers) {
            if (isUsernameMatchingMobile(u.getUsername(), mobileNumber) && Boolean.FALSE.equals(u.getActive())) {
                log.error("Primary citizen account with username {} for mobile {} is inactive",
                        MaskUtils.maskIdentifier(u.getUsername()), MaskUtils.maskMobile(mobileNumber));
                throw new BadCredentialsException("Account inactive");
            }
        }

        // 3. Fallback: if no user has username == mobileNumber, pick the first active user
        for (User u : matchedUsers) {
            if (!Boolean.FALSE.equals(u.getActive())) {
                log.warn("No citizen account found with username == mobile {}. Falling back to active candidate: {} (UUID: {})",
                        MaskUtils.maskMobile(mobileNumber), MaskUtils.maskIdentifier(u.getUsername()), u.getUuid());
                return u;
            }
        }

        log.error("All matched citizen accounts for mobile {} are inactive", MaskUtils.maskMobile(mobileNumber));
        throw new BadCredentialsException("Account inactive");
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
}
