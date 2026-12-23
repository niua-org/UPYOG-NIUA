package org.upyog.family.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RedisSessionStoreTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOps;

    private RedisSessionStore store;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        store = new RedisSessionStore(redisTemplate, new ObjectMapper(), "TEST");
    }

    @Test
    void putAndGet_Success() {
        store.put("key-1", Map.of("v", 1), 1000);
        verify(valueOps).set(eq("key-1"), any(), eq(1000L), eq(TimeUnit.MILLISECONDS));
        when(valueOps.get("key-1")).thenReturn(Map.of("v", 1));
        RedisSessionStore.ReadResult<Map> result = store.get("key-1", Map.class);
        assertTrue(result.isQueried());
        assertEquals(1, ((Number) result.getValue().get("v")).intValue());
    }

    @Test
    void getAndDelete_IncrementAndDecrement() {
        when(valueOps.getAndDelete("k")).thenReturn("raw");
        RedisSessionStore.ReadResult<String> deleted = store.getAndDelete("k", String.class);
        assertTrue(deleted.isQueried());
        assertEquals("raw", deleted.getValue());

        when(valueOps.increment("ctr")).thenReturn(1L);
        assertEquals(1L, store.incrementWithTtl("ctr", 500));
        verify(redisTemplate).expire("ctr", 500L, TimeUnit.MILLISECONDS);

        store.decrement("ctr");
        verify(valueOps).decrement("ctr");
        when(valueOps.get("n")).thenReturn(42);
        assertEquals(42, store.getInt("n"));
    }

    @Test
    void nullRedisTemplate_NoOps() {
        RedisSessionStore noop = new RedisSessionStore(null, null, null);
        noop.put("k", "v", 10);
        RedisSessionStore.ReadResult<String> read = noop.get("k", String.class);
        assertFalse(read.isQueried());
        assertNull(read.getValue());
    }

    @Test
    void redisErrors_ReturnSafely() {
        doThrow(new RuntimeException("down")).when(valueOps).get(anyString());
        RedisSessionStore.ReadResult<String> read = store.get("bad", String.class);
        assertFalse(read.isQueried());
        store.delete("k1", "  ");
        verify(redisTemplate).delete("k1");
    }
}