package org.upyog.family.domain.service.asset;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.util.RedisSessionStore;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe session registry managing Urban Property OTP challenges, multi-dimensional
 * rate-limiting, and single-use verified property consent tokens, backed by Redis when available
 * with an in-memory fallback.
 */
@Component
@Slf4j
public class UrbanPropertyOtpSessionRegistry {

    private static final String RATE_LIMIT_UNKNOWN_PLACEHOLDER = "UNKNOWN";

    private final RedisSessionStore redisStore;
    private final Map<String, OtpChallenge> activeChallenges = new ConcurrentHashMap<>();
    private final Map<String, VerifiedPropertyConsent> verifiedConsents = new ConcurrentHashMap<>();
    private final Map<String, List<Long>> localOtpSendTimestamps = new ConcurrentHashMap<>();

    /**
     * Primary constructor injecting optional {@link RedisTemplate} and {@link ObjectMapper}
     * for distributed session storage.
     *
     * @param redisTemplate optional Spring RedisTemplate
     * @param objectMapper  optional Jackson ObjectMapper for Redis payload conversion
     */
    @Autowired
    public UrbanPropertyOtpSessionRegistry(@Autowired(required = false) RedisTemplate<String, Object> redisTemplate,
                                           @Autowired(required = false) ObjectMapper objectMapper) {
        this.redisStore = new RedisSessionStore(redisTemplate, objectMapper, "PROPERTY-OTP-REGISTRY");
    }

    /**
     * Convenience constructor injecting only {@link RedisTemplate}.
     *
     * @param redisTemplate optional Spring RedisTemplate
     */
    public UrbanPropertyOtpSessionRegistry(RedisTemplate<String, Object> redisTemplate) {
        this(redisTemplate, null);
    }

    /**
     * Default constructor for testing without Redis support.
     */
    public UrbanPropertyOtpSessionRegistry() {
        this(null, null);
    }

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

        @JsonIgnore
        private transient UrbanPropertyOtpSessionRegistry registry;

        /**
         * Jackson creator used when deserializing challenges from Redis.
         */
        @JsonCreator
        public OtpChallenge(
                @JsonProperty("referenceId") String referenceId,
                @JsonProperty("propertyId") String propertyId,
                @JsonProperty("tenantId") String tenantId,
                @JsonProperty("mobileNumber") String mobileNumber,
                @JsonProperty("callerUuid") String callerUuid,
                @JsonProperty("expiresAt") long expiresAt,
                @JsonProperty("maxAttempts") int maxAttempts) {
            this.referenceId = referenceId;
            this.propertyId = propertyId;
            this.tenantId = tenantId;
            this.mobileNumber = mobileNumber;
            this.callerUuid = callerUuid;
            this.expiresAt = expiresAt;
            this.maxAttempts = maxAttempts;
            this.failedAttempts = new AtomicInteger(0);
        }

