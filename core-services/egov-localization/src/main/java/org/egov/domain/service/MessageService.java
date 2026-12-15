package org.egov.domain.service;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.egov.domain.model.AuthenticatedUser;
import org.egov.domain.model.Message;
import org.egov.domain.model.MessageIdentity;
import org.egov.domain.model.MessageSearchCriteria;
import org.egov.domain.model.Tenant;
import org.egov.persistence.repository.MessageCacheRepository;
import org.egov.persistence.repository.MessageRepository;
import org.egov.web.exception.MessageSearchValidationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import static org.egov.constants.LocalizationConstants.ENGLISH_INDIA;
import static org.egov.constants.LocalizationConstants.INVALID_MODULE;
import static org.egov.constants.LocalizationConstants.INVALID_MODULE_MESSAGE_FORMAT;
import static org.egov.constants.LocalizationConstants.MODULE_REQUIRED;
import static org.egov.constants.LocalizationConstants.MODULE_REQUIRED_MESSAGE;
import static org.egov.constants.LocalizationConstants.TOO_MANY_MODULES;
import static org.egov.constants.LocalizationConstants.TOO_MANY_MODULES_MESSAGE_FORMAT;

/**
 * Creates, updates, deletes, and searches localization messages with tenant/locale hierarchy
 * and per-module Redis caching.
 *
 * <p>For a search with locale {@code mr_IN} and tenant {@code mh.panvel}, computed messages are
 * built by loading each requested module separately: messages are merged up the tenant hierarchy,
 * overridden by more specific tenants, and augmented with English defaults for missing codes.
 *
 * <p>Redis stores raw Postgres rows and computed lists per {@code locale:tenant:module}. Cache
 * bust on create/update/delete invalidates entries for the affected locale and tenant (and
 * derived computed caches for child tenants).
 */
@Service
//@Slf4j
public class MessageService {

	private final MessageRepository messageRepository;
	private final MessageCacheRepository messageCacheRepository;

	/**
	 * Maximum comma-separated module names accepted per search; set via
	 * {@code egov.localization.search.max-modules}. Startup fails if the property is missing.
	 */
	@Value("${egov.localization.search.max-modules}")
	private int maxModulesPerRequest;

	/**
	 * Maximum length of each module name after trimming; set via
	 * {@code egov.localization.search.max-module-name-length}. Startup fails if the property is missing.
	 */
	@Value("${egov.localization.search.max-module-name-length}")
	private int maxModuleNameLength;

	/**
	 * @param messageRepository persistence for localization rows
	 * @param messageCacheRepository Redis cache for raw and computed per-module lists
	 */
	public MessageService(MessageRepository messageRepository, MessageCacheRepository messageCacheRepository) {
		this.messageRepository = messageRepository;
		this.messageCacheRepository = messageCacheRepository;
	}

	/**
	 * Upserts messages for the tenant carried on the first message and busts affected cache keys.
	 *
	 * @param tenant tenant scope for the operation
	 * @param messages messages to upsert (must be non-empty; module/locale taken from the first row)
	 * @param user authenticated caller
	 */
	public void upsert(Tenant tenant, List<Message> messages, AuthenticatedUser user) {

		Message message = messages.get(0);
		messageRepository.upsert(message.getTenant(), message.getLocale(), message.getModule(), messages, user);
		bustCacheEntriesForMessages(tenant, messages);
	}

	/**
	 * Persists new messages and busts cache for their locales.
	 *
	 * @param tenant tenant scope
	 * @param messages rows to insert
	 * @param user authenticated caller
	 */
	public void create(Tenant tenant, List<Message> messages, AuthenticatedUser user) {
		messageRepository.save(messages, user);
		bustCacheEntriesForMessages(tenant, messages);
	}

