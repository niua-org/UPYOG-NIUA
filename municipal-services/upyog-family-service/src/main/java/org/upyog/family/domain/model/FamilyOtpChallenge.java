package org.upyog.family.domain.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.upyog.family.domain.service.FamilyOtpSessionRegistry;
import org.upyog.family.util.FamilyConstants;

import java.io.Serializable;
import java.time.Instant;

/**
 * Serializable OTP challenge state keyed by reference identifier for Head of Family verification.
 */
@Getter
@Setter
@NoArgsConstructor
public final class FamilyOtpChallenge implements Serializable {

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
     * @param referenceId      OTP reference returned to the client
     * @param mobileNumber     HoF mobile number the OTP was sent to
     * @param tenantId         tenant identifier
     * @param expiresAtEpochMs epoch millis when the challenge expires
     * @param maxAttempts      maximum failed validation attempts allowed
     */
    @JsonCreator
    public FamilyOtpChallenge(@JsonProperty("referenceId") String referenceId,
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
        incrementLocalFailedAttempts();
    }

    /**
     * Increments and returns the local failed attempt counter for fallback tracking.
     *
     * @return updated local failed attempt count
     */
    public int incrementLocalFailedAttempts() {
        return ++failedAttempts;
    }

    /**
     * Marks the challenge as successfully consumed (OTP accepted).
     */
    public void markUsed() {
        this.used = true;
    }

    /**
     * Builds the Redis key for storing an OTP challenge under {@code referenceId}.
     *
     * @param referenceId trimmed OTP reference identifier
     * @return Redis key for the challenge entry
     */
    public static String challengeRedisKey(String referenceId) {
        return FamilyConstants.REDIS_FAMILY_OTP_CHALLENGE_PREFIX + referenceId;
    }

    /**
     * Builds the Redis key for tracking failed OTP attempts under {@code referenceId}.
     *
     * @param referenceId trimmed OTP reference identifier
     * @return Redis key for the attempts counter
     */
    public static String attemptsRedisKey(String referenceId) {
        return FamilyConstants.REDIS_FAMILY_OTP_ATTEMPTS_PREFIX + referenceId;
    }
}
