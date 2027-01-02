package org.upyog.family.domain.service.asset;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.persistence.repository.PropertyOtpClient;
import org.upyog.family.persistence.repository.PropertyServiceClient;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.persistence.repository.UserPropertyRepository;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.web.contract.property.UrbanPropertyConsentValidateRequest;
import org.upyog.family.web.contract.property.UrbanPropertyConsentValidateResponse;
import org.upyog.family.web.contract.property.UrbanPropertyInfo;
import org.upyog.family.web.contract.property.UrbanPropertyOtpRequest;
import org.upyog.family.web.contract.property.UrbanPropertyOtpResponse;
import org.upyog.family.web.contract.property.UrbanPropertyOtpVerifyRequest;
import org.upyog.family.web.contract.property.UrbanPropertyOtpVerifyResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Service implementation managing urban property linking, OTP verification lifecycle,
 * and single-use consent token management.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Service
@Slf4j
public class UrbanPropertyServiceImpl implements UrbanPropertyService {

    private final PropertyServiceClient propertyServiceClient;
    private final UserPropertyRepository userPropertyRepository;
    private final UrbanPropertyOtpSessionRegistry sessionRegistry;
    private final UrbanPropertyOwnershipValidator ownershipValidator;
    private final PropertyOtpClient propertyOtpClient;
    private final FamilyConfiguration familyConfiguration;
    private final UserClient userClient;

    /**
     * Constructs {@link UrbanPropertyServiceImpl} with required collaborators as non-null dependencies.
     *
     * @param propertyServiceClient client querying property-services for assessments and owners
     * @param userPropertyRepository repository checking existing property linkages in database
     * @param sessionRegistry registry storing OTP challenges and verified consent tokens
     * @param ownershipValidator validator enforcing ownership capacity and linking rules
     * @param propertyOtpClient client managing OTP dispatch and validation
     * @param familyConfiguration configuration properties for property OTP and consent policies
     * @param userClient optional user client to resolve linked owner mobile numbers from {@code egov-user}
     */
    @Autowired
    public UrbanPropertyServiceImpl(PropertyServiceClient propertyServiceClient,
                                    UserPropertyRepository userPropertyRepository,
                                    UrbanPropertyOtpSessionRegistry sessionRegistry,
                                    UrbanPropertyOwnershipValidator ownershipValidator,
                                    PropertyOtpClient propertyOtpClient,
                                    FamilyConfiguration familyConfiguration,
                                    @Autowired(required = false) UserClient userClient) {
        this.propertyServiceClient = Objects.requireNonNull(propertyServiceClient, AssetConstants.MSG_PROPERTY_SERVICE_CLIENT_REQUIRED);
        this.userPropertyRepository = Objects.requireNonNull(userPropertyRepository, AssetConstants.MSG_USER_PROPERTY_REPOSITORY_REQUIRED);
        this.sessionRegistry = Objects.requireNonNull(sessionRegistry, AssetConstants.MSG_SESSION_REGISTRY_REQUIRED);
        this.ownershipValidator = Objects.requireNonNull(ownershipValidator, AssetConstants.MSG_OWNERSHIP_VALIDATOR_REQUIRED);
        this.propertyOtpClient = Objects.requireNonNull(propertyOtpClient, AssetConstants.MSG_PROPERTY_OTP_CLIENT_REQUIRED);
        this.familyConfiguration = Objects.requireNonNull(familyConfiguration, AssetConstants.MSG_USER_CONFIGURATION_REQUIRED);
        this.userClient = userClient;
    }

