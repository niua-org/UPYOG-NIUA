package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Repository;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.util.RedisSessionStore;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client implementation communicating with UPYOG requester-services-dx for Aadhaar OTP consent verification.
 *
 * <p>Enforces strict fail-closed security:
 * <ul>
 *   <li>Mock tokens (e.g. CONSENT-VERIFIED-, MOCK-OTP-) are strictly rejected unless family.consent.mock.enabled=true.</li>
 *   <li>Calls requester-services-dx /_verifyOtp using referenceId and OTP contract.</li>
 *   <li>Binds the token to the specific member and family aggregate to prevent replay attacks.</li>
 *   <li>Verifies the returned gateway masked Aadhaar against the member's Aadhaar reference.</li>
 *   <li>Never allows fallbacks on HTTP or serialization exceptions.</li>
 * </ul>
 * </p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Repository
@Slf4j
public class RequesterDxClientImpl implements RequesterDxClient {

    private final ServiceRequestRepository serviceRequestRepository;
    private final FamilyConfiguration configuration;
    private final ObjectMapper objectMapper;
    private final RedisSessionStore redisStore;

    /**
     * In-memory fallback replay cache binding consumed consent tokens to citizen and family identities.
     */
    private final Map<String, TokenBinding> consumedTokens = new ConcurrentHashMap<>();

    /**
     * In-memory fallback cache of verified HoF consent tokens issued through family OTP verification.
     */
    private final Map<String, TokenBinding> registeredFamilyConsentTokens = new ConcurrentHashMap<>();

    /**
     * Binding record associating an Aadhaar or HoF token with a member, family, and generation timestamp.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    static class TokenBinding implements Serializable {
        private static final long serialVersionUID = 1L;

        private String memberId;
        private String familyId;
        private long timestamp;
    }

    /**
     * Constructs a RequesterDxClientImpl without Redis (backward-compatible for unit tests).
     *
     * @param serviceRequestRepository HTTP request repository for calls to requester-services-dx
     * @param configuration            family module configuration for endpoints and timeouts
     * @param objectMapper             Jackson ObjectMapper for parsing response payloads
     */
    public RequesterDxClientImpl(ServiceRequestRepository serviceRequestRepository,
                                 FamilyConfiguration configuration,
                                 ObjectMapper objectMapper) {
        this(serviceRequestRepository, configuration, objectMapper, null);
    }