	/**
	 * Replaces all messages for a single module at the tenant/locale of the first row.
	 *
	 * @param tenant tenant scope
	 * @param messages replacement rows for one module
	 * @param user authenticated caller
	 */
	public void updateMessagesForModule(Tenant tenant, List<Message> messages, AuthenticatedUser user) {
		if (CollectionUtils.isEmpty(messages)) {
			throw new IllegalArgumentException("update message list cannot be empty");
		}
		final Message message = messages.get(0);
		messageRepository.update(message.getTenant(), message.getLocale(), message.getModule(), messages, user);
		bustCacheEntriesForMessages(tenant, messages);
	}

	/** Clears all raw and computed localization caches in Redis. */
	public void bustCache() {
		messageCacheRepository.bustCache();
	}

	/**
	 * Returns localization messages for the search locale and tenant. Requires a non-empty
	 * {@link MessageSearchCriteria#getModule()} value (comma-separated names are trimmed and
	 * split). Each module is loaded and merged separately to bound heap use.
	 *
	 * @param searchCriteria locale, tenant, required module list, and optional codes filter
	 * @return matching messages sorted by code when more than one module is requested
	 * @throws MessageSearchValidationException {@code MODULE_REQUIRED}, {@code TOO_MANY_MODULES}, or
	 *         {@code INVALID_MODULE} when the request is not acceptable
	 */
	public List<Message> getFilteredMessages(MessageSearchCriteria searchCriteria) {
		final List<String> modules = validateAndParseModules(searchCriteria);
		List<Message> messages = new ArrayList<>();
		for (String module : modules) {
			for (Message message : getMessagesForModule(searchCriteria, module)) {
				if (matchesSearchCriteria(message, searchCriteria)) {
					messages.add(message);
				}
			}
		}
		if (modules.size() > 1) {
			messages.sort(Comparator.comparing(Message::getCode));
		}
		return messages;
	}

	/**
	 * Deletes messages by identity and busts cache per affected tenant/locale.
	 *
	 * @param messageIdentities rows to remove
	 */
	public void delete(List<MessageIdentity> messageIdentities) {
		final Map<Tenant, List<MessageIdentity>> tenantToMessageIdentitiesMap = messageIdentities.stream()
				.collect(Collectors.groupingBy(MessageIdentity::getTenant));
		tenantToMessageIdentitiesMap.keySet()
				.forEach(tenant -> deleteMessagesForGivenTenant(tenantToMessageIdentitiesMap, tenant));
	}

	/**
	 * Ensures the search has a valid module list within configured limits.
	 *
	 * @param searchCriteria incoming search parameters
	 * @return distinct trimmed module names to load
	 * @throws MessageSearchValidationException when module is missing or violates limits
	 */
	private List<String> validateAndParseModules(MessageSearchCriteria searchCriteria) {
		if (!searchCriteria.hasEffectiveModule()) {
			throw new MessageSearchValidationException(MODULE_REQUIRED, MODULE_REQUIRED_MESSAGE);
		}
		final List<String> modules = searchCriteria.parseModuleList();
		if (modules.size() > maxModulesPerRequest) {
			throw new MessageSearchValidationException(TOO_MANY_MODULES,
					String.format(TOO_MANY_MODULES_MESSAGE_FORMAT, maxModulesPerRequest));
		}
		for (String module : modules) {
			if (module.length() > maxModuleNameLength) {
				throw new MessageSearchValidationException(INVALID_MODULE,
						String.format(INVALID_MODULE_MESSAGE_FORMAT, maxModuleNameLength));
			}
		}
		return modules;
	}

	private void bustCacheEntriesForMessages(Tenant tenant, List<Message> messages) {
		final List<MessageIdentity> messageIdentities = messages.stream().map(Message::getMessageIdentity)
				.collect(Collectors.toList());
		bustCacheEntriesForMessageIdentities(tenant, messageIdentities);
	}

	private void bustCacheEntriesForMessageIdentities(Tenant tenant, List<MessageIdentity> messageIdentities) {
		messageIdentities.stream().map(MessageIdentity::getLocale).distinct()
				.forEach(locale -> bustCacheEntry(tenant, locale));
	}

	private void bustCacheEntry(Tenant tenant, String locale) {
		messageCacheRepository.bustCacheEntry(locale, tenant);
	}

