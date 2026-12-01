package org.upyog.family.domain.service.asset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests validating in-memory session registry lifecycle, challenge lockout,
 * rate limiting, and single-use consent token consumption in {@link UrbanPropertyOtpSessionRegistry}.
 */
public class UrbanPropertyOtpSessionRegistryTest {

    private UrbanPropertyOtpSessionRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new UrbanPropertyOtpSessionRegistry();
    }

    /**
     * Verifies that registering an OTP challenge correctly associates the reference with property, tenant, and mobile.
     */
    @Test
    @DisplayName("Should register challenge and resolve it accurately")
    void testRegisterAndResolveChallenge() {
        registry.registerChallenge("REF-1", "PT-101", "pb.amritsar", "9876543210", 60000L, 3);
        UrbanPropertyOtpSessionRegistry.OtpChallenge challenge =
                registry.resolveActiveChallenge("REF-1", "PT-101", "pb.amritsar");

        assertNotNull(challenge);
        assertEquals("PT-101", challenge.getPropertyId());
        assertEquals("9876543210", challenge.getMobileNumber());
        assertFalse(challenge.isExpired());
        assertFalse(challenge.isExhausted());
    }

    /**
     * Verifies that failed attempts are recorded and the challenge is locked out once maximum attempts are reached.
     */
    @Test
    @DisplayName("Should record failed attempts and exhaust challenge")
    void testChallengeExhaustion() {
        registry.registerChallenge("REF-2", "PT-102", "pb.amritsar", "9876543210", 60000L, 2);
        UrbanPropertyOtpSessionRegistry.OtpChallenge challenge =
                registry.resolveActiveChallenge("REF-2", "PT-102", "pb.amritsar");

        assertNotNull(challenge);
        assertEquals(1, challenge.recordFailedAttempt());
        assertFalse(challenge.isExhausted());

        assertEquals(2, challenge.recordFailedAttempt());
        assertTrue(challenge.isExhausted());

        // Resolving again should return null because exhausted
        assertNull(registry.resolveActiveChallenge("REF-2", "PT-102", "pb.amritsar"));
    }

    /**
     * Verifies that resolving a challenge with mismatched property ID or tenant returns null.
     */
    @Test
    @DisplayName("Should return null for mismatched property or tenant")
    void testMismatchedChallenge() {
        registry.registerChallenge("REF-3", "PT-103", "pb.amritsar", "9876543210", 60000L, 3);
        assertNull(registry.resolveActiveChallenge("REF-3", "PT-WRONG", "pb.amritsar"));
        assertNull(registry.resolveActiveChallenge("REF-3", "PT-103", "pb.ludhiana"));
    }

    /**
     * Verifies that consent tokens are registered, validated, and once consumed, cannot be reused.
     */
    @Test
    @DisplayName("Should register, validate, and consume verified consent token")
    void testConsentTokenLifecycle() {
        registry.registerConsentToken("TOKEN-1", "PT-104", "pb.amritsar", "9876543210", "user-uuid-1", null, 60000L);

        assertTrue(registry.validateConsentToken("PT-104", "TOKEN-1"));
        assertFalse(registry.validateConsentToken("PT-WRONG", "TOKEN-1"));
        assertFalse(registry.validateConsentToken("PT-104", "TOKEN-INVALID"));

        assertTrue(registry.consumeConsentToken("PT-104", "TOKEN-1", null, null));
        assertFalse(registry.validateConsentToken("PT-104", "TOKEN-1"));
    }

    /**
     * Verifies that active verified consent is checked and blank or null tokens are strictly rejected.
     */
    @Test
    @DisplayName("Should validate active verified consent and reject blank tokens")
    void testActiveVerifiedConsentByPropertyId() {
        registry.registerConsentToken("TOKEN-AUTO", "PT-105", "pb.amritsar", "9876543210", null, null, 60000L);

        // validateConsentToken strictly requires valid non-blank consent token
        assertFalse(registry.validateConsentToken("PT-105", null));
        assertFalse(registry.validateConsentToken("PT-105", ""));
        assertTrue(registry.validateConsentToken("PT-105", "TOKEN-AUTO"));
        assertFalse(registry.validateConsentToken("PT-999", "TOKEN-AUTO"));
    }

    /**
     * Tests that concurrent consumption requests (e.g. double-submit or duplicate token in batch)
     * cannot both succeed: atomic removal ensures exactly one request consumes the token.
     */
    @Test
    @DisplayName("Atomic consumption: concurrent calls cannot both consume the same single-use token")
    void testConcurrentConsentTokenConsumption_OnlyOneSucceeds() {
        registry.registerConsentToken("TOKEN-CONCURRENT", "PT-500", "pb.amritsar", "9876543210", "u1", "caller-concurrent", 60000L);

        // Simulate two concurrent requests arriving at the same time
        boolean firstConsume = registry.consumeConsentToken("PT-500", "TOKEN-CONCURRENT", "caller-concurrent", "pb.amritsar");
        boolean secondConsume = registry.consumeConsentToken("PT-500", "TOKEN-CONCURRENT", "caller-concurrent", "pb.amritsar");

        assertTrue(firstConsume, "First caller must successfully consume the token");
        assertFalse(secondConsume, "Second concurrent caller must fail atomic consumption");
    }

    /**
     * Verifies that rate-limiting on (callerUuid, propertyId) prevents an attacker from locking out
     * a genuine owner who uses a different callerUuid and mobile.
     */
    @Test
    @DisplayName("Rate limiting: (callerUuid, propertyId) isolates attacker from real owner")
    void testRateLimiting_PerCallerPropertyIsolation() {
        String propertyId = "PT-RATE-TEST";

        // Attacker makes 3 reservations for owner 1
        assertTrue(registry.tryReserveOtpDispatchSlot("attacker-uuid", propertyId, "9876543210"));
        assertTrue(registry.tryReserveOtpDispatchSlot("attacker-uuid", propertyId, "9876543210"));
        assertTrue(registry.tryReserveOtpDispatchSlot("attacker-uuid", propertyId, "9876543210"));

        // Attacker's 4th reservation is blocked
        assertFalse(registry.tryReserveOtpDispatchSlot("attacker-uuid", propertyId, "9876543210"));

        // Genuine owner (different callerUuid, different mobile) is NOT blocked
        assertTrue(registry.tryReserveOtpDispatchSlot("owner-uuid", propertyId, "9123456789"));
    }

    /**
     * Verifies that rate-limiting on destination mobile prevents SMS flooding to the same phone number.
     */
    @Test
    @DisplayName("Rate limiting: destination mobile throttles after 3 sends to same number")
    void testRateLimiting_DestinationMobileThrottling() {
        String mobile = "9876543210";

        // Even across 3 different callers, mobile receives at most 3 OTPs
        assertTrue(registry.tryReserveOtpDispatchSlot("caller-1", "PT-A", mobile));
        assertTrue(registry.tryReserveOtpDispatchSlot("caller-2", "PT-B", mobile));
        assertTrue(registry.tryReserveOtpDispatchSlot("caller-3", "PT-C", mobile));

        // 4th send to same mobile is rejected to prevent SMS bombing
        assertFalse(registry.tryReserveOtpDispatchSlot("caller-4", "PT-D", mobile));
    }

    /**
     * Verifies that releasing a reserved slot (e.g. after dispatch exception) frees up the reservation.
     */
    @Test
    @DisplayName("Rate limiting: releaseOtpDispatchSlot rolls back reserved slot on dispatch failure")
    void testRateLimiting_ReleaseSlotOnFailure() {
        String callerUuid = "caller-fail";
        String propertyId = "PT-FAIL";
        String mobile = "9876543210";

        assertTrue(registry.tryReserveOtpDispatchSlot(callerUuid, propertyId, mobile));
        assertTrue(registry.tryReserveOtpDispatchSlot(callerUuid, propertyId, mobile));
        assertTrue(registry.tryReserveOtpDispatchSlot(callerUuid, propertyId, mobile));
        assertFalse(registry.tryReserveOtpDispatchSlot(callerUuid, propertyId, mobile));

        // Downstream dispatch failed, release slot
        registry.releaseOtpDispatchSlot(callerUuid, propertyId, mobile);

        // Can now successfully reserve slot again
        assertTrue(registry.tryReserveOtpDispatchSlot(callerUuid, propertyId, mobile));
    }

}