    /**
     * Constructs a RequesterDxClientImpl with ServiceRequestRepository, FamilyConfiguration, ObjectMapper, and optional Redis.
     *
     * @param serviceRequestRepository HTTP request repository for calls to requester-services-dx
     * @param configuration            family module configuration for endpoints and timeouts
     * @param objectMapper             Jackson ObjectMapper for parsing response payloads
     * @param redisTemplate            optional RedisTemplate for distributed consent token storage across pods
     */
    @Autowired
    public RequesterDxClientImpl(ServiceRequestRepository serviceRequestRepository,
                                 FamilyConfiguration configuration,
                                 ObjectMapper objectMapper,
                                 @Autowired(required = false) RedisTemplate<String, Object> redisTemplate) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.configuration = configuration;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.redisStore = new RedisSessionStore(redisTemplate, this.objectMapper, "UPYOG-DX-CLIENT");
    }

    /**
     * Registers a verified Head of Family consent token bound to a target family.
     *
     * @param consentToken the verified consent token string
     * @param familyId     target family identifier
     */
    @Override
    public void registerConsentToken(String consentToken, String familyId) {
        registerConsentToken(consentToken, familyId, null);
    }

    /**
     * Registers a verified Head of Family consent token bound to both a target family and an applicant UUID.
     *
     * @param consentToken  the verified consent token string
     * @param familyId      target family identifier
     * @param applicantUuid citizen user UUID permitted to use this token
     */
    @Override
    public void registerConsentToken(String consentToken, String familyId, String applicantUuid) {
        if (StringUtils.isNotBlank(consentToken)) {
            String key = consentToken.trim();
            TokenBinding binding = new TokenBinding(applicantUuid, familyId, System.currentTimeMillis());
            registeredFamilyConsentTokens.put(key, binding);
            long ttlMs = configuration != null ? configuration.getConsentTokenTtlMs() : 0L;
            if (ttlMs > 0) {
                redisStore.put(consentRedisKey(key), binding, ttlMs);
            }
            log.info("[UPYOG-DX-CLIENT] Registered verified HoF consent token '{}' for family '{}' and applicant '{}'",
                    MaskUtils.maskToken(consentToken), familyId, applicantUuid);
        }
    }

    /**
     * Backward-compatible 3-arg overload forwarding to 5-arg implementation.
     */
    @Override
    public boolean verifyConsentToken(String consentToken, String tenantId, RequestInfo requestInfo) {
        return verifyConsentToken(consentToken, null, null, tenantId, requestInfo);
    }

    /**
     * Verifies an Aadhaar OTP verification consent token with UPYOG requester-services-dx,
     * ensuring strict binding to member identity and family aggregate.
     *
     * @param consentToken        verification token, OTP string, or referenceId:otp payload
     * @param memberUuidOrAadhaar member UUID or Aadhaar reference
     * @param familyId            target family identifier
     * @param tenantId            tenant identifier
     * @param requestInfo         UPYOG request context envelope
     * @return true if consent is valid and verified; false otherwise
     */
    @Override
    public boolean verifyConsentToken(String consentToken,
                                      String memberUuidOrAadhaar,
                                      String familyId,
                                      String tenantId,
                                      RequestInfo requestInfo) {
        if (StringUtils.isBlank(consentToken)) {
            log.warn("[UPYOG-DX-CLIENT] Consent token is blank. Consent validation failed.");
            return false;
        }

        String trimmedToken = consentToken.trim();

        Optional<Boolean> registeredOutcome = verifyRegisteredToken(trimmedToken, memberUuidOrAadhaar, familyId);
        if (registeredOutcome.isPresent()) {
            return registeredOutcome.get();
        }
        Optional<Boolean> mockOutcome = verifyMockToken(trimmedToken, memberUuidOrAadhaar, familyId);
        if (mockOutcome.isPresent()) {
            return mockOutcome.get();
        }

        ParsedConsentToken parsed = parseConsentToken(trimmedToken);
        if (isReplay(parsed.tokenKey())) {
            TokenBinding existingBinding = resolveConsumedToken(parsed.tokenKey());
            log.warn("[UPYOG-DX-CLIENT] Replay attack prevented! Token '{}' was previously consumed for member: '{}', family: '{}'.",
                    MaskUtils.maskToken(parsed.tokenKey()),
                    MaskUtils.maskAadhaar(existingBinding != null ? existingBinding.getMemberId() : null),
                    existingBinding != null ? existingBinding.getFamilyId() : familyId);
            return false;
        }
        return verifyWithDxGateway(parsed, memberUuidOrAadhaar, familyId, requestInfo);
    }

    private Optional<Boolean> verifyMockToken(String trimmedToken, String memberUuidOrAadhaar, String familyId) {
        if (!isMockTokenPrefix(trimmedToken)) {
            return Optional.empty();
        }
        if (Boolean.TRUE.equals(configuration.getMockConsentEnabled())) {
            log.info("[UPYOG-DX-CLIENT] Mock consent mode enabled (family.consent.mock.enabled=true). "
                    + "Accepting mock consent token: '{}' for member: '{}', family: '{}'",
                    MaskUtils.maskToken(trimmedToken), MaskUtils.maskAadhaar(memberUuidOrAadhaar), familyId);
            recordTokenBinding(trimmedToken, memberUuidOrAadhaar, familyId);
            return Optional.of(Boolean.TRUE);
        }
        log.warn("[UPYOG-DX-CLIENT] Security Alert: Mock consent token '{}' rejected. "
                + "Mock consent is disabled (family.consent.mock.enabled=false).", MaskUtils.maskToken(trimmedToken));
        return Optional.of(Boolean.FALSE);
    }

    private boolean isMockTokenPrefix(String trimmedToken) {
        return trimmedToken.startsWith("CONSENT-VERIFIED-")
                || trimmedToken.startsWith("MOCK-OTP-")
                || trimmedToken.startsWith("TXN-MOCK-");
    }

    private ParsedConsentToken parseConsentToken(String trimmedToken) {
        String referenceId = null;
        String otp = null;
        if (trimmedToken.contains(":")) {
            String[] parts = trimmedToken.split(":", 2);
            referenceId = parts[0].trim();
            otp = parts[1].trim();
        } else if (trimmedToken.startsWith("{") && trimmedToken.endsWith("}")) {
            JsonOtpPayload payload = parseJsonOtpPayload(trimmedToken);
            referenceId = payload.referenceId();
            otp = payload.otp();
        }
        if (StringUtils.isBlank(referenceId)) {
            referenceId = trimmedToken;
        }
        String tokenKey = StringUtils.isNotBlank(referenceId) ? referenceId : trimmedToken;
        return new ParsedConsentToken(referenceId, otp, tokenKey);
    }

    private JsonOtpPayload parseJsonOtpPayload(String trimmedToken) {
        try {
            JsonNode root = objectMapper.readTree(trimmedToken);
            String referenceId = null;
            if (root.has(FamilyConstants.JSON_KEY_REFERENCE_ID)) {
                referenceId = root.get(FamilyConstants.JSON_KEY_REFERENCE_ID).asText();
            } else if (root.has(FamilyConstants.JSON_KEY_TXN_ID)) {
                referenceId = root.get(FamilyConstants.JSON_KEY_TXN_ID).asText();
            }
            String otp = root.has(FamilyConstants.JSON_KEY_OTP) ? root.get(FamilyConstants.JSON_KEY_OTP).asText() : null;
            return new JsonOtpPayload(referenceId, otp);
        } catch (Exception e) {
            log.warn("[UPYOG-DX-CLIENT] Failed to parse JSON consent token payload: {}", e.getMessage());
            return new JsonOtpPayload(null, null);
        }
    }

    private boolean isReplay(String tokenKey) {
        return resolveConsumedToken(tokenKey) != null;
    }

    @SuppressWarnings("unchecked")
    private boolean verifyWithDxGateway(ParsedConsentToken parsed, String memberUuidOrAadhaar,
                                        String familyId, RequestInfo requestInfo) {
        HttpEntity<Map<String, Object>> entity = buildDxVerifyRequest(parsed, memberUuidOrAadhaar, requestInfo);
        String url = configuration.getRequesterDxHost() + configuration.getRequesterDxVerifyOtpPath();
        log.info("[UPYOG-DX-CLIENT] Calling requester-services-dx at: {} for referenceId: {}",
                url, MaskUtils.maskIdentifier(parsed.referenceId()));
        try {
            Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(url, entity);
            if (!isVerifiedResponse(response, parsed.referenceId())) {
                return false;
            }
            if (!aadhaarMatchesGateway(response, memberUuidOrAadhaar)) {
                return false;
            }
            recordTokenBinding(parsed.tokenKey(), memberUuidOrAadhaar, familyId);
            log.info("[UPYOG-DX-CLIENT] Successfully validated consent token for referenceId: {}, member: {}, family: {}",
                    MaskUtils.maskIdentifier(parsed.referenceId()), MaskUtils.maskAadhaar(memberUuidOrAadhaar), familyId);
            return true;
        } catch (Exception e) {
            log.error("[UPYOG-DX-CLIENT] requester-services-dx verification call returned error: {}. Consent verification failed (fail-closed).",
                    e.getMessage(), e);
            return false;
        }
    }

    private HttpEntity<Map<String, Object>> buildDxVerifyRequest(ParsedConsentToken parsed,
                                                                 String memberUuidOrAadhaar,
                                                                 RequestInfo requestInfo) {
        if (configuration == null || StringUtils.isBlank(configuration.getRequesterDxHost())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_REQUESTER_DX_HOST_NOT_CONFIGURED);
        }
        if (StringUtils.isBlank(configuration.getRequesterDxVerifyOtpPath())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_REQUESTER_DX_VERIFY_PATH_NOT_CONFIGURED);
        }
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        requestBody.put(FamilyConstants.JSON_KEY_REFERENCE_ID, parsed.referenceId());
        if (StringUtils.isNotBlank(parsed.otp())) {
            requestBody.put(FamilyConstants.JSON_KEY_OTP, parsed.otp());
        }
        putMemberIdentity(requestBody, memberUuidOrAadhaar);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(requestBody, headers);
    }

    private void putMemberIdentity(Map<String, Object> requestBody, String memberUuidOrAadhaar) {
        if (StringUtils.isBlank(memberUuidOrAadhaar)) {
            return;
        }
        requestBody.put(FamilyConstants.JSON_KEY_USER_UUID, memberUuidOrAadhaar);
        if (memberUuidOrAadhaar.matches("^[2-9]\\d{11}$")) {
            requestBody.put(FamilyConstants.JSON_KEY_AADHAAR_NUMBER, memberUuidOrAadhaar);
        }
    }

    private boolean isVerifiedResponse(Map<String, Object> response, String referenceId) {
        if (response == null || !response.containsKey(FamilyConstants.JSON_KEY_IS_VERIFIED)) {
            log.warn("[UPYOG-DX-CLIENT] requester-services-dx returned invalid or empty verification response for referenceId: {}",
                    MaskUtils.maskIdentifier(referenceId));
            return false;
        }
        Object isVerifiedObj = response.get(FamilyConstants.JSON_KEY_IS_VERIFIED);
        boolean isVerified = Boolean.TRUE.equals(isVerifiedObj) || "true".equalsIgnoreCase(String.valueOf(isVerifiedObj));
        if (!isVerified) {
            log.warn("[UPYOG-DX-CLIENT] requester-services-dx reported isVerified=false for referenceId: {}",
                    MaskUtils.maskIdentifier(referenceId));
        }
        return isVerified;
    }

    private boolean aadhaarMatchesGateway(Map<String, Object> response, String memberUuidOrAadhaar) {
        Object maskedAadhaarObj = response.get(FamilyConstants.JSON_KEY_MASKED_AADHAAR);
        String responseMaskedAadhaar = maskedAadhaarObj != null ? String.valueOf(maskedAadhaarObj) : null;
        if (StringUtils.isBlank(memberUuidOrAadhaar) || StringUtils.isBlank(responseMaskedAadhaar)) {
            return true;
        }
        if (memberUuidOrAadhaar.matches("^[2-9]\\d{11}$")) {
            String expectedLast4 = memberUuidOrAadhaar.substring(8);
            if (!responseMaskedAadhaar.endsWith(expectedLast4)) {
                log.error("[UPYOG-DX-CLIENT] Aadhaar mismatch: Gateway returned masked Aadhaar '{}', but member Aadhaar ends with '{}'",
                        responseMaskedAadhaar, expectedLast4);
                return false;
            }
            return true;
        }
        if (memberUuidOrAadhaar.matches("^\\d{4}$") && !responseMaskedAadhaar.endsWith(memberUuidOrAadhaar)) {
            log.error("[UPYOG-DX-CLIENT] Aadhaar 4-digit suffix mismatch: Gateway returned '{}', expected '{}'",
                    responseMaskedAadhaar, memberUuidOrAadhaar);
            return false;
        }
        return true;
    }

    private record ParsedConsentToken(String referenceId, String otp, String tokenKey) {
    }

    private record JsonOtpPayload(String referenceId, String otp) {
    }

    private Optional<Boolean> verifyRegisteredToken(String trimmedToken, String memberUuidOrAadhaar, String familyId) {
        RedisSessionStore.ReadResult<TokenBinding> redisResult =
                redisStore.get(consentRedisKey(trimmedToken), TokenBinding.class);
        TokenBinding registeredBinding = redisResult.getValue();
        if (registeredBinding == null) {
            if (!redisResult.isQueried()) {
                registeredBinding = registeredFamilyConsentTokens.get(trimmedToken);
            } else {
                registeredFamilyConsentTokens.remove(trimmedToken);
            }
        }
        if (registeredBinding == null) {
            return Optional.empty();
        }
        if (configuration == null) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_FAMILY_CONFIGURATION_REQUIRED);
        }
        long ttlMs = configuration.getConsentTokenTtlMs();
        long elapsed = System.currentTimeMillis() - registeredBinding.getTimestamp();
        if (elapsed > ttlMs) {
            registeredFamilyConsentTokens.remove(trimmedToken);
            redisStore.delete(consentRedisKey(trimmedToken));
            log.warn("[UPYOG-DX-CLIENT] Registered consent token expired after {} ms (TTL limit: {} ms) for family '{}'",
                    elapsed, ttlMs, familyId);
            return Optional.of(Boolean.FALSE);
        }
        if (StringUtils.isNotBlank(familyId) && StringUtils.isNotBlank(registeredBinding.getFamilyId())
                && !registeredBinding.getFamilyId().equals(familyId)) {
            log.warn("[UPYOG-DX-CLIENT] Registered consent token family mismatch: token bound to '{}', requested family '{}'",
                    registeredBinding.getFamilyId(), familyId);
            return Optional.of(Boolean.FALSE);
        }
        if (StringUtils.isNotBlank(registeredBinding.getMemberId()) && StringUtils.isNotBlank(memberUuidOrAadhaar)
                && !registeredBinding.getMemberId().equals(memberUuidOrAadhaar)) {
            log.warn("[UPYOG-DX-CLIENT] Registered consent token applicant mismatch: token bound to applicant '{}', requested member '{}'",
                    MaskUtils.maskIdentifier(registeredBinding.getMemberId()), MaskUtils.maskIdentifier(memberUuidOrAadhaar));
            return Optional.of(Boolean.FALSE);
        }

        // Atomically consume single-use token in Redis (and local cache) to prevent concurrent replay
        RedisSessionStore.ReadResult<TokenBinding> deleted =
                redisStore.getAndDelete(consentRedisKey(trimmedToken), TokenBinding.class);
        registeredFamilyConsentTokens.remove(trimmedToken);
        if (deleted.isQueried() && deleted.getValue() == null) {
            return Optional.of(Boolean.FALSE);
        }

        log.info("[UPYOG-DX-CLIENT] Token '{}' successfully verified and consumed for family '{}'",
                MaskUtils.maskToken(trimmedToken), familyId);
        recordTokenBinding(trimmedToken, memberUuidOrAadhaar, familyId);
        return Optional.of(Boolean.TRUE);
    }

    private TokenBinding resolveConsumedToken(String tokenKey) {
        RedisSessionStore.ReadResult<TokenBinding> redisResult =
                redisStore.get(consumedRedisKey(tokenKey), TokenBinding.class);
        if (redisResult.getValue() != null) {
            return redisResult.getValue();
        }
        return !redisResult.isQueried() ? consumedTokens.get(tokenKey) : null;
    }

    /**
     * Records token consumption binding to member and family to prevent replay attacks.
     *
     * @param tokenKey unique token cache key
     * @param memberId member UUID or Aadhaar reference
     * @param familyId target family identifier
     */
    private void recordTokenBinding(String tokenKey, String memberId, String familyId) {
        if (StringUtils.isNotBlank(tokenKey)) {
            TokenBinding binding = new TokenBinding(memberId, familyId, System.currentTimeMillis());
            consumedTokens.put(tokenKey, binding);
            long ttlMs = configuration != null
                    ? Math.max(configuration.getConsentTokenTtlMs(), configuration.getConsumedReplayTtlMs())
                    : 0L;
            if (ttlMs > 0) {
                redisStore.put(consumedRedisKey(tokenKey), binding, ttlMs);
            }
        }
    }

    private String consentRedisKey(String token) {
        return FamilyConstants.REDIS_FAMILY_CONSENT_TOKEN_PREFIX + token;
    }

    private String consumedRedisKey(String tokenKey) {
        return FamilyConstants.REDIS_FAMILY_CONSUMED_CONSENT_PREFIX + tokenKey;
    }
}