	/**
	 * Whether a computed message belongs in the response. The locale and tenant must match
	 * the request. When codes are present, the message code must be one of them.
	 *
	 * @param message candidate from the module's computed list
	 * @param searchCriteria search locale, tenant, and optional codes
	 * @return {@code true} when the message should be returned
	 */
	private boolean matchesSearchCriteria(Message message, MessageSearchCriteria searchCriteria) {
		if (!searchCriteria.getLocale().equals(message.getLocale())
				|| !searchCriteria.getTenantId().getTenantId().equals(message.getTenant())) {
			return false;
		}
		return CollectionUtils.isEmpty(searchCriteria.getCodes()) || searchCriteria.getCodes().contains(message.getCode());
	}

	/**
	 * Computed messages for a single module. Returns the per-module Redis entry when present,
	 * and otherwise merges Postgres rows for that module and caches the result. Holding one
	 * module at a time keeps the search heap bounded by that module rather than the catalog.
	 *
	 * @param searchCriteria locale and tenant used as the cache identity
	 * @param module module to load
	 * @return computed messages for that module, including English fallbacks for missing codes
	 */
	private List<Message> getMessagesForModule(MessageSearchCriteria searchCriteria, String module) {
		final List<Message> cachedMessages = messageCacheRepository.getComputedMessages(searchCriteria.getLocale(),
				searchCriteria.getTenantId(), module);
		if (cachedMessages != null) {
			return cachedMessages;
		}
		final List<Message> computedMessages = computeMessageList(searchCriteria.getLocale(),
				searchCriteria.getTenantId(), module);
		if (!computedMessages.isEmpty()) {
			messageCacheRepository.cacheComputedMessages(searchCriteria.getLocale(), searchCriteria.getTenantId(),
					module, computedMessages);
		}
		return computedMessages;
	}

	private void deleteMessagesForGivenTenant(Map<Tenant, List<MessageIdentity>> tenantToMessageIdentitiesMap,
			Tenant tenant) {
		final List<MessageIdentity> messageIdentitiesForGivenTenant = tenantToMessageIdentitiesMap.get(tenant);
		final Map<String, List<MessageIdentity>> localeToMessageIdentitiesMap = messageIdentitiesForGivenTenant.stream()
				.collect(Collectors.groupingBy(MessageIdentity::getLocale));
		localeToMessageIdentitiesMap.keySet()
				.forEach(locale -> deleteMessagesForGivenLocale(tenant, localeToMessageIdentitiesMap, locale));
		bustCacheEntriesForMessageIdentities(tenant, messageIdentitiesForGivenTenant);
	}

	private void deleteMessagesForGivenLocale(Tenant tenant,
			Map<String, List<MessageIdentity>> localeToMessageIdentitiesMap, String locale) {
		final List<MessageIdentity> messageIdentitiesForGivenLocale = localeToMessageIdentitiesMap.get(locale);
		final Map<String, List<MessageIdentity>> moduleToMessageIdentitiesMap = messageIdentitiesForGivenLocale.stream()
				.collect(Collectors.groupingBy(MessageIdentity::getModule));
		moduleToMessageIdentitiesMap.keySet()
				.forEach(module -> deleteMessagesForGivenModule(tenant, locale, moduleToMessageIdentitiesMap, module));
	}

	private void deleteMessagesForGivenModule(Tenant tenant, String locale,
			Map<String, List<MessageIdentity>> moduleToMessageIdentitiesMap, String module) {
		final List<MessageIdentity> messageIdentitiesForGivenModule = moduleToMessageIdentitiesMap.get(module);
		final List<String> codes = getCodesForGivenMessage(messageIdentitiesForGivenModule);
		messageRepository.delete(tenant.getTenantId(), locale, module, codes);
	}

	private List<String> getCodesForGivenMessage(List<MessageIdentity> messageIdentitiesForGivenModule) {
		return messageIdentitiesForGivenModule.stream().map(MessageIdentity::getCode).collect(Collectors.toList());
	}