    /**
     * Backward-compatible constructor without {@link UserClient}.
     */
    public UrbanPropertyServiceImpl(PropertyServiceClient propertyServiceClient,
                                    UserPropertyRepository userPropertyRepository,
                                    UrbanPropertyOtpSessionRegistry sessionRegistry,
                                    UrbanPropertyOwnershipValidator ownershipValidator,
                                    PropertyOtpClient propertyOtpClient,
                                    FamilyConfiguration familyConfiguration) {
        this(propertyServiceClient, userPropertyRepository, sessionRegistry, ownershipValidator,
                propertyOtpClient, familyConfiguration, null);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public UrbanPropertyOtpResponse sendUrbanPropertyOtp(UrbanPropertyOtpRequest request) {
        if (request == null || StringUtils.isBlank(request.getTenantId()) || StringUtils.isBlank(request.getPropertyId())) {
            throw new CustomException(AssetConstants.ERROR_INVALID_PROPERTY_OTP_REQUEST, AssetConstants.MSG_PROPERTY_SEARCH_MANDATORY_FIELDS);
        }

        String tenantId = request.getTenantId().trim();
        String propertyId = request.getPropertyId().trim();
        RequestInfo requestInfo = request.getRequestInfo();
        String callerUuid = requestInfo != null && requestInfo.getUserInfo() != null ? requestInfo.getUserInfo().getUuid() : null;

        // Rate limiting pre-check on (callerUuid, propertyId) to fail early before downstream searches
        if (!sessionRegistry.isOtpDispatchAllowed(callerUuid, propertyId, null)) {
            log.warn("[URBAN-PROPERTY-SERVICE] Rate limit exceeded for OTP send on property: {} by caller: {}", propertyId, callerUuid);
            throw new CustomException(AssetConstants.ERROR_OTP_RATE_LIMIT_EXCEEDED, AssetConstants.MSG_OTP_RATE_LIMIT_EXCEEDED);
        }

        log.info("[URBAN-PROPERTY-SERVICE] Validating property ownership and linkage before sending OTP for ID: {}", propertyId);

        // Use system request info for property service search so owner mobile is unmasked
        RequestInfo systemRequestInfo = createSystemRequestInfo(requestInfo);
        UrbanPropertyInfo property = propertyServiceClient.fetchPropertyById(tenantId, propertyId, systemRequestInfo);
        if (property == null) {
            throw new CustomException(AssetConstants.ERROR_PROPERTY_NOT_FOUND, AssetConstants.MSG_URBAN_PROPERTY_NOT_FOUND_PREFIX + propertyId);
        }

        List<Map<String, Object>> linkedUsers = loadLinkedUsers(tenantId, propertyId, requestInfo);

        // Enforce ownership rules and resolve destination owner contact via validator (SRP)
        String targetOwnerMobile = ownershipValidator.validateAndResolveTargetOwnerMobile(
                property, linkedUsers, callerUuid, request.getOwnerMobileNumber(), requestInfo);

        // Atomically reserve OTP dispatch slot across (callerUuid, propertyId), destination mobile, and property ceiling
        // Reserve slot BEFORE dispatching OTP to prevent race conditions and concurrent bypass
        if (!sessionRegistry.tryReserveOtpDispatchSlot(callerUuid, propertyId, targetOwnerMobile)) {
            log.warn("[URBAN-PROPERTY-SERVICE] Rate limit exceeded on dispatch slot for property: {}, mobile: {}",
                    propertyId, MaskUtils.maskMobile(targetOwnerMobile));
            throw new CustomException(AssetConstants.ERROR_OTP_RATE_LIMIT_EXCEEDED, AssetConstants.MSG_OTP_RATE_LIMIT_EXCEEDED);
        }

        try {
            // Dispatch OTP via decoupled OTP client (SRP / DIP)
            propertyOtpClient.sendOtp(targetOwnerMobile, tenantId, requestInfo);
        } catch (Exception e) {
            sessionRegistry.releaseOtpDispatchSlot(callerUuid, propertyId, targetOwnerMobile);
            throw e;
        }

        String referenceId = AssetConstants.PREFIX_PROP_REF + UUID.randomUUID().toString().substring(0, 8);
        long ttlMs = familyConfiguration.getPropertyOtpReferenceTtlMs();
        int maxAttempts = familyConfiguration.getPropertyOtpVerifyMaxAttempts();

        // Register challenge in session registry with callerUuid
        sessionRegistry.registerChallenge(referenceId, propertyId, tenantId, targetOwnerMobile, callerUuid, ttlMs, maxAttempts);

        ResponseInfo responseInfo = ResponseInfo.builder().status(AssetConstants.MSG_STATUS_SUCCESSFUL).build();
        return UrbanPropertyOtpResponse.builder()
                .responseInfo(responseInfo)
                .referenceId(referenceId)
                .propertyId(propertyId)
                .maskedMobileNumber(MaskUtils.maskMobile(targetOwnerMobile))
                .message(AssetConstants.MSG_OTP_SENT_SUCCESS)
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public UrbanPropertyOtpVerifyResponse verifyUrbanPropertyOtp(UrbanPropertyOtpVerifyRequest request) {
        if (request == null || StringUtils.isBlank(request.getPropertyId())
                || StringUtils.isBlank(request.getReferenceId()) || StringUtils.isBlank(request.getOtp())) {
            throw new CustomException(AssetConstants.ERROR_INVALID_OTP_VERIFY_REQUEST, AssetConstants.MSG_OTP_VERIFY_MANDATORY_FIELDS);
        }

        String tenantId = request.getTenantId() != null ? request.getTenantId().trim() : "";
        String propertyId = request.getPropertyId().trim();
        String referenceId = request.getReferenceId().trim();
        String submittedOtp = request.getOtp().trim();

        log.info("[URBAN-PROPERTY-SERVICE] Verifying OTP for reference: {}, property: {}",
                MaskUtils.maskIdentifier(referenceId), propertyId);

        UrbanPropertyOtpSessionRegistry.OtpChallenge challenge =
                sessionRegistry.resolveActiveChallenge(referenceId, propertyId, tenantId);
        if (challenge == null) {
            log.warn("[URBAN-PROPERTY-SERVICE] No active OTP challenge found or session expired for reference: {}",
                    MaskUtils.maskIdentifier(referenceId));
            throw new CustomException(AssetConstants.ERROR_INVALID_OTP_SESSION, AssetConstants.MSG_INVALID_OTP_SESSION);
        }

        boolean otpValid = propertyOtpClient.validateOtp(
                challenge.getMobileNumber(), submittedOtp, tenantId, request.getRequestInfo());

        if (!otpValid) {
            int attempts = sessionRegistry.recordFailedAttempt(referenceId);
            if (attempts >= challenge.getMaxAttempts() || challenge.isExhausted()) {
                sessionRegistry.invalidateChallenge(referenceId);
                log.warn("[URBAN-PROPERTY-SERVICE] Reference {} exhausted max OTP attempts", MaskUtils.maskIdentifier(referenceId));
                throw new CustomException(AssetConstants.ERROR_MAX_OTP_ATTEMPTS_EXCEEDED,
                        AssetConstants.MSG_MAX_OTP_ATTEMPTS_EXCEEDED);
            }
            throw new CustomException(AssetConstants.ERROR_INVALID_OTP, AssetConstants.MSG_INVALID_OTP_ENTERED);
        }

        // OTP Verified successfully! Invalidate challenge session
        sessionRegistry.invalidateChallenge(referenceId);

        // Generate verified consent token bound to callerUuid and tenantId
        String consentToken = AssetConstants.PREFIX_PROP_CONSENT + UUID.randomUUID();
        long ttlMs = familyConfiguration.getPropertyConsentTokenTtlMs();
        long expiresAt = System.currentTimeMillis() + ttlMs;

        sessionRegistry.registerConsentToken(consentToken, propertyId, tenantId, challenge.getMobileNumber(),
                null, challenge.getCallerUuid(), ttlMs);

        ResponseInfo responseInfo = ResponseInfo.builder().status(AssetConstants.MSG_STATUS_SUCCESSFUL).build();
        return UrbanPropertyOtpVerifyResponse.builder()
                .responseInfo(responseInfo)
                .verified(true)
                .propertyConsentToken(consentToken)
                .propertyId(propertyId)
                .tenantId(tenantId)
                .expiresAt(expiresAt)
                .message(AssetConstants.MSG_PROPERTY_OWNERSHIP_VERIFIED_SUCCESS)
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public UrbanPropertyConsentValidateResponse validateConsentToken(UrbanPropertyConsentValidateRequest request) {
        if (request == null || StringUtils.isBlank(request.getPropertyId())) {
            throw new CustomException(AssetConstants.ERROR_INVALID_CONSENT_VALIDATE_REQUEST, AssetConstants.MSG_PROPERTY_ID_MANDATORY);
        }
        boolean valid = validatePropertyConsentToken(request.getPropertyId(), request.getConsentToken());
        ResponseInfo responseInfo = ResponseInfo.builder().status(AssetConstants.MSG_STATUS_SUCCESSFUL).build();
        return UrbanPropertyConsentValidateResponse.builder()
                .responseInfo(responseInfo)
                .valid(valid)
                .propertyId(request.getPropertyId())
                .message(valid ? AssetConstants.MSG_CONSENT_TOKEN_VALID : AssetConstants.MSG_CONSENT_TOKEN_INVALID)
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean validatePropertyConsentToken(String propertyId, String consentToken) {
        return sessionRegistry.validateConsentToken(propertyId, consentToken);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean consumeConsentToken(String propertyId, String consentToken, String callerUuid, String tenantId) {
        if (StringUtils.isBlank(propertyId) || StringUtils.isBlank(consentToken)) {
            return false;
        }

        // 1. Consume the token from registry (validates callerUuid and tenantId)
        boolean consumed = sessionRegistry.consumeConsentToken(propertyId, consentToken, callerUuid, tenantId);
        if (!consumed) {
            return false;
        }

        // 2. Re-check linking limits at consumption time to prevent race conditions
        try {
            RequestInfo systemRequestInfo = createSystemRequestInfo(null);
            UrbanPropertyInfo property = propertyServiceClient.fetchPropertyById(tenantId, propertyId, systemRequestInfo);
            if (property == null) {
                log.warn("[URBAN-PROPERTY-SERVICE] Property not found during consumption capacity check for property {}", propertyId);
                throw new CustomException(AssetConstants.ERROR_PROPERTY_NOT_FOUND,
                        AssetConstants.MSG_URBAN_PROPERTY_NOT_FOUND_PREFIX + propertyId);
            }
            List<Map<String, Object>> linkedUsers = userPropertyRepository.findActiveLinkedUsersForUrbanProperty(tenantId, propertyId);
            int linkedCount = linkedUsers != null ? linkedUsers.size() : 0;
            int totalOwners = property.getOwners() != null ? property.getOwners().size() : 1;
            if (!ownershipValidator.isEligibleForLinking(property.getOwnershipCategory(), totalOwners, linkedCount)) {
                log.warn("[URBAN-PROPERTY-SERVICE] Linking capacity exceeded at consumption time for property {}", propertyId);
                throw new CustomException(AssetConstants.ERROR_PROPERTY_LINKING_LIMIT_EXCEEDED,
                        AssetConstants.MSG_PROPERTY_LINKING_LIMIT_EXCEEDED + propertyId);
            }
        } catch (CustomException ce) {
            throw ce;
        } catch (Exception e) {
            log.error("[URBAN-PROPERTY-SERVICE] Error checking linking capacity at consumption for property {}: {}",
                    propertyId, e.getMessage(), e);
            throw new CustomException(AssetConstants.ERROR_PROPERTY_SERVICE_ERROR,
                    "Failed to verify property linking capacity for property: " + propertyId);
        }

        return true;
    }

    private RequestInfo createSystemRequestInfo(RequestInfo callerRequestInfo) {
        String systemRole = familyConfiguration.getPropertyServiceSystemRole();

        User systemUser = User.builder()
                .uuid(AssetConstants.SYSTEM_USER_UUID)
                .type(AssetConstants.USER_TYPE_SYSTEM)
                .roles(Collections.singletonList(Role.builder()
                        .name(systemRole)
                        .code(systemRole)
                        .build()))
                .build();
        return RequestInfo.builder()
                .apiId(callerRequestInfo != null ? callerRequestInfo.getApiId() : AssetConstants.DEFAULT_API_ID)
                .ver(callerRequestInfo != null ? callerRequestInfo.getVer() : AssetConstants.DEFAULT_VER)
                .action(callerRequestInfo != null ? callerRequestInfo.getAction() : AssetConstants.ACTION_SEARCH)
                .did(callerRequestInfo != null ? callerRequestInfo.getDid() : AssetConstants.DEFAULT_DID)
                .key(callerRequestInfo != null ? callerRequestInfo.getKey() : AssetConstants.EMPTY_STRING)
                .msgId(callerRequestInfo != null ? callerRequestInfo.getMsgId() : UUID.randomUUID().toString())
                .userInfo(systemUser)
                .build();
    }

    private List<Map<String, Object>> loadLinkedUsers(String tenantId, String propertyId, RequestInfo requestInfo) {
        List<Map<String, Object>> linkedUsers = userPropertyRepository.findActiveLinkedUsersForUrbanProperty(tenantId, propertyId);
        if (linkedUsers == null) {
            return Collections.emptyList();
        }
        if (!linkedUsers.isEmpty() && userClient != null) {
            enrichLinkedUserMobiles(linkedUsers, requestInfo);
        }
        return linkedUsers;
    }

    private void enrichLinkedUserMobiles(List<Map<String, Object>> linkedUsers, RequestInfo requestInfo) {
        List<String> uuidsToFetch = linkedUsers.stream()
                .filter(row -> row.get(AssetConstants.PT_JSON_MOBILE_NUMBER) == null
                        && row.get(AssetConstants.JSON_KEY_USER_UUID) instanceof String u
                        && StringUtils.isNotBlank(u))
                .map(row -> String.valueOf(row.get(AssetConstants.JSON_KEY_USER_UUID)))
                .distinct()
                .toList();
        if (uuidsToFetch.isEmpty()) {
            return;
        }
        Map<String, CitizenProfile> profiles = userClient.searchUsersByUuids(uuidsToFetch, requestInfo);
        if (profiles == null || profiles.isEmpty()) {
            return;
        }
        for (Map<String, Object> row : linkedUsers) {
            if (row.get(AssetConstants.PT_JSON_MOBILE_NUMBER) == null) {
                Object uuidObj = row.get(AssetConstants.JSON_KEY_USER_UUID);
                if (uuidObj != null) {
                    CitizenProfile profile = profiles.get(String.valueOf(uuidObj));
                    if (profile != null && StringUtils.isNotBlank(profile.getMobileNumber())) {
                        row.put(AssetConstants.PT_JSON_MOBILE_NUMBER, profile.getMobileNumber());
                    }
                }
            }
        }
    }
}
