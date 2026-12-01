package org.upyog.family.domain.service;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.RedisSessionStore;

import java.io.Serializable;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Distributed session registry binding family OTP {@code referenceId} values to the mobile/tenant
 * context issued at send time, backed by Redis when available with an in-memory fallback.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
public class FamilyOtpSessionRegistry {

    private final RedisSessionStore redisStore;
    private final Map<String, OtpChallenge> challengesByReferenceId = new ConcurrentHashMap<>();

    /**
     * Creates a registry backed by Redis when {@code redisTemplate} is available, falling back to
     * local in-memory storage otherwise.
     *
     * @param redisTemplate optional Spring RedisTemplate
     * @param objectMapper  optional Jackson ObjectMapper for Redis payload conversion
     */
    @Autowired
    public FamilyOtpSessionRegistry(@Autowired(required = false) RedisTemplate<String, Object> redisTemplate,
                                    @Autowired(required = false) ObjectMapper objectMapper) {
        this.redisStore = new RedisSessionStore(redisTemplate, objectMapper, "UPYOG-FAMILY-OTP-REGISTRY");
    }

    /**
     * Convenience constructor accepting only {@link RedisTemplate}.
     *
     * @param redisTemplate optional Spring RedisTemplate
     */
    public FamilyOtpSessionRegistry(RedisTemplate<String, Object> redisTemplate) {
        this(redisTemplate, null);
    }

    /**
     * Default constructor for local/unit-test execution without Redis.
     */
    public FamilyOtpSessionRegistry() {
        this(null, null);
    }

    /**
     * Mutable OTP challenge state keyed by reference identifier.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    public static final class OtpChallenge implements Serializable {
        private static final long serialVersionUID = 1L;

        private String referenceId;
        private String mobileNumber;
        private String tenantId;
        private long expiresAtEpochMs;
        private int maxAttempts;
        private int failedAttempts;
        private boolean used;

        @JsonIgnore
        private transient FamilyOtpSessionRegistry registry;

        /**
         * Creates a new OTP challenge record.
         *
         * @param referenceId       OTP reference returned to the client
         * @param mobileNumber      HoF mobile number the OTP was sent to
         * @param tenantId          tenant identifier
         * @param expiresAtEpochMs  epoch millis when the challenge expires
         * @param maxAttempts       maximum failed validation attempts allowed
         */
        @JsonCreator
        public OtpChallenge(@JsonProperty("referenceId") String referenceId,
                            @JsonProperty("mobileNumber") String mobileNumber,
                            @JsonProperty("tenantId") String tenantId,
                            @JsonProperty("expiresAtEpochMs") long expiresAtEpochMs,
                            @JsonProperty("maxAttempts") int maxAttempts) {
            this.referenceId = referenceId;
            this.mobileNumber = mobileNumber;
            this.tenantId = tenantId;
            this.expiresAtEpochMs = expiresAtEpochMs;
            this.maxAttempts = maxAttempts;
        }

        /**
         * @return {@code true} if the challenge is past its expiry time
         */
        @JsonIgnore
        public boolean isExpired() {
            return Instant.now().toEpochMilli() > expiresAtEpochMs;
        }

        /**
         * @return {@code true} if failed attempts reached the configured maximum
         */
        @JsonIgnore
        public boolean isExhausted() {
            int currentAttempts = registry != null ? registry.getFailedAttempts(referenceId) : failedAttempts;
            return currentAttempts >= maxAttempts;
        }

        /**
         * Records one failed OTP validation attempt, updating Redis when bound to a registry.
         */
        public void recordFailedAttempt() {
            if (registry != null) {
                registry.recordFailedAttempt(referenceId);
                return;
            }
            recordLocalFailedAttempt();
        }

        int recordLocalFailedAttempt() {
            return ++failedAttempts;
        }