	/**
	 * Merges tenant-hierarchy messages for one module with English defaults for missing codes.
	 *
	 * @param locale requested locale
	 * @param tenant tenant whose hierarchy is walked
	 * @param module module to compute
	 * @return sorted computed messages for the module
	 */
	private List<Message> computeMessageList(String locale, Tenant tenant, String module) {
		final Collection<Message> messagesForGivenLocale = getMessagesForGivenLocale(locale, tenant, module);
		List<Message> defaultMessages = getDefaultMessagesForMissingCodes(messagesForGivenLocale, module);
		return Stream.concat(messagesForGivenLocale.stream(), defaultMessages.stream())
				.sorted(Comparator.comparing(Message::getCode)).collect(Collectors.toList());
	}

	/**
	 * English default-tenant messages for codes not present in the requested locale.
	 *
	 * @param messagesForGivenLocale messages already resolved for the locale
	 * @param module module being computed
	 * @return fallback messages in English
	 */
	private List<Message> getDefaultMessagesForMissingCodes(Collection<Message> messagesForGivenLocale, String module) {
		final List<Message> messagesInEnglishForDefaultTenant = fetchMessageFromRepository(ENGLISH_INDIA,
				new Tenant(Tenant.DEFAULT_TENANT), module);

        Set<String> messageCodesInGivenLanguage = new HashSet<>();

        messagesForGivenLocale.forEach(message -> {
            messageCodesInGivenLanguage.add(message.getModule()+message.getCode());
        });

		return getEnglishMessagesForCodesNotPresentInLocalLanguage(messageCodesInGivenLanguage,
				messagesInEnglishForDefaultTenant);
	}

	/**
	 * Applies tenant-hierarchy precedence for one module at the given locale.
	 *
	 * @param locale message locale
	 * @param tenant search tenant
	 * @param module module name
	 * @return de-duplicated messages with more specific tenants winning
	 */
	private Collection<Message> getMessagesForGivenLocale(String locale, Tenant tenant, String module) {
		final Map<String, Message> codeToMessageMap = new HashMap<>();
		final List<Message> messages = tenant.getTenantHierarchy().stream()
				.map(tenantItem -> fetchMessageFromRepository(locale, tenantItem, module)).flatMap(List::stream)
				.collect(Collectors.toList());

		messages.forEach(message -> {
			final Message matchingMessage = codeToMessageMap.get(message.getModule()+message.getCode());
			if (matchingMessage == null) {
				codeToMessageMap.put(message.getModule()+message.getCode(), message);
			} else {
				if (message.isMoreSpecificComparedTo(matchingMessage)) {
					codeToMessageMap.put(message.getModule()+message.getCode(), message);
				}
			}
		});

		return codeToMessageMap.values();
	}

	private List<Message> getEnglishMessagesForCodesNotPresentInLocalLanguage(Set<String> messageCodesForGivenLocale,
			List<Message> messagesInEnglish) {
		return messagesInEnglish.stream().filter(message -> !messageCodesForGivenLocale.contains(message.getModule()+message.getCode()))
				.collect(Collectors.toList());
	}

	/**
	 * Loads raw Postgres rows for a locale/tenant/module, using Redis when populated.
	 *
	 * @param locale row locale
	 * @param tenant row tenant
	 * @param module row module
	 * @return messages from cache or database (empty lists are not cached)
	 */
	private List<Message> fetchMessageFromRepository(String locale, Tenant tenant, String module) {
		final List<Message> cachedMessages = messageCacheRepository.getMessages(locale, tenant, module);
		if (cachedMessages != null) {
			return cachedMessages;
		}
		List<Message> messages = messageRepository.findByTenantIdLocaleAndModule(tenant, locale, module);
		if (messages == null) {
			messages = Collections.emptyList();
		}
		if (!messages.isEmpty()) {
			messageCacheRepository.cacheMessages(locale, tenant, module, messages);
		}
		return messages;
	}

}
