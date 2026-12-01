package org.upyog.family.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * Reusable Redis operations wrapper with exception-safe fallback metadata and JSON conversion
 * for distributed OTP sessions, consent tokens, and rate-limit counters.
 */
@Slf4j
public class RedisSessionStore {

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final String logTag;

    /**
     * Captures whether Redis actually serviced the read so callers know whether to fall back locally.
     *
     * @param <T> deserialized payload type
     */
    @Getter
    public static final class ReadResult<T> {
        private final boolean queried;
        private final T value;

        private ReadResult(boolean queried, T value) {
            this.queried = queried;
            this.value = value;
        }
    }

    /**
     * Creates a Redis session store wrapper.
     *
     * @param redisTemplate optional Spring RedisTemplate; when {@code null}, operations safely no-op
     * @param objectMapper  Jackson ObjectMapper used to convert deserialized maps to typed POJOs
     * @param logTag        component tag used in warning logs on Redis errors
     */
    public RedisSessionStore(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper, String logTag) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.logTag = StringUtils.defaultIfBlank(logTag, "REDIS-SESSION");
    }

    /**
     * Stores {@code value} in Redis under {@code key} with a positive millisecond TTL.
     *
     * @param key   Redis key
     * @param value serializable payload
     * @param ttlMs expiration time in milliseconds
     */
    public void put(String key, Object value, long ttlMs) {
        if (redisTemplate == null || StringUtils.isBlank(key) || value == null || ttlMs <= 0) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key, value, ttlMs, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            log.warn("[{}] Redis write failed for key {}: {}", logTag, MaskUtils.maskIdentifier(key), e.getMessage());
        }
    }

    /**
     * Reads and converts a cached entry from Redis.
     *
     * @param key  Redis key
     * @param type target POJO class
     * @param <T>  target POJO type
     * @return {@link ReadResult} indicating whether Redis was queried and the converted value if present
     */
    public <T> ReadResult<T> get(String key, Class<T> type) {
        if (redisTemplate == null || StringUtils.isBlank(key)) {
            return new ReadResult<>(false, null);
        }
        try {
            Object cached = redisTemplate.opsForValue().get(key);
            return new ReadResult<>(true, convert(cached, type));
        } catch (Exception e) {
            log.warn("[{}] Redis read failed for key {}: {}", logTag, MaskUtils.maskIdentifier(key), e.getMessage());
            return new ReadResult<>(false, null);
        }
    }

    /**
     * Atomically retrieves and deletes an entry using Redis GETDEL.
     *
     * @param key  Redis key
     * @param type target POJO class
     * @param <T>  target POJO type
     * @return {@link ReadResult} indicating whether Redis was queried and the removed value if present
     */
    public <T> ReadResult<T> getAndDelete(String key, Class<T> type) {
        if (redisTemplate == null || StringUtils.isBlank(key)) {
            return new ReadResult<>(false, null);
        }
        try {
            Object cached = redisTemplate.opsForValue().getAndDelete(key);
            return new ReadResult<>(true, convert(cached, type));
        } catch (Exception e) {
            log.warn("[{}] Redis getAndDelete failed for key {}: {}", logTag, MaskUtils.maskIdentifier(key), e.getMessage());
            return new ReadResult<>(false, null);
        }
    }

    /**
     * Deletes one or more Redis keys when present.
     *
     * @param keys keys to remove
     */
    public void delete(String... keys) {
        if (redisTemplate == null || keys == null) {
            return;
        }
        for (String key : keys) {
            if (StringUtils.isBlank(key)) {
                continue;
            }
            try {
                redisTemplate.delete(key);
            } catch (Exception e) {
                log.warn("[{}] Redis delete failed for key {}: {}", logTag, MaskUtils.maskIdentifier(key), e.getMessage());
            }
        }
    }

    /**
     * Reads an integer counter stored in Redis.
     *
     * @param key Redis counter key
     * @return parsed integer value, or {@code null} if missing, unavailable, or unparseable
     */
    public Integer getInt(String key) {
        if (redisTemplate == null || StringUtils.isBlank(key)) {
            return null;
        }
        try {
            Object val = redisTemplate.opsForValue().get(key);
            if (val instanceof Number) {
                return ((Number) val).intValue();
            }
            if (val != null) {
                return Integer.parseInt(val.toString().trim());
            }
        } catch (Exception e) {
            log.warn("[{}] Redis integer read failed for key {}: {}", logTag, MaskUtils.maskIdentifier(key), e.getMessage());
        }
        return null;
    }

    /**
     * Atomically increments a Redis counter and applies {@code ttlMs} when newly initialized.
     *
     * @param key   Redis counter key
     * @param ttlMs expiration in milliseconds applied when the counter reaches 1
     * @return incremented value, or {@code null} if Redis is unavailable or failed
     */
    public Long incrementWithTtl(String key, long ttlMs) {
        if (redisTemplate == null || StringUtils.isBlank(key)) {
            return null;
        }
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L && ttlMs > 0) {
                redisTemplate.expire(key, ttlMs, TimeUnit.MILLISECONDS);
            }
            return count;
        } catch (Exception e) {
            log.warn("[{}] Redis increment failed for key {}: {}", logTag, MaskUtils.maskIdentifier(key), e.getMessage());
            return null;
        }
    }

    /**
     * Decrements a Redis counter when rolling back a reservation.
     *
     * @param key Redis counter key
     */
    public void decrement(String key) {
        if (redisTemplate == null || StringUtils.isBlank(key)) {
            return;
        }
        try {
            redisTemplate.opsForValue().decrement(key);
        } catch (Exception e) {
            log.warn("[{}] Redis decrement failed for key {}: {}", logTag, MaskUtils.maskIdentifier(key), e.getMessage());
        }
    }

    private <T> T convert(Object cached, Class<T> type) {
        if (cached == null) {
            return null;
        }
        if (type.isInstance(cached)) {
            return type.cast(cached);
        }
        try {
            return objectMapper.convertValue(cached, type);
        } catch (Exception e) {
            log.warn("[{}] Failed to convert cached Redis entry to {}: {}", logTag, type.getSimpleName(), e.getMessage());
            return null;
        }
    }
}
