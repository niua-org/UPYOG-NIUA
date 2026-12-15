package org.egov.persistence.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.domain.model.Message;
import org.egov.domain.model.Tenant;
import org.egov.persistence.dto.MessageCacheEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Redis-backed cache for raw Postgres message rows and computed per-tenant message lists.
 * Hash fields use {@code locale:tenant:module}; computed entries may also use legacy
 * {@code locale:tenant} keys without a module suffix.
 */
@Service
public class MessageCacheRepository {

	private static final String MESSAGES_HASH_KEY = "messages";
	private static final String COMPUTED_MESSAGES_HASH_KEY = "computedMessages";
	private StringRedisTemplate stringRedisTemplate;
	private ObjectMapper objectMapper;
    public static final Logger logger = LoggerFactory.getLogger(MessageCacheRepository.class);

	/**
	 * @param stringRedisTemplate Redis client for localization hashes
	 * @param objectMapper JSON serializer for {@link MessageCacheEntry}
	 */
	public MessageCacheRepository(StringRedisTemplate stringRedisTemplate, ObjectMapper objectMapper) {
		this.stringRedisTemplate = stringRedisTemplate;
		this.objectMapper = objectMapper;
	}

	/** Deletes all raw and computed localization data from Redis. */
	public void bustCache() {
		stringRedisTemplate.delete(MESSAGES_HASH_KEY);
		bustAllComputedMessagesCache();
	}

	/**
	 * Invalidates cache entries affected by a change at the given locale and tenant. Raw Postgres
	 * rows are cleared only for that tenant (and its modules), not for child city tenants. Computed
	 * caches for the tenant and descendant tenants are cleared.
	 *
	 * @param locale locale of the changed messages
	 * @param tenant tenant that was updated
	 */
	public void bustCacheEntry(String locale, Tenant tenant) {
		bustRawMessagesCacheEntry(locale, tenant);
		bustComputedMessagesCache(locale, tenant);
	}

	/**
	 * Computed messages cached for one locale, tenant, and module.
	 *
	 * @param locale requested locale
	 * @param tenant requested tenant
	 * @param module module whose computed list is stored apart from other modules
	 * @return cached messages, or {@code null} on a cache miss
	 */
	public List<Message> getComputedMessages(String locale, Tenant tenant, String module) {
		return getMessages(locale, tenant, module, COMPUTED_MESSAGES_HASH_KEY);
	}

	/**
	 * Stores the computed message list for one module. The Redis field is
	 * {@code locale:tenant:module}, so the cached value is limited to that module.
	 *
	 * @param locale requested locale
	 * @param tenant requested tenant
	 * @param module module this list was computed for
	 * @param messages computed messages to cache
	 */
	public void cacheComputedMessages(String locale, Tenant tenant, String module, List<Message> messages) {
		putMessages(locale, tenant, module, COMPUTED_MESSAGES_HASH_KEY, messages);
	}

	/**
	 * Raw Postgres messages cached for one locale, tenant, and module.
	 *
	 * @param locale message locale
	 * @param tenant tenant the rows belong to
	 * @param module module the rows belong to
	 * @return cached messages, or {@code null} on a cache miss
	 */
	public List<Message> getMessages(String locale, Tenant tenant, String module) {
		return getMessages(locale, tenant, module, MESSAGES_HASH_KEY);
	}

	/**
	 * Stores raw Postgres messages for one module under the field {@code locale:tenant:module}.
	 *
	 * @param locale message locale
	 * @param tenant tenant the rows belong to
	 * @param module module the rows belong to
	 * @param messages rows read from Postgres
	 */
	public void cacheMessages(String locale, Tenant tenant, String module, List<Message> messages) {
		putMessages(locale, tenant, module, MESSAGES_HASH_KEY, messages);
	}

	/**
	 * Drops raw message hash fields for the exact tenant (and its modules), not child city tenants.
	 *
	 * @param locale locale of the busted rows
	 * @param tenant tenant id whose raw cache is cleared
	 */
	private void bustRawMessagesCacheEntry(String locale, Tenant tenant) {
		String messageKey = getKey(locale, tenant.getTenantId());
		getMatchingHashKeys(MESSAGES_HASH_KEY, messageKey, true)
				.forEach(key -> stringRedisTemplate.opsForHash().delete(MESSAGES_HASH_KEY, key));
	}

	private void bustComputedMessagesCache(String locale, Tenant tenant) {
		if (tenant.isDefaultTenant()) {
			bustAllComputedMessagesCache();
		} else {
			deleteMatchingSubTenantCacheKeys(locale, tenant);
		}
	}

	private void bustAllComputedMessagesCache() {
		stringRedisTemplate.delete(COMPUTED_MESSAGES_HASH_KEY);
	}