        /**
         * Marks the challenge as successfully consumed (OTP accepted).
         */
        public void markUsed() {
            this.used = true;
        }
    }

    /**
     * Registers a newly issued OTP reference for later validation.
     *
     * @param referenceId  reference identifier from send OTP
     * @param mobileNumber recipient mobile number
     * @param tenantId     tenant identifier
     * @param ttlMs        time-to-live in milliseconds
     * @param maxAttempts  maximum failed validation attempts
     */
    public void register(String referenceId, String mobileNumber, String tenantId, long ttlMs, int maxAttempts) {
        if (StringUtils.isAnyBlank(referenceId, mobileNumber, tenantId)) {
            return;
        }
        String key = referenceId.trim();
        long effectiveTtl = Math.max(ttlMs, 1L);
        long expiresAt = Instant.now().toEpochMilli() + effectiveTtl;
        OtpChallenge challenge = new OtpChallenge(key, mobileNumber, tenantId, expiresAt, maxAttempts);
        challenge.setRegistry(this);
        challengesByReferenceId.put(key, challenge);
        redisStore.put(challengeRedisKey(key), challenge, effectiveTtl);
        redisStore.delete(attemptsRedisKey(key));
    }

    /**
     * Resolves an active challenge for the given reference, mobile, and tenant.
     *
     * @param referenceId  client-supplied reference identifier
     * @param mobileNumber expected mobile number
     * @param tenantId     expected tenant identifier
     * @return matching {@link OtpChallenge}, or {@code null} if missing, expired, used, or context mismatch
     */
    public OtpChallenge resolveActiveChallenge(String referenceId, String mobileNumber, String tenantId) {
        if (StringUtils.isAnyBlank(referenceId, mobileNumber, tenantId)) {
            return null;
        }
        String key = referenceId.trim();
        RedisSessionStore.ReadResult<OtpChallenge> redisResult =
                redisStore.get(challengeRedisKey(key), OtpChallenge.class);
        OtpChallenge challenge = redisResult.getValue();
        if (challenge == null) {
            if (!redisResult.isQueried()) {
                challenge = challengesByReferenceId.get(key);
            } else {
                challengesByReferenceId.remove(key);
            }
        }
        if (challenge == null) {
            return null;
        }
        challenge.setRegistry(this);
        if (challenge.isUsed() || challenge.isExpired() || challenge.isExhausted()) {
            invalidate(key);
            return null;
        }
        if (!StringUtils.equals(challenge.getMobileNumber(), mobileNumber)
                || !StringUtils.equals(challenge.getTenantId(), tenantId)) {
            return null;
        }
        return challenge;
    }

    /**
     * Records a failed verification attempt for {@code referenceId} in Redis and local fallback state.
     *
     * @param referenceId OTP reference identifier
     * @return updated failed attempt count
     */
    public int recordFailedAttempt(String referenceId) {
        if (StringUtils.isBlank(referenceId)) {
            return 0;
        }
        String key = referenceId.trim();
        OtpChallenge local = challengesByReferenceId.get(key);
        long remainingTtl = local != null
                ? Math.max(local.getExpiresAtEpochMs() - Instant.now().toEpochMilli(), 1L)
                : 600_000L;
        Long redisCount = redisStore.incrementWithTtl(attemptsRedisKey(key), remainingTtl);
        int localCount = local != null ? local.recordLocalFailedAttempt() : 0;
        return redisCount != null ? redisCount.intValue() : localCount;
    }

    /**
     * Reads current failed verification attempts for {@code referenceId}.
     *
     * @param referenceId OTP reference identifier
     * @return failed attempt count
     */
    public int getFailedAttempts(String referenceId) {
        if (StringUtils.isBlank(referenceId)) {
            return 0;
        }
        String key = referenceId.trim();
        Integer redisAttempts = redisStore.getInt(attemptsRedisKey(key));
        if (redisAttempts != null) {
            return redisAttempts;
        }
        OtpChallenge local = challengesByReferenceId.get(key);
        return local != null ? local.getFailedAttempts() : 0;
    }

    /**
     * Invalidates a challenge so it cannot be reused (e.g. after max failed attempts).
     *
     * @param referenceId reference identifier to remove
     */
    public void invalidate(String referenceId) {
        if (StringUtils.isNotBlank(referenceId)) {
            String key = referenceId.trim();
            challengesByReferenceId.remove(key);
            redisStore.delete(challengeRedisKey(key), attemptsRedisKey(key));
        }
    }

    /**
     * Marks a challenge as successfully verified and removes it from the registry.
     *
     * @param challenge validated challenge
     */
    public void consume(OtpChallenge challenge) {
        if (challenge == null) {
            return;
        }
        challenge.markUsed();
        invalidate(challenge.getReferenceId());
    }

    private String challengeRedisKey(String referenceId) {
        return FamilyConstants.REDIS_FAMILY_OTP_CHALLENGE_PREFIX + referenceId;
    }

    private String attemptsRedisKey(String referenceId) {
        return FamilyConstants.REDIS_FAMILY_OTP_ATTEMPTS_PREFIX + referenceId;
    }
}
