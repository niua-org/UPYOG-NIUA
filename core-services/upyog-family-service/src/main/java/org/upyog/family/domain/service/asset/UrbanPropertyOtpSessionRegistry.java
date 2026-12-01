package org.upyog.family.domain.service.asset;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.MaskUtils;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe in-memory session registry managing Urban Property OTP challenges,
 * multi-dimensional rate-limiting, and single-use verified property consent tokens.
 */
@Component
@Slf4j
public class UrbanPropertyOtpSessionRegistry {

    private final Map<String, OtpChallenge> activeChallenges = new ConcurrentHashMap<>();
    private final Map<String, VerifiedPropertyConsent> verifiedConsents = new ConcurrentHashMap<>();
    private final Map<String, List<Long>> localOtpSendTimestamps = new ConcurrentHashMap<>();

    /**
     * Stateful challenge metadata representing an active OTP verification attempt for an urban property.
     */
    @Getter
    @Setter
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class OtpChallenge implements Serializable {
        private static final long serialVersionUID = 1L;

        private String referenceId;
        private String propertyId;
        private String tenantId;
        private String mobileNumber;
        private String callerUuid;
        private long expiresAt;
        private int maxAttempts;
        @Builder.Default
        private AtomicInteger failedAttempts = new AtomicInteger(0);

        /**
         * Checks whether this OTP challenge has passed its expiration timestamp.
         *
         * @return true if expired, false otherwise
         */
        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }

        /**
         * Increments and returns the failed verification attempt counter for this challenge.
         *
         * @return updated failed attempt count
         */
        public int recordFailedAttempt() {
            return failedAttempts.incrementAndGet();
        }

        /**
         * Returns the current failed attempt count for this challenge.
         *
         * @return current failed attempt count
         */
        public int getFailedAttemptsCount() {
            return failedAttempts != null ? failedAttempts.get() : 0;
        }