	private void deleteMatchingSubTenantCacheKeys(String locale, Tenant tenant) {
		getMatchingSubTenantCacheKeys(locale, tenant).forEach(this::deleteComputedMessageCacheEntry);
	}

	private Long deleteComputedMessageCacheEntry(String cacheKey) {
		return stringRedisTemplate.opsForHash().delete(COMPUTED_MESSAGES_HASH_KEY, cacheKey);
	}

	/**
	 * Computed-message hash fields for a tenant and its descendants (locale:tenant prefix).
	 *
	 * @param locale locale prefix
	 * @param tenant parent tenant
	 * @return stream of matching Redis hash field names
	 */
	private Stream<String> getMatchingSubTenantCacheKeys(String locale, Tenant tenant) {
		String parentCacheKey = getKey(locale, tenant.getTenantId());
		return getMatchingHashKeys(COMPUTED_MESSAGES_HASH_KEY, parentCacheKey, false);
	}

	/**
	 * Hash field names for cache bust. Uses {@code HKEYS}, which returns names only, so bust
	 * does not pull cached message JSON into the heap.
	 *
	 * @param hashKey Redis hash to scan
	 * @param keyFragment locale and tenant prefix, for example {@code en_IN:mh.panvel}
	 * @param rawMessagesOnly when {@code true}, matches only this tenant's raw rows (not child
	 *        city tenants); when {@code false}, also matches descendant tenant computed keys
	 * @return matching field names; empty when the hash has none
	 */
	private Stream<String> getMatchingHashKeys(String hashKey, String keyFragment, boolean rawMessagesOnly) {
		Set<Object> keys = stringRedisTemplate.opsForHash().keys(hashKey);
		if (keys == null || keys.isEmpty()) {
			return Stream.empty();
		}
		return keys.stream().map(key -> (String) key)
				.filter(key -> matchesCacheBustKey(key, keyFragment, rawMessagesOnly));
	}

	/**
	 * Matches cache hash fields to a locale:tenant bust prefix without false positives such as
	 * {@code en_IN:pbx} matching {@code en_IN:pb}.
	 *
	 * @param hashField Redis hash field name
	 * @param keyFragment locale:tenant prefix to bust
	 * @param rawMessagesOnly when {@code true}, child tenants ({@code .}) are excluded
	 * @return whether this field should be deleted for the bust operation
	 */
	private boolean matchesCacheBustKey(String hashField, String keyFragment, boolean rawMessagesOnly) {
		if (hashField.equals(keyFragment)) {
			return true;
		}
		if (hashField.startsWith(keyFragment + ":")) {
			return true;
		}
		if (rawMessagesOnly) {
			return false;
		}
		return hashField.startsWith(keyFragment + ".");
	}

	/**
	 * Reads a cached message list from the given Redis hash.
	 *
	 * @param locale message locale
	 * @param tenant tenant id
	 * @param module module name
	 * @param hashKey {@link #MESSAGES_HASH_KEY} or {@link #COMPUTED_MESSAGES_HASH_KEY}
	 * @return cached messages, or {@code null} on a miss
	 */
	private List<Message> getMessages(String locale, Tenant tenant, String module, String hashKey) {
		String messageKey = getKey(locale, tenant.getTenantId(), module);
		final String entry = (String) stringRedisTemplate.opsForHash().get(hashKey, messageKey);
		if (entry != null) {
			final MessageCacheEntry messageCacheEntry;
			try {
				messageCacheEntry = objectMapper.readValue(entry, MessageCacheEntry.class);
				return messageCacheEntry.getDomainMessages();
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		}
		return null;
	}

	/**
	 * Serializes and stores a message list in Redis under {@code locale:tenant:module}.
	 *
	 * @param locale message locale
	 * @param tenant tenant id
	 * @param module module name
	 * @param hashKey target Redis hash
	 * @param messages payload to cache
	 */
	private void putMessages(String locale, Tenant tenant, String module, String hashKey, List<Message> messages) {
		String messageKey = getKey(locale, tenant.getTenantId(), module);
		final MessageCacheEntry messageCacheEntry = new MessageCacheEntry(messages);
		try {
			final String cacheEntry = objectMapper.writeValueAsString(messageCacheEntry);
			stringRedisTemplate.opsForHash().put(hashKey, messageKey, cacheEntry);
		} catch (JsonProcessingException e) {
			logger.error("Exception occurred while processing JSON: " + e.getMessage());
		}
	}

	private String getKey(String locale, String tenant) {
		return String.format("%s:%s", locale, tenant);
	}

	/**
	 * Redis hash field for one module, shaped as {@code locale:tenant:module}.
	 *
	 * @param locale message locale
	 * @param tenant tenant id
	 * @param module module name
	 * @return field name used for both raw and computed cache entries
	 */
	private String getKey(String locale, String tenant, String module) {
		return String.format("%s:%s:%s", locale, tenant, module);
	}

}
