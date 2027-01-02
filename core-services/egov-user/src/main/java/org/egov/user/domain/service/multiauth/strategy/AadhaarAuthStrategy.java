package org.egov.user.domain.service.multiauth.strategy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.Role;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserSearchCriteria;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.UserService;
import org.egov.user.domain.service.multiauth.MockAadhaarRecordService;
import org.egov.user.domain.service.multiauth.MockAadhaarRecordService.MockCitizenRecord;
import org.egov.user.domain.service.utils.EncryptionDecryptionUtil;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.util.AadhaarNumberUtils;
import org.egov.user.util.MaskUtils;
import org.egov.user.web.contract.multiauth.AuthType;
import org.egov.user.web.contract.multiauth.LoginV2Request;
import org.egov.common.contract.request.RequestInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.RestTemplate;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.egov.user.config.UserConfiguration;

/**
 * Authentication strategy for Aadhaar verification and e-KYC onboarding.
 *
 * <p>Validates OTP via requester-services-dx Aadhaar verification endpoint (/aadhaar/v1/_verifyOtp),
 * enriches demographic payload (name, dob, gender, masked Aadhaar), sets is_identity_verified=true,
 * and seamlessly links or provisions the citizen profile.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Slf4j
public class AadhaarAuthStrategy implements MultiAuthStrategy {

    public static final String IDENTITY_SOURCE_AADHAAR = UserConstants.IDENTITY_SOURCE_AADHAAR;
    public static final String AADHAAR_USERNAME_PREFIX = UserConstants.AADHAAR_USERNAME_PREFIX;
    public static final String DEFAULT_AADHAAR_CITIZEN_NAME = UserConstants.DEFAULT_AADHAAR_CITIZEN_NAME;

    private final UserService userService;
    private final UserRepository userRepository;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final EncryptionDecryptionUtil encryptionDecryptionUtil;

    private final UserConfiguration userConfiguration;
    private final Map<String, Integer> otpAttemptsByRefId = new ConcurrentHashMap<>();

    /**
     * Primary constructor injecting required services, HTTP client, and encryption utilities.
     *
     * @param userService              core user service for provisioning
     * @param userRepository           user repository for persistence lookups
     * @param restTemplate             HTTP client for invoking identity verification adapter
     * @param objectMapper             JSON mapper for response parsing
     * @param encryptionDecryptionUtil utility for encrypted search and decryption
     * @param userConfiguration        application properties
     */
    @Autowired
    public AadhaarAuthStrategy(UserService userService,
                               UserRepository userRepository,
                               RestTemplate restTemplate,
                               ObjectMapper objectMapper,
                               @Autowired(required = false) EncryptionDecryptionUtil encryptionDecryptionUtil,
                               @Autowired(required = false) UserConfiguration userConfiguration) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.encryptionDecryptionUtil = encryptionDecryptionUtil;
        this.userConfiguration = userConfiguration;
    }

    /**
     * Constructor without encryption utility (falls back to plain criteria).
     *
     * @param userService       core user service for provisioning
     * @param userRepository    user repository for persistence lookups
     * @param restTemplate      HTTP client for invoking identity verification adapter
     * @param objectMapper      JSON mapper for response parsing
     * @param userConfiguration application properties
     */
    public AadhaarAuthStrategy(UserService userService,
                               UserRepository userRepository,
                               RestTemplate restTemplate,
                               ObjectMapper objectMapper,
                               UserConfiguration userConfiguration) {
        this(userService, userRepository, restTemplate, objectMapper, null, userConfiguration);
    }

    /**
     * Testing constructor with minimal dependencies.
     *
     * @param userService    core user service for provisioning
     * @param userRepository user repository for persistence lookups
     * @param restTemplate   HTTP client for invoking identity verification adapter
     * @param objectMapper   JSON mapper for response parsing
     */
    public AadhaarAuthStrategy(UserService userService,
                               UserRepository userRepository,
                               RestTemplate restTemplate,
                               ObjectMapper objectMapper) {
        this(userService, userRepository, restTemplate, objectMapper, null, null);
    }

    /**
     * Resolves the configured host URL for dx requester service.
     *
     * @return base host URL string
     * @throws CustomException if host property is missing
     */
    private String getRequesterServiceHost() {
        if (userConfiguration == null || StringUtils.isBlank(userConfiguration.getRequesterServiceHost())) {
            throw new CustomException(UserConstants.ERROR_INVALID_REQUEST, UserConstants.MSG_REQUESTER_HOST_NOT_CONFIGURED);
        }
        return userConfiguration.getRequesterServiceHost();
    }

    /**
     * Resolves the configured URI endpoint for verifying Aadhaar OTP.
     *
     * @return verify endpoint path
     * @throws CustomException if verify endpoint is missing
     */
    private String getRequesterVerifyEndpoint() {
        if (userConfiguration == null || StringUtils.isBlank(userConfiguration.getRequesterAadhaarVerifyEndpoint())) {
            throw new CustomException(UserConstants.ERROR_INVALID_REQUEST, UserConstants.MSG_REQUESTER_VERIFY_ENDPOINT_NOT_CONFIGURED);
        }
        return userConfiguration.getRequesterAadhaarVerifyEndpoint();
    }

    /**
     * Checks if citizen login fixed mock OTP validation is enabled.
     *
     * @return {@code true} if fixed OTP is enabled; {@code false} otherwise
     */
    private boolean isFixedOTPEnabled() {
        return userConfiguration != null && Boolean.TRUE.equals(userConfiguration.getCitizenLoginPasswordOtpFixedEnabled());
    }

    /**
     * Retrieves the configured static OTP value for bypass / mock environments.
     *
     * @return static OTP string
     * @throws CustomException if fixed OTP value is missing
     */
    private String getFixedOTPPassword() {
        if (userConfiguration == null || StringUtils.isBlank(userConfiguration.getCitizenLoginPasswordOtpFixedValue())) {
            throw new CustomException(UserConstants.ERROR_FIXED_OTP_NOT_CONFIGURED, UserConstants.MSG_FIXED_OTP_NOT_CONFIGURED);
        }
        return userConfiguration.getCitizenLoginPasswordOtpFixedValue();
    }

    /**
     * Determines whether citizen roles should be granted at the state tenant level.
     *
     * @return {@code true} if state level roles are enabled; {@code false} otherwise
     * @throws CustomException if role level flag is unconfigured
     */
    private boolean isRoleStateLevel() {
        if (userConfiguration == null || userConfiguration.getRolesStateLevelEnabled() == null) {
            throw new CustomException(UserConstants.ERROR_INVALID_REQUEST, UserConstants.MSG_ROLES_STATE_LEVEL_NOT_CONFIGURED);
        }
        return Boolean.TRUE.equals(userConfiguration.getRolesStateLevelEnabled());
    }

    /**
     * Retrieves the maximum allowed failed OTP verification attempts before lockout.
     *
     * @return max attempts count
     * @throws CustomException if max attempts property is missing
     */
    private int getMaxOtpAttempts() {
        if (userConfiguration == null || userConfiguration.getAadhaarOtpMaxAttempts() == null) {
            throw new CustomException(UserConstants.ERROR_INVALID_REQUEST, UserConstants.MSG_AADHAAR_OTP_MAX_ATTEMPTS_NOT_CONFIGURED);
        }
        return userConfiguration.getAadhaarOtpMaxAttempts();
    }

    /**
     * Checks if this strategy supports the given authentication channel type.
     *
     * @param authType the authentication channel type
     * @return true if authType is AADHAAR_NUMBER, false otherwise
     */
    @Override
    public boolean supports(AuthType authType) {
        return AuthType.AADHAAR_NUMBER.equals(authType);
    }

    /**
     * Determines whether this strategy can handle the incoming login request based on presence of Aadhaar attributes.
     *
     * @param request the login request payload
     * @return true if request contains aadhaarNumber, txnId, or referenceId
     */
    @Override
    public boolean canHandle(LoginV2Request request) {
        return request != null
                && (StringUtils.isNotBlank(request.getAadhaarNumber())
                || StringUtils.isNotBlank(request.getTxnId())
                || StringUtils.isNotBlank(request.getReferenceId()));
    }

    /**
     * Authenticates the citizen via Aadhaar OTP, resolves or auto-provisions verified profile,
     * and strictly blocks inactive user accounts.
     *
     * @param request the login request payload
     * @return result containing authenticated domain user
     * @throws CustomException if verification fails or account is inactive
     */
    @Override
    public AuthenticatedUserResult authenticateAndResolveUser(LoginV2Request request) {
        String otp = request.getOtp();
        String tenantId = request.getTenantId();
        String refId = resolveRefId(request);
        String aadhaarNumber = request.getAadhaarNumber();
        validateAadhaarLoginRequest(otp, refId, aadhaarNumber);

        log.info("[AADHAAR-AUTH-STRATEGY] Initiating Aadhaar verification: refId={}, aadhaar={}, tenant={}",
                MaskUtils.maskIdentifier(refId), MaskUtils.maskAadhaar(aadhaarNumber), tenantId);

        VerifiedAadhaarDemographics eKyc = verifyAadhaarOtp(request, refId, aadhaarNumber, otp);
        log.info("[AADHAAR-AUTH-STRATEGY] e-KYC demographic resolution complete: name={}, gender={}, maskedAadhaar={}",
                MaskUtils.maskIdentifier(eKyc.getName()), eKyc.getGender(), eKyc.getMaskedAadhaar());

        String stateTenant = resolveStateTenant(tenantId);
        String fullAadhaar = resolveFullAadhaar(aadhaarNumber, eKyc);
        String mobileNumber = resolveMobileNumber(request, eKyc);

        User existingUser = findExistingUser(fullAadhaar, mobileNumber, stateTenant, request.getRequestInfo());
        if (existingUser != null) {
            return buildResultForExistingAadhaarUser(existingUser, eKyc, fullAadhaar);
        }
        return provisionVerifiedAadhaarCitizen(request, eKyc, fullAadhaar, mobileNumber, stateTenant);
    }

    private String resolveRefId(LoginV2Request request) {
        if (StringUtils.isNotBlank(request.getTxnId())) {
            return request.getTxnId().trim();
        }
        return request.getReferenceId() != null ? request.getReferenceId().trim() : null;
    }

    private void validateAadhaarLoginRequest(String otp, String refId, String aadhaarNumber) {
        if (StringUtils.isBlank(otp)) {
            log.error("[AADHAAR-AUTH-STRATEGY] Validation failed: OTP is missing");
            throw new CustomException(UserConstants.ERROR_INVALID_OTP, UserConstants.MSG_LOGIN_OTP_REQUIRED);
        }
        if (StringUtils.isBlank(refId) && StringUtils.isBlank(aadhaarNumber)) {
            log.error("[AADHAAR-AUTH-STRATEGY] Validation failed: No Aadhaar identifier provided");
            throw new CustomException(UserConstants.ERROR_INVALID_AADHAAR_IDENTIFIER, UserConstants.MSG_AADHAAR_IDENTIFIER_REQUIRED);
        }
    }

    private String resolveFullAadhaar(String aadhaarNumber, VerifiedAadhaarDemographics eKyc) {
        String fullAadhaar = AadhaarNumberUtils.normalizeToTwelveDigits(
                StringUtils.firstNonBlank(aadhaarNumber, eKyc.getFullAadhaarNumber()));
        if (fullAadhaar == null) {
            fullAadhaar = AadhaarNumberUtils.normalizeToTwelveDigits(aadhaarNumber);
        }
        return fullAadhaar;
    }

    private String resolveMobileNumber(LoginV2Request request, VerifiedAadhaarDemographics eKyc) {
        return StringUtils.isNotBlank(request.getMobileNumber())
                ? request.getMobileNumber().trim()
                : eKyc.getMobileNumber();
    }

    private AuthenticatedUserResult buildResultForExistingAadhaarUser(User existingUser, VerifiedAadhaarDemographics eKyc,
                                                                      String fullAadhaar) {
        log.info("[AADHAAR-AUTH-STRATEGY] Matched existing citizen ID: {}, UUID: {} for verified Aadhaar",
                existingUser.getId(), existingUser.getUuid());
        ensureActiveCitizen(existingUser.getUuid(), existingUser.getActive());
        applyAadhaarVerificationToUser(existingUser, eKyc, fullAadhaar);
        persistAadhaarVerificationFields(existingUser);
        return AuthenticatedUserResult.builder()
                .user(existingUser)
                .isNewUser(false)
                .authType(AuthType.AADHAAR_NUMBER)
                .build();
    }

    private void ensureActiveCitizen(String userUuid, Boolean active) {
        if (!Boolean.TRUE.equals(active)) {
            log.error("[AADHAAR-AUTH-STRATEGY] Citizen account {} is inactive for verified Aadhaar", userUuid);
            throw new CustomException(UserConstants.ERROR_ACCOUNT_INACTIVE, UserConstants.MSG_ACCOUNT_INACTIVE);
        }
    }

    private void applyAadhaarVerificationToUser(User user, VerifiedAadhaarDemographics eKyc, String fullAadhaar) {
        user.setIsIdentityVerified(true);
        user.setIdentityVerifiedDate(new Date());
        user.setIdentityVerifiedSource(IDENTITY_SOURCE_AADHAAR);
        user.setLastResyncDate(new Date());
        user.setLastLoginMethod(AuthType.AADHAAR_NUMBER.name());
        if (StringUtils.isNotBlank(fullAadhaar)) {
            user.setAadhaarNumber(fullAadhaar);
        }
        if (StringUtils.isNotBlank(eKyc.getName())
                && (UserConstants.DEFAULT_CITIZEN_NAME.equalsIgnoreCase(user.getName()) || StringUtils.isBlank(user.getName()))) {
            user.setName(eKyc.getName());
        }
        if (user.getDob() == null && eKyc.getDob() != null) {
            user.setDob(eKyc.getDob());
        }
        if (user.getGender() == null && eKyc.getGender() != null) {
            user.setGender(eKyc.getGender());
        }
    }

    private void persistAadhaarVerificationFields(User existingUser) {
        try {
            userRepository.update(existingUser, existingUser, existingUser.getId(), existingUser.getUuid());
            log.info("[AADHAAR-AUTH-STRATEGY] Identity verification and timestamps saved for citizen ID: {}", existingUser.getId());
        } catch (Exception e) {
            log.warn("[AADHAAR-AUTH-STRATEGY] Could not persist updated verification fields for user {}: {}",
                    existingUser.getId(), e.getMessage());
        }
    }

    private AuthenticatedUserResult provisionVerifiedAadhaarCitizen(LoginV2Request request, VerifiedAadhaarDemographics eKyc,
                                                                    String fullAadhaar, String mobileNumber, String stateTenant) {
        log.info("[AADHAAR-AUTH-STRATEGY] No profile matched for verified Aadhaar. Auto-provisioning verified citizen account.");
        String resolvedMobile = StringUtils.isNotBlank(mobileNumber)
                ? mobileNumber
                : generateUniqueRandomMobile(stateTenant, request.getRequestInfo());
        String username = resolveUniqueCitizenUsername(resolvedMobile, stateTenant);
        String citizenName = resolveProvisionedCitizenName(eKyc, request);

        User newUser = User.builder()
                .username(username)
                .name(citizenName)
                .mobileNumber(resolvedMobile)
                .gender(eKyc.getGender())
                .dob(eKyc.getDob())
                .aadhaarNumber(fullAadhaar)
                .isIdentityVerified(true)
                .identityVerifiedDate(new Date())
                .identityVerifiedSource(IDENTITY_SOURCE_AADHAAR)
                .lastResyncDate(new Date())
                .lastLoginMethod(AuthType.AADHAAR_NUMBER.name())
                .edittedCount(0)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .active(true)
                .roles(Collections.singleton(Role.getCitizenRole()))
                .mobileValidationMandatory(false)
                .otpValidationMandatory(false)
                .build();

        User createdUser = userService.createUser(newUser, request.getRequestInfo());
        log.info("[AADHAAR-AUTH-STRATEGY] Successfully provisioned Aadhaar-verified citizen ID: {}, UUID: {}",
                createdUser.getId(), createdUser.getUuid());
        ensureActiveCitizen(createdUser.getUuid(), createdUser.getActive());
        return AuthenticatedUserResult.builder()
                .user(createdUser)
                .isNewUser(true)
                .authType(AuthType.AADHAAR_NUMBER)
                .build();
    }

    private String resolveUniqueCitizenUsername(String baseUsername, String stateTenant) {
        if (!userRepository.isUserPresent(baseUsername, stateTenant, UserType.CITIZEN)) {
            return baseUsername;
        }
        return baseUsername + "_" + UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * Verifies the OTP entered by the citizen against the identity verification adapter
     * (or mock provider if mock OTP is configured) and parses returned e-KYC demographics.
     *
     * @param request    the authentication request context
     * @param refId      transaction reference ID
     * @param rawAadhaar raw or masked Aadhaar number
     * @param otp        the OTP entered by citizen
     * @return verified demographic payload
     * @throws CustomException if verification fails or OTP attempts are exceeded
     */
    private VerifiedAadhaarDemographics verifyAadhaarOtp(LoginV2Request request, String refId, String rawAadhaar, String otp) {
        ensureOtpAttemptsNotExceeded(refId);
        VerifiedAadhaarDemographics mockResult = tryMockAadhaarVerification(refId, rawAadhaar, otp);
        if (mockResult != null) {
            return mockResult;
        }
        try {
            VerifiedAadhaarDemographics verified = invokeAadhaarVerificationAdapter(request, refId, rawAadhaar, otp);
            if (verified != null) {
                return verified;
            }
        } catch (CustomException ce) {
            throw ce;
        } catch (Exception e) {
            recordFailedOtpAttempt(refId);
            log.error("[AADHAAR-AUTH-STRATEGY] External identity provider call failed ({}: {}). Failing closed.",
                    e.getClass().getSimpleName(), e.getMessage(), e);
            throw new CustomException(UserConstants.ERROR_AADHAAR_VERIFICATION_FAILED, UserConstants.MSG_AADHAAR_VERIFICATION_REJECTED);
        }
        recordFailedOtpAttempt(refId);
        throw new CustomException(UserConstants.ERROR_AADHAAR_VERIFY_ERROR, UserConstants.MSG_AADHAAR_VERIFY_PROVIDER_ERROR);
    }

    private void ensureOtpAttemptsNotExceeded(String refId) {
        if (StringUtils.isBlank(refId)) {
            return;
        }
        int currentAttempts = otpAttemptsByRefId.getOrDefault(refId, 0);
        if (currentAttempts >= getMaxOtpAttempts()) {
            log.error("[AADHAAR-AUTH-STRATEGY] Locked transaction: refId {} exceeded max invalid OTP attempts ({})",
                    MaskUtils.maskIdentifier(refId), getMaxOtpAttempts());
            throw new CustomException(UserConstants.ERROR_MAX_OTP_ATTEMPTS_EXCEEDED, UserConstants.MSG_MAX_OTP_ATTEMPTS_EXCEEDED);
        }
    }

    private VerifiedAadhaarDemographics tryMockAadhaarVerification(String refId, String rawAadhaar, String otp) {
        boolean fixedOtpMatch = isFixedOTPEnabled() && StringUtils.isNotBlank(getFixedOTPPassword()) && getFixedOTPPassword().equals(otp);
        boolean mockGateway = userConfiguration != null && Boolean.TRUE.equals(userConfiguration.getAadhaarGatewayMockEnabled());
        if (!fixedOtpMatch && !mockGateway) {
            return null;
        }
        log.info(fixedOtpMatch
                ? "[AADHAAR-AUTH-STRATEGY] Fixed OTP matched. Producing verified dummy demographic payload."
                : "[AADHAAR-AUTH-STRATEGY] Aadhaar mock mode enabled. Producing verified dummy demographic payload.");
        clearOtpAttempts(refId);
        return createMockDemographics(rawAadhaar, refId);
    }

    private void clearOtpAttempts(String refId) {
        if (StringUtils.isNotBlank(refId)) {
            otpAttemptsByRefId.remove(refId);
        }
    }

    private VerifiedAadhaarDemographics invokeAadhaarVerificationAdapter(LoginV2Request request, String refId,
                                                                           String rawAadhaar, String otp) throws Exception {
        String host = getRequesterServiceHost();
        String endpoint = getRequesterVerifyEndpoint();
        String url = host.endsWith("/") ? host + endpoint : host + "/" + endpoint;

        Map<String, Object> reqBody = new HashMap<>();
        reqBody.put(UserConstants.JSON_KEY_REQUEST_INFO, request.getRequestInfo());
        reqBody.put(UserConstants.JSON_KEY_TXN_ID, refId);
        reqBody.put(UserConstants.JSON_KEY_REFERENCE_ID, refId);
        reqBody.put(UserConstants.JSON_KEY_OTP, otp);
        reqBody.put(UserConstants.PARAM_TENANT_ID, request.getTenantId());
        reqBody.put(UserConstants.JSON_KEY_IS_RESYNC, false);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(reqBody, headers);

        log.info("[AADHAAR-AUTH-STRATEGY] Invoking identity verification adapter at URL: {}", url);
        ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            return null;
        }
        JsonNode root = objectMapper.readTree(response.getBody());
        boolean isVerified = root.path(UserConstants.JSON_KEY_IS_VERIFIED).asBoolean(false);
        if (!isVerified) {
            recordFailedOtpAttempt(refId);
            log.error("[AADHAAR-AUTH-STRATEGY] Identity provider reported verification unsuccessful");
            throw new CustomException(UserConstants.ERROR_AADHAAR_VERIFICATION_FAILED, UserConstants.MSG_AADHAAR_VERIFICATION_REJECTED);
        }
        clearOtpAttempts(refId);
        return parseVerifiedDemographics(root, rawAadhaar);
    }

    private VerifiedAadhaarDemographics parseVerifiedDemographics(JsonNode root, String rawAadhaar) {
        String maskedAadhaar = root.path(UserConstants.JSON_KEY_MASKED_AADHAAR).asText(MaskUtils.maskAadhaar(rawAadhaar));
        JsonNode demoNode = root.path(UserConstants.JSON_KEY_DEMOGRAPHICS);
        String name = demoNode.hasNonNull(UserConstants.JSON_KEY_NAME)
                ? demoNode.path(UserConstants.JSON_KEY_NAME).asText()
                : root.path(UserConstants.JSON_KEY_NAME).asText(null);
        String genderStr = demoNode.hasNonNull(UserConstants.JSON_KEY_GENDER)
                ? demoNode.path(UserConstants.JSON_KEY_GENDER).asText()
                : root.path(UserConstants.JSON_KEY_GENDER).asText(null);
        String dobStr = demoNode.hasNonNull(UserConstants.JSON_KEY_DOB)
                ? demoNode.path(UserConstants.JSON_KEY_DOB).asText()
                : root.path(UserConstants.JSON_KEY_DOB).asText(null);
        String mobileStr = readVerifiedMobile(demoNode, root);
        String fullAadhaar = AadhaarNumberUtils.normalizeToTwelveDigits(rawAadhaar);
        return VerifiedAadhaarDemographics.builder()
                .fullAadhaarNumber(fullAadhaar)
                .maskedAadhaar(maskedAadhaar)
                .name(name)
                .gender(parseGender(genderStr))
                .dob(parseDob(dobStr))
                .mobileNumber(mobileStr)
                .build();
    }

    /**
     * Tracks failed OTP verification attempts per reference ID.
     * When attempts reach {@code maxOtpAttempts}, locks the session.
     *
     * @param refId the transaction reference ID
     * @throws CustomException if max attempts are exceeded
     */
    private void recordFailedOtpAttempt(String refId) {
        if (StringUtils.isNotBlank(refId)) {
            int attempts = otpAttemptsByRefId.compute(refId, (k, v) -> (v == null ? 1 : v + 1));
            if (attempts >= getMaxOtpAttempts()) {
                log.error("[AADHAAR-AUTH-STRATEGY] refId {} reached max invalid OTP attempts ({}). Invaliding and locking transaction.",
                        MaskUtils.maskIdentifier(refId), getMaxOtpAttempts());
                throw new CustomException(UserConstants.ERROR_MAX_OTP_ATTEMPTS_EXCEEDED, UserConstants.MSG_MAX_OTP_ATTEMPTS_EXCEEDED);
            }
        }
    }

    /**
     * Generates a simulated verified demographic payload for local development and testing
     * by pulling sequentially from the 500+ mock citizen personas dataset.
     *
     * @param rawAadhaar plain Aadhaar number
     * @param refId      transaction reference ID
     * @return simulated verified demographics containing sequential citizen persona
     */
    private VerifiedAadhaarDemographics createMockDemographics(String rawAadhaar, String refId) {
        String masked = MaskUtils.maskAadhaar(rawAadhaar);
        if (StringUtils.isBlank(masked)) {
            masked = "XXXXXXXX" + (StringUtils.isNotBlank(refId) && refId.length() >= 4
                    ? refId.substring(refId.length() - 4) : "1234");
        }
        String fullAadhaar = AadhaarNumberUtils.normalizeToTwelveDigits(rawAadhaar);
        // Fix for PR Comment #16 (MockAadhaarRecordService.java:144):
        // Deterministically select mock citizen persona based on Aadhaar number hash.
        String aadhaarKey = resolveAadhaarLookupKey(fullAadhaar, rawAadhaar, refId);
        MockCitizenRecord record = MockAadhaarRecordService.getRecordForAadhaar(aadhaarKey);
        Gender gender = UserConstants.GENDER_FEMALE_CODE.equalsIgnoreCase(record.getGender()) ? Gender.FEMALE : Gender.MALE;
        Date dob = parseDob(record.getDob() != null ? record.getDob() : UserConstants.DEFAULT_MOCK_DOB);
        return VerifiedAadhaarDemographics.builder()
                .fullAadhaarNumber(fullAadhaar)
                .maskedAadhaar(masked)
                .name(record.getName())
                .gender(gender)
                .dob(dob)
                .mobileNumber(null)
                .build();
    }

    /**
     * Resolves an existing citizen account matching either the unique Aadhaar number or an unverified
     * citizen on the mobile number who has no Aadhaar linked yet.
     * Respects the edge case where multiple family members share the same mobile number with different Aadhaar cards.
     *
     * @param fullAadhaarTwelve verified 12-digit Aadhaar number
     * @param mobileNumber     citizen 10-digit mobile number
     * @param stateTenant      state-level tenant ID
     * @param requestInfo      request info for decryption
     * @return matched {@link User} entity or null to trigger new profile auto-creation
     */
    private User findExistingUser(String fullAadhaarTwelve, String mobileNumber, String stateTenant, RequestInfo requestInfo) {
        if (StringUtils.isBlank(fullAadhaarTwelve)) {
            return null;
        }
        User matchedOnMobile = findExistingUserByMobileAndAadhaar(mobileNumber, fullAadhaarTwelve, stateTenant, requestInfo);
        if (matchedOnMobile != null) {
            return matchedOnMobile;
        }
        return findExistingUserByAadhaarCriteria(fullAadhaarTwelve, stateTenant, requestInfo);
    }

    private User findExistingUserByMobileAndAadhaar(String mobileNumber, String fullAadhaarTwelve, String stateTenant,
                                                    RequestInfo requestInfo) {
        if (StringUtils.isBlank(mobileNumber)) {
            return null;
        }
        List<User> matchedUsers = findUsersByMobile(mobileNumber, stateTenant, requestInfo);
        if (CollectionUtils.isEmpty(matchedUsers)) {
            return null;
        }
        for (User u : matchedUsers) {
            if (AadhaarNumberUtils.sameTwelveDigits(u.getAadhaarNumber(), fullAadhaarTwelve)) {
                ensureActiveCitizen(u.getUuid(), u.getActive());
                return u;
            }
        }
        boolean allInactive = matchedUsers.stream().allMatch(u -> !Boolean.TRUE.equals(u.getActive()));
        if (allInactive) {
            log.error("[AADHAAR-AUTH-STRATEGY] All citizen accounts for mobile {} are inactive", MaskUtils.maskMobile(mobileNumber));
            throw new CustomException(UserConstants.ERROR_ACCOUNT_INACTIVE, UserConstants.MSG_ACCOUNT_INACTIVE);
        }
        return null;
    }

    private User findExistingUserByAadhaarCriteria(String fullAadhaarTwelve, String stateTenant, RequestInfo requestInfo) {
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .aadhaarNumber(fullAadhaarTwelve)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build();
        try {
            UserSearchCriteria encCriteria = (encryptionDecryptionUtil != null)
                    ? encryptionDecryptionUtil.encryptObject(criteria, UserConstants.USER_ENCRYPTION_KEY, UserSearchCriteria.class)
                    : criteria;
            List<User> users = userRepository.findAll(encCriteria != null ? encCriteria : criteria);
            if (CollectionUtils.isEmpty(users)) {
                return null;
            }
            List<User> decrypted = (encryptionDecryptionUtil != null)
                    ? encryptionDecryptionUtil.decryptObject(users, UserConstants.USER_SELF_ENCRYPTION_KEY, User.class, requestInfo)
                    : users;
            List<User> resultList = !CollectionUtils.isEmpty(decrypted) ? decrypted : users;
            for (User u : resultList) {
                ensureActiveCitizen(u.getUuid(), u.getActive());
                if (AadhaarNumberUtils.sameTwelveDigits(u.getAadhaarNumber(), fullAadhaarTwelve)) {
                    return u;
                }
            }
        } catch (CustomException ce) {
            throw ce;
        } catch (Exception e) {
            log.warn("[AADHAAR-AUTH-STRATEGY] Error querying by Aadhaar: {}", e.getMessage());
        }
        return null;
    }

    /**
     * Finds active citizen accounts matching the specified mobile number within the state-level tenant.
     *
     * @param mobileNumber citizen mobile number
     * @param stateTenant  state-level tenant ID
     * @param requestInfo  incoming request metadata
     * @return list of matching active citizen users
     */
    private List<User> findUsersByMobile(String mobileNumber, String stateTenant, RequestInfo requestInfo) {
        Map<String, User> userMap = new LinkedHashMap<>();
        mergeCitizensByCriteria(userMap, UserSearchCriteria.builder()
                .mobileNumber(mobileNumber)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build(), "mobile");
        mergeCitizensByCriteria(userMap, UserSearchCriteria.builder()
                .userName(mobileNumber)
                .tenantId(stateTenant)
                .type(UserType.CITIZEN)
                .build(), "userName");
        if (userMap.isEmpty()) {
            return Collections.emptyList();
        }
        return decryptCitizenList(new ArrayList<>(userMap.values()), requestInfo);
    }

    private void mergeCitizensByCriteria(Map<String, User> userMap, UserSearchCriteria criteria, String queryLabel) {
        try {
            UserSearchCriteria encCriteria = (encryptionDecryptionUtil != null)
                    ? encryptionDecryptionUtil.encryptObject(criteria, UserConstants.USER_ENCRYPTION_KEY, UserSearchCriteria.class)
                    : criteria;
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
            log.warn("[AADHAAR-AUTH-STRATEGY] Error querying by {}: {}", queryLabel, e.getMessage());
        }
    }

    private List<User> decryptCitizenList(List<User> encryptedList, RequestInfo requestInfo) {
        try {
            if (encryptionDecryptionUtil != null) {
                List<User> decryptedList = encryptionDecryptionUtil.decryptObject(
                        encryptedList, UserConstants.USER_SELF_ENCRYPTION_KEY, User.class, requestInfo);
                if (!CollectionUtils.isEmpty(decryptedList)) {
                    return decryptedList;
                }
            }
        } catch (Exception e) {
            log.warn("[AADHAAR-AUTH-STRATEGY] Decryption failed, using raw models: {}", e.getMessage());
        }
        return encryptedList;
    }


    /**
     * Parses gender string into {@link Gender} enum.
     *
     * @param g gender code (M/F/T/O)
     * @return resolved {@link Gender} enum
     */
    private Gender parseGender(String g) {
        if (StringUtils.isBlank(g)) return null;
        String val = g.trim().toUpperCase();
        if (val.startsWith("M")) return Gender.MALE;
        if (val.startsWith("F")) return Gender.FEMALE;
        return Gender.OTHERS;
    }

    /**
     * Parses date of birth string across standard Indian and ISO formats.
     *
     * @param dobStr date string representation
     * @return parsed {@link Date} or null if unparseable
     */
    private Date parseDob(String dobStr) {
        if (StringUtils.isBlank(dobStr)) return null;
        String[] patterns = {"yyyy-MM-dd", "dd-MM-yyyy", "dd/MM/yyyy", "yyyy"};
        for (String pattern : patterns) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(pattern);
                sdf.setLenient(false);
                return sdf.parse(dobStr.trim());
            } catch (Exception ignored) {
                log.trace("[AADHAAR-AUTH-STRATEGY] DOB parse attempt with pattern {} failed for value: {}", pattern, dobStr);
            }
        }
        return null;
    }

    /**
     * Resolves state-level tenant identifier from ULB tenant.
     *
     * @param tenantId input tenant string
     * @return state-level tenant code
     */
    private String resolveStateTenant(String tenantId) {
        if (isRoleStateLevel() && StringUtils.isNotBlank(tenantId) && tenantId.contains(".")) {
            return tenantId.split("\\.")[0];
        }
        return tenantId;
    }

    /**
     * Generates a unique 10-digit Indian mobile number that does not exist in eg_user database.
     *
     * @param stateTenant state tenant ID
     * @param requestInfo request context
     * @return unique 10-digit mobile number
     */
    private String generateUniqueRandomMobile(String stateTenant, RequestInfo requestInfo) {
        for (int i = 0; i < 5; i++) {
            String candidate = AadhaarNumberUtils.generateRandomIndianMobileNumber();
            if (!isMobileInDatabase(candidate, stateTenant, requestInfo)) {
                log.info("[AADHAAR-AUTH-STRATEGY] Generated unique random mobile number for verified citizen creation: {}",
                        MaskUtils.maskMobile(candidate));
                return candidate;
            }
        }
        return AadhaarNumberUtils.generateRandomIndianMobileNumber();
    }

    /**
     * Checks if a candidate mobile number already exists in the database for the given tenant.
     *
     * @param mobile candidate 10-digit mobile number
     * @param stateTenant state tenant identifier
     * @param requestInfo request context
     * @return true if the mobile exists in eg_user, false otherwise
     */
    private boolean isMobileInDatabase(String mobile, String stateTenant, RequestInfo requestInfo) {
        try {
            if (userRepository.isUserPresent(mobile, stateTenant, UserType.CITIZEN)) {
                return true;
            }
            List<User> existing = findUsersByMobile(mobile, stateTenant, requestInfo);
            return !CollectionUtils.isEmpty(existing);
        } catch (Exception e) {
            log.warn("[AADHAAR-AUTH-STRATEGY] Non-blocking: Error checking candidate mobile: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Inner data carrier holding verified citizen demographics extracted from an upstream Aadhaar e-KYC response.
     */
    private static String resolveAadhaarLookupKey(String fullAadhaar, String rawAadhaar, String refId) {
        if (StringUtils.isNotBlank(fullAadhaar)) {
            return fullAadhaar;
        }
        if (StringUtils.isNotBlank(rawAadhaar)) {
            return rawAadhaar;
        }
        return refId;
    }

    private static String resolveProvisionedCitizenName(VerifiedAadhaarDemographics eKyc, LoginV2Request request) {
        if (StringUtils.isNotBlank(eKyc.getName())) {
            return eKyc.getName();
        }
        if (StringUtils.isNotBlank(request.getName())) {
            return request.getName();
        }
        return UserConstants.DEFAULT_CITIZEN_NAME;
    }

    private static String readVerifiedMobile(JsonNode demoNode, JsonNode root) {
        if (demoNode.hasNonNull(UserConstants.JSON_KEY_MOBILE)) {
            return demoNode.path(UserConstants.JSON_KEY_MOBILE).asText();
        }
        if (demoNode.hasNonNull(UserConstants.JSON_KEY_MOBILE_NUMBER)) {
            return demoNode.path(UserConstants.JSON_KEY_MOBILE_NUMBER).asText();
        }
        return root.path(UserConstants.JSON_KEY_MOBILE_NUMBER).asText(null);
    }

    @Getter
    @Setter
    @Builder
    private static class VerifiedAadhaarDemographics {
        private String fullAadhaarNumber;
        private String maskedAadhaar;
        private String name;
        private Gender gender;
        private Date dob;
        private String mobileNumber;
    }
}