        /**
         * Checks whether this OTP challenge has passed its expiration timestamp.
         *
         * @return true if expired, false otherwise
         */
        @JsonIgnore
        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }

        /**
         * Increments and returns the failed verification attempt counter for this challenge.
         *
         * @return updated failed attempt count
         */
        public int recordFailedAttempt() {
            if (registry != null) {
                return registry.recordFailedAttempt(referenceId);
            }
            return recordLocalFailedAttempt();
        }

        int recordLocalFailedAttempt() {
            return failedAttempts.incrementAndGet();
        }

        /**
         * Returns the current failed attempt count for this challenge.
         *
         * @return current failed attempt count
         */
        @JsonIgnore
        public int getFailedAttemptsCount() {
            if (registry != null) {
                return registry.getFailedAttempts(referenceId);
            }
            return getLocalFailedAttempts();
        }

        int getLocalFailedAttempts() {
            return failedAttempts != null ? failedAttempts.get() : 0;
        }

        /**
         * Checks whether failed attempts have reached or exceeded {@code maxAttempts}.
         *
         * @return true if attempts are exhausted, false otherwise
         */
        @JsonIgnore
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

        @JsonIgnore
        private transient UrbanPropertyOtpSessionRegistry registry;

        /**
         * Jackson creator used when deserializing consent records from Redis.
         */
        @JsonCreator
        public VerifiedPropertyConsent(
                @JsonProperty("consentToken") String consentToken,
                @JsonProperty("propertyId") String propertyId,
                @JsonProperty("tenantId") String tenantId,
                @JsonProperty("mobileNumber") String mobileNumber,
                @JsonProperty("ownerUuid") String ownerUuid,
                @JsonProperty("callerUuid") String callerUuid,
                @JsonProperty("verifiedTime") long verifiedTime,
                @JsonProperty("expiresAt") long expiresAt,
                @JsonProperty("consumed") boolean consumed) {
            this.consentToken = consentToken;
            this.propertyId = propertyId;
            this.tenantId = tenantId;
            this.mobileNumber = mobileNumber;
            this.ownerUuid = ownerUuid;
            this.callerUuid = callerUuid;
            this.verifiedTime = verifiedTime;
            this.expiresAt = expiresAt;
            this.consumed = consumed;
        }

        /**
         * Checks whether this consent token has passed its expiration timestamp.
         *
         * @return true if expired, false otherwise
         */
        @JsonIgnore
        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }

        /**
         * Marks this consent token as consumed so it cannot be replayed.
         */
        public void markConsumed() {
            this.consumed = true;
            if (registry != null) {
                registry.markConsentConsumed(consentToken);
            }
        }
    }

    private String getRateLimitCallerKey(String callerUuid, String propertyId) {
        String caller = StringUtils.isNotBlank(callerUuid) ? callerUuid.trim() : "ANONYMOUS";
        String prop = StringUtils.isNotBlank(propertyId) ? propertyId.trim().toUpperCase() : RATE_LIMIT_UNKNOWN_PLACEHOLDER;
        return AssetConstants.REDIS_PROP_OTP_RATE_PREFIX + "CALLER:" + caller + ":" + prop;
    }

    private String getRateLimitMobileKey(String mobileNumber) {
        String mobile = StringUtils.isNotBlank(mobileNumber) ? mobileNumber.trim() : RATE_LIMIT_UNKNOWN_PLACEHOLDER;
        return AssetConstants.REDIS_PROP_OTP_RATE_PREFIX + "MOBILE:" + mobile;
    }

    private String getRateLimitPropertyKey(String propertyId) {
        String prop = StringUtils.isNotBlank(propertyId) ? propertyId.trim().toUpperCase() : RATE_LIMIT_UNKNOWN_PLACEHOLDER;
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

        Integer callerCount = redisStore.getInt(callerKey);
        if (callerCount != null) {
            return isRedisDispatchAllowed(callerCount, mobileKey, propKey);
        }

        long windowStart = System.currentTimeMillis() - AssetConstants.PROPERTY_OTP_SEND_WINDOW_MS;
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

        Long callerCount = redisStore.incrementWithTtl(callerKey, AssetConstants.PROPERTY_OTP_SEND_WINDOW_MS);
        if (callerCount != null) {
            return tryReserveRedisSlot(callerKey, mobileKey, propKey, callerCount);
        }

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

    private boolean isRedisDispatchAllowed(Integer callerCount, String mobileKey, String propKey) {
        if (callerCount >= AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_CALLER) {
            return false;
        }
        if (mobileKey != null) {
            Integer mobileCount = redisStore.getInt(mobileKey);
            if (mobileCount != null && mobileCount >= AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_MOBILE) {
                return false;
            }
        }
        Integer propCount = redisStore.getInt(propKey);
        return propCount == null || propCount < AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_PROPERTY_CEILING;
    }

    private boolean tryReserveRedisSlot(String callerKey, String mobileKey, String propKey, Long callerCount) {
        if (callerCount > AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_CALLER) {
            redisStore.decrement(callerKey);
            return false;
        }
        if (mobileKey != null) {
            Long mobileCount = redisStore.incrementWithTtl(mobileKey, AssetConstants.PROPERTY_OTP_SEND_WINDOW_MS);
            if (mobileCount != null && mobileCount > AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_MOBILE) {
                redisStore.decrement(mobileKey);
                redisStore.decrement(callerKey);
                return false;
            }
        }
        Long propCount = redisStore.incrementWithTtl(propKey, AssetConstants.PROPERTY_OTP_SEND_WINDOW_MS);
        if (propCount != null && propCount > AssetConstants.MAX_PROPERTY_OTP_SENDS_PER_PROPERTY_CEILING) {
            redisStore.decrement(propKey);
            if (mobileKey != null) {
                redisStore.decrement(mobileKey);
            }
            redisStore.decrement(callerKey);
            return false;
        }
        return true;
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

        redisStore.decrement(callerKey);
        if (mobileKey != null) {
            redisStore.decrement(mobileKey);
        }
        redisStore.decrement(propKey);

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
        String key = referenceId.trim();
        long expiresAt = System.currentTimeMillis() + ttlMs;
        OtpChallenge challenge = OtpChallenge.builder()
                .referenceId(key)
                .propertyId(propertyId.trim())
                .tenantId(tenantId.trim())
                .mobileNumber(mobileNumber.trim())
                .callerUuid(callerUuid != null ? callerUuid.trim() : null)
                .expiresAt(expiresAt)
                .maxAttempts(maxAttempts)
                .failedAttempts(new AtomicInteger(0))
                .build();
        challenge.setRegistry(this);
        activeChallenges.put(key, challenge);
        redisStore.put(challengeRedisKey(key), challenge, ttlMs);
        redisStore.delete(attemptsRedisKey(key));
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
        String ref = referenceId.trim();
        OtpChallenge local = activeChallenges.get(ref);
        long remainingTtl = local != null
                ? Math.max(local.getExpiresAt() - System.currentTimeMillis(), 1L)
                : AssetConstants.PROPERTY_OTP_SEND_WINDOW_MS;
        Long redisAttempts = redisStore.incrementWithTtl(attemptsRedisKey(ref), remainingTtl);
        int localCount = local != null ? local.recordLocalFailedAttempt() : 0;
        return redisAttempts != null ? redisAttempts.intValue() : localCount;
    }

    /**
     * Returns the current failed attempt count for the specified challenge reference.
     *
     * @param referenceId unique OTP challenge reference identifier
     * @return count of failed attempts recorded
     */
    public int getFailedAttempts(String referenceId) {
        if (StringUtils.isBlank(referenceId)) {
            return 0;
        }
        String ref = referenceId.trim();
        Integer redisAttempts = redisStore.getInt(attemptsRedisKey(ref));
        if (redisAttempts != null) {
            return redisAttempts;
        }
        OtpChallenge local = activeChallenges.get(ref);
        return local != null ? local.getLocalFailedAttempts() : 0;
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
        String ref = referenceId.trim();
        RedisSessionStore.ReadResult<OtpChallenge> redisResult =
                redisStore.get(challengeRedisKey(ref), OtpChallenge.class);
        OtpChallenge challenge = redisResult.getValue();
        if (challenge == null) {
            if (!redisResult.isQueried()) {
                challenge = activeChallenges.get(ref);
            } else {
                activeChallenges.remove(ref);
            }
        }
        if (challenge == null) {
            return null;
        }
        challenge.setRegistry(this);
        if (challenge.isExpired() || challenge.isExhausted()) {
            invalidateChallenge(ref);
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
            String key = referenceId.trim();
            activeChallenges.remove(key);
            redisStore.delete(challengeRedisKey(key), attemptsRedisKey(key));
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
        String key = consentToken.trim();
        long now = System.currentTimeMillis();
        VerifiedPropertyConsent consent = VerifiedPropertyConsent.builder()
                .consentToken(key)
                .propertyId(propertyId.trim())
                .tenantId(tenantId.trim())
                .mobileNumber(mobileNumber != null ? mobileNumber.trim() : null)
                .ownerUuid(ownerUuid != null ? ownerUuid.trim() : null)
                .callerUuid(callerUuid != null ? callerUuid.trim() : null)
                .verifiedTime(now)
                .expiresAt(now + ttlMs)
                .consumed(false)
                .build();
        consent.setRegistry(this);
        verifiedConsents.put(key, consent);
        redisStore.put(consentRedisKey(key), consent, ttlMs);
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
        String key = consentToken.trim();
        RedisSessionStore.ReadResult<VerifiedPropertyConsent> redisResult =
                redisStore.get(consentRedisKey(key), VerifiedPropertyConsent.class);
        VerifiedPropertyConsent consent = redisResult.getValue();
        if (consent == null) {
            if (!redisResult.isQueried()) {
                consent = verifiedConsents.get(key);
            } else {
                verifiedConsents.remove(key);
            }
        }
        if (consent == null) {
            return false;
        }
        if (consent.isExpired() || consent.isConsumed()) {
            removeConsent(key);
            return false;
        }
        return matchesConsentBinding(consent, propertyId, callerUuid, tenantId);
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
        String key = consentToken.trim();
        RedisSessionStore.ReadResult<VerifiedPropertyConsent> redisResult =
                redisStore.getAndDelete(consentRedisKey(key), VerifiedPropertyConsent.class);
        VerifiedPropertyConsent consent = redisResult.getValue();
        if (consent == null) {
            consent = !redisResult.isQueried() ? verifiedConsents.remove(key) : null;
            if (redisResult.isQueried()) {
                verifiedConsents.remove(key);
            }
        } else {
            verifiedConsents.remove(key);
        }
        if (consent == null || consent.isExpired() || consent.isConsumed()) {
            return false;
        }
        consent.setRegistry(this);
        if (!matchesConsentBinding(consent, propertyId, callerUuid, tenantId)) {
            return false;
        }
        consent.markConsumed();
        return true;
    }

    /**
     * Marks an active consent token as consumed and deletes it from Redis.
     *
     * @param consentToken consent token string
     */
    public void markConsentConsumed(String consentToken) {
        if (StringUtils.isBlank(consentToken)) {
            return;
        }
        String key = consentToken.trim();
        VerifiedPropertyConsent consent = verifiedConsents.get(key);
        if (consent != null) {
            consent.setConsumed(true);
        }
        redisStore.delete(consentRedisKey(key));
    }

    private boolean matchesConsentBinding(VerifiedPropertyConsent consent, String propertyId,
                                          String callerUuid, String tenantId) {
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
                    MaskUtils.maskIdentifier(consent.getConsentToken()), consent.getCallerUuid(), callerUuid);
            return false;
        }
        return true;
    }

    private void removeConsent(String key) {
        verifiedConsents.remove(key);
        redisStore.delete(consentRedisKey(key));
    }

    private String challengeRedisKey(String referenceId) {
        return AssetConstants.REDIS_PROP_OTP_CHALLENGE_PREFIX + referenceId;
    }

    private String attemptsRedisKey(String referenceId) {
        return AssetConstants.REDIS_PROP_OTP_ATTEMPTS_PREFIX + referenceId;
    }

    private String consentRedisKey(String consentToken) {
        return AssetConstants.REDIS_PROP_CONSENT_PREFIX + consentToken;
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
