package org.upyog.family.domain.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.upyog.family.domain.model.FamilyOtpChallenge;
import org.upyog.family.util.RedisSessionStore;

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
    private final Map<String, FamilyOtpChallenge> challengesByReferenceId = new ConcurrentHashMap<>();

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
        FamilyOtpChallenge challenge = new FamilyOtpChallenge(key, mobileNumber, tenantId, expiresAt, maxAttempts);
        challenge.setRegistry(this);
        challengesByReferenceId.put(key, challenge);
        redisStore.put(FamilyOtpChallenge.challengeRedisKey(key), challenge, effectiveTtl);
        redisStore.delete(FamilyOtpChallenge.attemptsRedisKey(key));
    }

    /**
     * Resolves an active challenge for the given reference, mobile, and tenant.
     *
     * @param referenceId  client-supplied reference identifier
     * @param mobileNumber expected mobile number
     * @param tenantId     expected tenant identifier
     * @return matching {@link FamilyOtpChallenge}, or {@code null} if missing, expired, used, or context mismatch
     */
    public FamilyOtpChallenge resolveActiveChallenge(String referenceId, String mobileNumber, String tenantId) {
        if (StringUtils.isAnyBlank(referenceId, mobileNumber, tenantId)) {
            return null;
        }
        String key = referenceId.trim();
        RedisSessionStore.ReadResult<FamilyOtpChallenge> redisResult =
                redisStore.get(FamilyOtpChallenge.challengeRedisKey(key), FamilyOtpChallenge.class);
        FamilyOtpChallenge challenge = redisResult.getValue();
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
        FamilyOtpChallenge local = challengesByReferenceId.get(key);
        long remainingTtl = local != null
                ? Math.max(local.getExpiresAtEpochMs() - Instant.now().toEpochMilli(), 1L)
                : 600_000L;
        Long redisCount = redisStore.incrementWithTtl(FamilyOtpChallenge.attemptsRedisKey(key), remainingTtl);
        int localCount = local != null ? local.incrementLocalFailedAttempts() : 0;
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
        Integer redisAttempts = redisStore.getInt(FamilyOtpChallenge.attemptsRedisKey(key));
        if (redisAttempts != null) {
            return redisAttempts;
        }
        FamilyOtpChallenge local = challengesByReferenceId.get(key);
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
            redisStore.delete(FamilyOtpChallenge.challengeRedisKey(key), FamilyOtpChallenge.attemptsRedisKey(key));
        }
    }

    /**
     * Marks a challenge as successfully verified and removes it from the registry.
     *
     * @param challenge validated challenge
     */
    public void consume(FamilyOtpChallenge challenge) {
        if (challenge == null) {
            return;
        }
        challenge.markUsed();
        invalidate(challenge.getReferenceId());
    }
}