        /**
         * Checks whether failed attempts have reached or exceeded {@code maxAttempts}.
         *
         * @return true if attempts are exhausted, false otherwise
         */
        public boolean isExhausted() {
            return getFailedAttemptsCount() >= maxAttempts;
        }
    }

    /**
     * Stateful consent artifact proving OTP verification for linking a municipal urban property.
     */
    @Getter
    @Setter
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class VerifiedPropertyConsent implements Serializable {
        private static final long serialVersionUID = 1L;

        private String consentToken;
        private String propertyId;
        private String tenantId;
        private String mobileNumber;
        private String ownerUuid;
        private String callerUuid;
        private long verifiedTime;
        private long expiresAt;
        @Builder.Default
        private boolean consumed = false;

        /**
         * Checks whether this consent token has passed its expiration timestamp.
         *
         * @return true if expired, false otherwise
         */
        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }

        /**
         * Marks this consent token as consumed so it cannot be replayed.
         */
        public void markConsumed() {
            this.consumed = true;
        }
    }

    private String getRateLimitCallerKey(String callerUuid, String propertyId) {
        String caller = StringUtils.isNotBlank(callerUuid) ? callerUuid.trim() : "ANONYMOUS";
        String prop = StringUtils.isNotBlank(propertyId) ? propertyId.trim().toUpperCase() : "UNKNOWN";
        return AssetConstants.REDIS_PROP_OTP_RATE_PREFIX + "CALLER:" + caller + ":" + prop;
    }

    private String getRateLimitMobileKey(String mobileNumber) {
        String mobile = StringUtils.isNotBlank(mobileNumber) ? mobileNumber.trim() : "UNKNOWN";
        return AssetConstants.REDIS_PROP_OTP_RATE_PREFIX + "MOBILE:" + mobile;
    }

    private String getRateLimitPropertyKey(String propertyId) {
        String prop = StringUtils.isNotBlank(propertyId) ? propertyId.trim().toUpperCase() : "UNKNOWN";
        return AssetConstants.REDIS_PROP_OTP_RATE_PREFIX + "PROPERTY:" + prop;
    }

    /**
     * Checks whether sending an OTP is within configured caller, mobile, and property rate limits.
     *
     * @param callerUuid   UUID of the caller requesting OTP dispatch
     * @param propertyId   municipal property identifier
     * @param mobileNumber owner mobile number receiving the OTP
     * @return true if OTP dispatch is permitted, false otherwise
     */
    public boolean isOtpDispatchAllowed(String callerUuid, String propertyId, String mobileNumber) {
        if (StringUtils.isBlank(propertyId)) {
            return false;
        }
        String callerKey = getRateLimitCallerKey(callerUuid, propertyId);
        String propKey = getRateLimitPropertyKey(propertyId);
        String mobileKey = StringUtils.isNotBlank(mobileNumber) ? getRateLimitMobileKey(mobileNumber) : null;

        long now = System.currentTimeMillis();
        long windowStart = now - AssetConstants.PROPERTY_OTP_SEND_WINDOW_MS;
        synchronized (localOtpSendTimestamps) {
            if (isOverLimit(callerKey, windowStart, AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_CALLER)) {
                return false;
            }
            if (mobileKey != null && isOverLimit(mobileKey, windowStart, AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_MOBILE)) {
                return false;
            }
            if (isOverLimit(propKey, windowStart, AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_PROPERTY_CEILING)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Checks whether OTP dispatch is allowed for the specified property without caller or mobile scoping.
     *
     * @param propertyId municipal property identifier
     * @return true if dispatch is allowed, false otherwise
     */
    public boolean isOtpDispatchAllowed(String propertyId) {
        return isOtpDispatchAllowed(null, propertyId, null);
    }

    /**
     * Atomically reserves a rate-limit slot across caller, mobile, and property dimensions.
     *
     * @param callerUuid   UUID of the caller requesting OTP dispatch
     * @param propertyId   municipal property identifier
     * @param mobileNumber owner mobile number receiving the OTP
     * @return true if a slot was reserved, false if any limit was exceeded
     */
    public boolean tryReserveOtpDispatchSlot(String callerUuid, String propertyId, String mobileNumber) {
        if (StringUtils.isBlank(propertyId)) {
            return false;
        }
        String callerKey = getRateLimitCallerKey(callerUuid, propertyId);
        String propKey = getRateLimitPropertyKey(propertyId);
        String mobileKey = StringUtils.isNotBlank(mobileNumber) ? getRateLimitMobileKey(mobileNumber) : null;

        long now = System.currentTimeMillis();
        long windowStart = now - AssetConstants.PROPERTY_OTP_SEND_WINDOW_MS;
        synchronized (localOtpSendTimestamps) {
            List<Long> callerTs = localOtpSendTimestamps.computeIfAbsent(callerKey, k -> new ArrayList<>());
            callerTs.removeIf(ts -> ts < windowStart);
            if (callerTs.size() >= AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_CALLER) {
                return false;
            }

            List<Long> mobileTs = null;
            if (mobileKey != null) {
                mobileTs = localOtpSendTimestamps.computeIfAbsent(mobileKey, k -> new ArrayList<>());
                mobileTs.removeIf(ts -> ts < windowStart);
                if (mobileTs.size() >= AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_MOBILE) {
                    return false;
                }
            }

            List<Long> propTs = localOtpSendTimestamps.computeIfAbsent(propKey, k -> new ArrayList<>());
            propTs.removeIf(ts -> ts < windowStart);
            if (propTs.size() >= AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_PROPERTY_CEILING) {
                return false;
            }

            callerTs.add(now);
            if (mobileTs != null) {
                mobileTs.add(now);
            }
            propTs.add(now);
            return true;
        }
    }

    /**
     * Releases the most recently reserved OTP dispatch slot across caller, mobile, and property rate-limit keys.
     *
     * @param callerUuid   UUID of the caller who reserved the slot
     * @param propertyId   municipal property identifier
     * @param mobileNumber owner mobile number
     */
    public void releaseOtpDispatchSlot(String callerUuid, String propertyId, String mobileNumber) {
        if (StringUtils.isBlank(propertyId)) {
            return;
        }
        String callerKey = getRateLimitCallerKey(callerUuid, propertyId);
        String propKey = getRateLimitPropertyKey(propertyId);
        String mobileKey = StringUtils.isNotBlank(mobileNumber) ? getRateLimitMobileKey(mobileNumber) : null;

        synchronized (localOtpSendTimestamps) {
            removeLatestTimestamp(callerKey);
            if (mobileKey != null) {
                removeLatestTimestamp(mobileKey);
            }
            removeLatestTimestamp(propKey);
        }
    }

    /**
     * Records an OTP dispatch event for the specified property without caller or mobile scoping.
     *
     * @param propertyId municipal property identifier
     */
    public void recordOtpDispatch(String propertyId) {
        tryReserveOtpDispatchSlot(null, propertyId, null);
    }

    /**
     * Registers a new OTP challenge session bound to property, tenant, mobile number, and caller.
     *
     * @param referenceId  unique OTP challenge reference identifier
     * @param propertyId   municipal property identifier
     * @param tenantId     tenant identifier
     * @param mobileNumber owner mobile number
     * @param callerUuid   requesting caller UUID
     * @param ttlMs        time-to-live duration in milliseconds
     * @param maxAttempts  maximum allowed verification failures
     */
    public void registerChallenge(String referenceId, String propertyId, String tenantId,
                                  String mobileNumber, String callerUuid, long ttlMs, int maxAttempts) {
        cleanExpiredChallenges();
        long expiresAt = System.currentTimeMillis() + ttlMs;
        OtpChallenge challenge = OtpChallenge.builder()
                .referenceId(referenceId)
                .propertyId(propertyId.trim())
                .tenantId(tenantId.trim())
                .mobileNumber(mobileNumber.trim())
                .callerUuid(callerUuid != null ? callerUuid.trim() : null)
                .expiresAt(expiresAt)
                .maxAttempts(maxAttempts)
                .failedAttempts(new AtomicInteger(0))
                .build();
        activeChallenges.put(referenceId, challenge);
    }

    /**
     * Registers a new OTP challenge session without explicit caller UUID binding.
     *
     * @param referenceId  unique OTP challenge reference identifier
     * @param propertyId   municipal property identifier
     * @param tenantId     tenant identifier
     * @param mobileNumber owner mobile number
     * @param ttlMs        time-to-live duration in milliseconds
     * @param maxAttempts  maximum allowed verification failures
     */
    public void registerChallenge(String referenceId, String propertyId, String tenantId,
                                  String mobileNumber, long ttlMs, int maxAttempts) {
        registerChallenge(referenceId, propertyId, tenantId, mobileNumber, null, ttlMs, maxAttempts);
    }

    /**
     * Records a failed OTP verification attempt against an active challenge.
     *
     * @param referenceId unique OTP challenge reference identifier
     * @return updated failed attempt count, or {@code 0} if challenge is not found
     */
    public int recordFailedAttempt(String referenceId) {
        if (StringUtils.isBlank(referenceId)) {
            return 0;
        }
        OtpChallenge challenge = activeChallenges.get(referenceId.trim());
        return challenge != null ? challenge.recordFailedAttempt() : 0;
    }

    /**
     * Resolves an active, non-expired, non-exhausted OTP challenge matching reference, property, and tenant.
     *
     * @param referenceId unique OTP challenge reference identifier
     * @param propertyId  municipal property identifier
     * @param tenantId    optional tenant identifier to verify
     * @return matching {@link OtpChallenge}, or {@code null} if missing, expired, exhausted, or mismatched
     */
    public OtpChallenge resolveActiveChallenge(String referenceId, String propertyId, String tenantId) {
        cleanExpiredChallenges();
        if (StringUtils.isAnyBlank(referenceId, propertyId)) {
            return null;
        }
        OtpChallenge challenge = activeChallenges.get(referenceId.trim());
        if (challenge == null || challenge.isExpired() || challenge.isExhausted()) {
            activeChallenges.remove(referenceId.trim());
            return null;
        }
        if (!challenge.getPropertyId().equalsIgnoreCase(propertyId.trim())) {
            log.warn("[PROPERTY-OTP-REGISTRY] Mismatched propertyId for reference: {}", MaskUtils.maskIdentifier(referenceId));
            return null;
        }
        if (StringUtils.isNotBlank(tenantId) && StringUtils.isNotBlank(challenge.getTenantId())
                && !challenge.getTenantId().equalsIgnoreCase(tenantId.trim())) {
            log.warn("[PROPERTY-OTP-REGISTRY] Mismatched tenantId for reference: {}", MaskUtils.maskIdentifier(referenceId));
            return null;
        }
        return challenge;
    }

    /**
     * Removes an active OTP challenge from the registry.
     *
     * @param referenceId unique OTP challenge reference identifier
     */
    public void invalidateChallenge(String referenceId) {
        if (StringUtils.isNotBlank(referenceId)) {
            activeChallenges.remove(referenceId.trim());
        }
    }

    /**
     * Stores a verified single-use property consent token bound to property, tenant, owner, and caller.
     *
     * @param consentToken generated consent token string
     * @param propertyId   municipal property identifier
     * @param tenantId     tenant identifier
     * @param mobileNumber verified owner mobile number
     * @param ownerUuid    optional matched owner user UUID
     * @param callerUuid   optional requesting caller UUID
     * @param ttlMs        token time-to-live duration in milliseconds
     */
    public void registerConsentToken(String consentToken, String propertyId, String tenantId,
                                     String mobileNumber, String ownerUuid, String callerUuid, long ttlMs) {
        cleanExpiredConsents();
        long now = System.currentTimeMillis();
        VerifiedPropertyConsent consent = VerifiedPropertyConsent.builder()
                .consentToken(consentToken)
                .propertyId(propertyId.trim())
                .tenantId(tenantId.trim())
                .mobileNumber(mobileNumber != null ? mobileNumber.trim() : null)
                .ownerUuid(ownerUuid != null ? ownerUuid.trim() : null)
                .callerUuid(callerUuid != null ? callerUuid.trim() : null)
                .verifiedTime(now)
                .expiresAt(now + ttlMs)
                .consumed(false)
                .build();
        verifiedConsents.put(consentToken, consent);
        log.info("[PROPERTY-OTP-REGISTRY] Registered verified property consent token: {} for property: {}, caller: {}",
                MaskUtils.maskIdentifier(consentToken), propertyId, callerUuid);
    }

    /**
     * Stores a verified property consent token without explicit caller UUID binding.
     *
     * @param consentToken generated consent token string
     * @param propertyId   municipal property identifier
     * @param tenantId     tenant identifier
     * @param mobileNumber verified owner mobile number
     * @param ownerUuid    optional matched owner user UUID
     * @param ttlMs        token time-to-live duration in milliseconds
     */
    public void registerConsentToken(String consentToken, String propertyId, String tenantId,
                                     String mobileNumber, String ownerUuid, long ttlMs) {
        registerConsentToken(consentToken, propertyId, tenantId, mobileNumber, ownerUuid, null, ttlMs);
    }

    /**
     * Validates a consent token against property, tenant, and caller without consuming it.
     *
     * @param propertyId   municipal property identifier
     * @param consentToken consent token string to validate
     * @param callerUuid   optional requesting caller UUID
     * @param tenantId     optional tenant identifier
     * @return {@code true} if active and valid, {@code false} otherwise
     */
    public boolean validateConsentToken(String propertyId, String consentToken, String callerUuid, String tenantId) {
        cleanExpiredConsents();
        if (StringUtils.isBlank(propertyId) || StringUtils.isBlank(consentToken)) {
            return false;
        }
        VerifiedPropertyConsent consent = verifiedConsents.get(consentToken.trim());
        if (consent == null) {
            return false;
        }
        if (consent.isExpired() || consent.isConsumed()) {
            verifiedConsents.remove(consentToken.trim());
            return false;
        }
        if (!consent.getPropertyId().equalsIgnoreCase(propertyId.trim())) {
            return false;
        }
        if (StringUtils.isNotBlank(tenantId) && StringUtils.isNotBlank(consent.getTenantId())
                && !consent.getTenantId().equalsIgnoreCase(tenantId.trim())) {
            return false;
        }
        if (StringUtils.isNotBlank(callerUuid) && StringUtils.isNotBlank(consent.getCallerUuid())
                && !consent.getCallerUuid().equals(callerUuid.trim())) {
            log.warn("[PROPERTY-OTP-REGISTRY] Caller UUID mismatch for consent {}: expected {}, got {}",
                    MaskUtils.maskIdentifier(consentToken), consent.getCallerUuid(), callerUuid);
            return false;
        }
        return true;
    }

    /**
     * Validates a consent token against propertyId without caller or tenant binding.
     *
     * @param propertyId   municipal property identifier
     * @param consentToken consent token string to validate
     * @return {@code true} if active and valid, {@code false} otherwise
     */
    public boolean validateConsentToken(String propertyId, String consentToken) {
        return validateConsentToken(propertyId, consentToken, null, null);
    }

    /**
     * Atomically consumes and invalidates a single-use property consent token upon asset linkage.
     *
     * @param propertyId   municipal property identifier
     * @param consentToken consent token string to consume
     * @param callerUuid   optional requesting caller UUID
     * @param tenantId     optional tenant identifier
     * @return {@code true} if the token was valid and consumed, {@code false} otherwise
     */
    public boolean consumeConsentToken(String propertyId, String consentToken, String callerUuid, String tenantId) {
        if (StringUtils.isBlank(propertyId) || StringUtils.isBlank(consentToken)) {
            return false;
        }
        VerifiedPropertyConsent consent = verifiedConsents.remove(consentToken.trim());
        if (consent == null || consent.isExpired() || consent.isConsumed()) {
            return false;
        }
        if (!consent.getPropertyId().equalsIgnoreCase(propertyId.trim())) {
            return false;
        }
        if (StringUtils.isNotBlank(tenantId) && StringUtils.isNotBlank(consent.getTenantId())
                && !consent.getTenantId().equalsIgnoreCase(tenantId.trim())) {
            return false;
        }
        if (StringUtils.isNotBlank(callerUuid) && StringUtils.isNotBlank(consent.getCallerUuid())
                && !consent.getCallerUuid().equals(callerUuid.trim())) {
            return false;
        }
        consent.markConsumed();
        return true;
    }

    /**
     * Marks an active consent token as consumed without removing its map entry.
     *
     * @param consentToken consent token string
     */
    public void markConsentConsumed(String consentToken) {
        if (StringUtils.isBlank(consentToken)) {
            return;
        }
        VerifiedPropertyConsent consent = verifiedConsents.get(consentToken.trim());
        if (consent != null) {
            consent.markConsumed();
        }
    }

    private boolean isOverLimit(String key, long windowStart, int max) {
        List<Long> timestamps = localOtpSendTimestamps.get(key);
        if (timestamps == null) {
            return false;
        }
        timestamps.removeIf(ts -> ts < windowStart);
        return timestamps.size() >= max;
    }

    private void removeLatestTimestamp(String key) {
        List<Long> timestamps = localOtpSendTimestamps.get(key);
        if (timestamps != null && !timestamps.isEmpty()) {
            timestamps.remove(timestamps.size() - 1);
        }
    }

    private void cleanExpiredChallenges() {
        activeChallenges.entrySet().removeIf(e -> e.getValue().isExpired() || e.getValue().isExhausted());
    }

    private void cleanExpiredConsents() {
        verifiedConsents.entrySet().removeIf(e -> e.getValue().isExpired() || e.getValue().isConsumed());
    }
}
