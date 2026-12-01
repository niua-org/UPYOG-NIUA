package org.upyog.family.domain.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.upyog.family.util.FamilyConstants;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

class FamilyOtpSessionRegistryTest {

    private FamilyOtpSessionRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new FamilyOtpSessionRegistry();
    }

    @Test
    @DisplayName("resolveActiveChallenge returns challenge for matching reference and mobile")
    void resolveActiveChallenge_MatchingContext_ReturnsChallenge() {
        registry.register("REF-1", "9876543210", "pg.citya", 60_000L, 3);

        FamilyOtpSessionRegistry.OtpChallenge challenge =
                registry.resolveActiveChallenge("REF-1", "9876543210", "pg.citya");

        assertNotNull(challenge);
        assertFalse(challenge.isExhausted());
    }

    @Test
    @DisplayName("failed attempts invalidate session when max attempts reached")
    void recordFailedAttempts_ExhaustsSession() {
        registry.register("REF-2", "9876543210", "pg.citya", 60_000L, 2);

        FamilyOtpSessionRegistry.OtpChallenge challenge =
                registry.resolveActiveChallenge("REF-2", "9876543210", "pg.citya");
        assertNotNull(challenge);

        challenge.recordFailedAttempt();
        challenge.recordFailedAttempt();

        assertTrue(challenge.isExhausted());
        registry.invalidate("REF-2");
        assertNull(registry.resolveActiveChallenge("REF-2", "9876543210", "pg.citya"));
    }

    @Test
    @DisplayName("consume removes challenge so it cannot be reused")
    void consume_RemovesChallenge() {
        registry.register("REF-3", "9876543210", "pg.citya", 60_000L, 3);
        FamilyOtpSessionRegistry.OtpChallenge challenge =
                registry.resolveActiveChallenge("REF-3", "9876543210", "pg.citya");
        registry.consume(challenge);
        assertNull(registry.resolveActiveChallenge("REF-3", "9876543210", "pg.citya"));
    }

    @Test
    @DisplayName("Redis-backed registry shares OTP challenges and attempts across pods via JSON serialization")
    @SuppressWarnings("unchecked")
    void redisBacked_SharesChallengeAndAttemptsAcrossInstances() {
        Map<String, Object> fakeRedis = new ConcurrentHashMap<>();
        ObjectMapper mapper = new ObjectMapper();
        RedisTemplate<String, Object> redisTemplate = Mockito.mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOps = Mockito.mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        doAnswer(inv -> {
            String key = inv.getArgument(0);
            Object val = inv.getArgument(1);
            // Simulate GenericJackson2JsonRedisSerializer round-trip to Map
            fakeRedis.put(key, mapper.convertValue(val, Map.class));
            return null;
        }).when(valueOps).set(anyString(), any(), anyLong(), any(TimeUnit.class));

        when(valueOps.get(anyString())).thenAnswer(inv -> fakeRedis.get(inv.getArgument(0)));
        when(valueOps.increment(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            long next = ((Number) fakeRedis.getOrDefault(key, 0L)).longValue() + 1L;
            fakeRedis.put(key, next);
            return next;
        });
        when(redisTemplate.delete(anyString())).thenAnswer(inv -> fakeRedis.remove(inv.getArgument(0)) != null);

        FamilyOtpSessionRegistry writerPod = new FamilyOtpSessionRegistry(redisTemplate, mapper);
        FamilyOtpSessionRegistry readerPod = new FamilyOtpSessionRegistry(redisTemplate, mapper);

        writerPod.register("REF-REDIS-1", "9876543210", "pg.citya", 60_000L, 2);

        FamilyOtpSessionRegistry.OtpChallenge challenge =
                readerPod.resolveActiveChallenge("REF-REDIS-1", "9876543210", "pg.citya");
        assertNotNull(challenge);
        assertEquals("9876543210", challenge.getMobileNumber());

        challenge.recordFailedAttempt();
        assertFalse(challenge.isExhausted());
        challenge.recordFailedAttempt();
        assertTrue(challenge.isExhausted());

        assertNull(writerPod.resolveActiveChallenge("REF-REDIS-1", "9876543210", "pg.citya"));
        assertFalse(fakeRedis.containsKey(FamilyConstants.REDIS_FAMILY_OTP_CHALLENGE_PREFIX + "REF-REDIS-1"));
        assertFalse(fakeRedis.containsKey(FamilyConstants.REDIS_FAMILY_OTP_ATTEMPTS_PREFIX + "REF-REDIS-1"));
    }

    @Test
    @DisplayName("Falls back to local map cleanly when Redis throws")
    @SuppressWarnings("unchecked")
    void redisFailure_FallsBackToLocalMemory() {
        RedisTemplate<String, Object> redisTemplate = Mockito.mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOps = Mockito.mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenThrow(new RuntimeException("Redis down"));
        doAnswer(inv -> {
            throw new RuntimeException("Redis down");
        }).when(valueOps).set(anyString(), any(), anyLong(), any(TimeUnit.class));

        FamilyOtpSessionRegistry resilient = new FamilyOtpSessionRegistry(redisTemplate, new ObjectMapper());
        resilient.register("REF-FALLBACK", "9876543210", "pg.citya", 60_000L, 3);

        FamilyOtpSessionRegistry.OtpChallenge resolved =
                resilient.resolveActiveChallenge("REF-FALLBACK", "9876543210", "pg.citya");
        assertNotNull(resolved);
    }
}
