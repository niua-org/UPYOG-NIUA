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

        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }

        public int recordFailedAttempt() {
            return failedAttempts.incrementAndGet();
        }

        public int getFailedAttemptsCount() {
            return failedAttempts != null ? failedAttempts.get() : 0;
        }

        public boolean isExhausted() {
            return getFailedAttemptsCount() >= maxAttempts;
        }
    }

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

        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }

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

    public boolean isOtpDispatchAllowed(String propertyId) {
        return isOtpDispatchAllowed(null, propertyId, null);
    }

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

    public void recordOtpDispatch(String propertyId) {
        tryReserveOtpDispatchSlot(null, propertyId, null);
    }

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

    public void registerChallenge(String referenceId, String propertyId, String tenantId,
                                  String mobileNumber, long ttlMs, int maxAttempts) {
        registerChallenge(referenceId, propertyId, tenantId, mobileNumber, null, ttlMs, maxAttempts);
    }

    public int recordFailedAttempt(String referenceId) {
        if (StringUtils.isBlank(referenceId)) {
            return 0;
        }
        OtpChallenge challenge = activeChallenges.get(referenceId.trim());
        return challenge != null ? challenge.recordFailedAttempt() : 0;
    }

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

    public void invalidateChallenge(String referenceId) {
        if (StringUtils.isNotBlank(referenceId)) {
            activeChallenges.remove(referenceId.trim());
        }
    }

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

    public void registerConsentToken(String consentToken, String propertyId, String tenantId,
                                     String mobileNumber, String ownerUuid, long ttlMs) {
        registerConsentToken(consentToken, propertyId, tenantId, mobileNumber, ownerUuid, null, ttlMs);
    }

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

    public boolean validateConsentToken(String propertyId, String consentToken) {
        return validateConsentToken(propertyId, consentToken, null, null);
    }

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
