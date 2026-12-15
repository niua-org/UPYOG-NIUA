package org.egov.web.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.egov.domain.model.Message;
import org.egov.domain.model.MessageRequest;
import org.egov.domain.model.MessageSearchCriteria;
import org.egov.domain.model.Tenant;
import org.egov.domain.service.MessageService;
import org.egov.web.contract.CacheBustResponse;
import org.egov.web.contract.CreateMessagesRequest;
import org.egov.web.contract.DeleteMessagesRequest;
import org.egov.web.contract.DeleteMessagesResponse;
import org.egov.web.contract.MessagesResponse;
import org.egov.web.contract.UpdateMessageRequest;
import org.egov.web.exception.InvalidMessageRequest;
import org.egov.web.exception.MessageSearchValidationException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.egov.constants.LocalizationConstants.MODULE_PARAM;
import static org.egov.constants.LocalizationConstants.MODULE_REQUIRED;
import static org.egov.constants.LocalizationConstants.MODULE_REQUIRED_MESSAGE;

/**
 * REST API for searching and managing localization messages. Search endpoints require
 * {@code module} as a comma-separated list of module names (see {@link MessageSearchCriteria}).
 */
@RestController
@Validated
@RequestMapping("/messages")
public class MessageController {

	private final MessageService messageService;

	/**
	 * @param messageService domain service for message search and persistence
	 */
	public MessageController(MessageService messageService) {
		this.messageService = messageService;
	}

	/**
	 * Search messages for a locale and tenant.
	 *
	 * @param locale message locale (for example {@code en_IN})
	 * @param module required comma-separated module names; missing or blank returns HTTP 400
	 *        {@code MODULE_REQUIRED}
	 * @param tenantId tenant id
	 * @param codes optional filter by message codes
	 * @return messages matching the criteria
	 */
	@GetMapping()
	public MessagesResponse getMessagesForLocale(@RequestParam("locale") String locale,
			@RequestParam(value = MODULE_PARAM) String module,
			@RequestParam("tenantId") String tenantId,
			@RequestParam(value = "codes", required = false) Set<String> codes) {
		return searchMessages(locale, module, tenantId, codes);
	}

	/**
	 * Search messages (POST variant of {@link #getMessagesForLocale}).
	 *
	 * @param locale message locale
	 * @param module required comma-separated module names; missing or blank returns HTTP 400
	 *        {@code MODULE_REQUIRED}
	 * @param tenantId tenant id
	 * @param codes optional filter by message codes
	 * @return messages matching the criteria
	 */
	@PostMapping("/v1/_search")
	public MessagesResponse getMessages(@RequestParam("locale") String locale,
			@RequestParam(value = MODULE_PARAM) String module,
			@RequestParam("tenantId") @Size(max = 256) String tenantId,
			@RequestParam(value = "codes", required = false) Set<String> codes) {
		return searchMessages(locale, module, tenantId, codes);
	}

	/**
	 * Search messages with criteria in the request body (v2).
	 *
	 * @param messageRequest wrapper containing {@link MessageSearchCriteria}
	 * @return messages matching the criteria
	 */
	@PostMapping("/v2/_search")
	public MessagesResponse getMessages(@RequestBody MessageRequest messageRequest) {
		List<Message> domainMessages = messageService.getFilteredMessages(messageRequest.getMessageSearchCriteria());
		return MessagesResponse.fromDomainMessages(domainMessages);
	}

	/**
	 * Upserts messages from the request body and busts affected cache entries.
	 *
	 * @param messageRequest create/upsert payload
	 * @param bindingResult binding result for bean validation
	 * @return persisted messages
	 */
	@PostMapping("/v1/_upsert")
	public MessagesResponse upsertMessages(@Valid @RequestBody CreateMessagesRequest messageRequest,
			BindingResult bindingResult) {

		if (bindingResult.hasErrors()) {
			throw new InvalidMessageRequest(bindingResult.getFieldErrors());
		}

		final List<Message> messages = messageRequest.toDomainMessages();
		messageService.upsert(messageRequest.getTenant(), messages, messageRequest.getAuthenticatedUser());
		return MessagesResponse.fromDomainMessages(messages);
	}

	/**
	 * Creates new messages from the request body.
	 *
	 * @param messageRequest create payload
	 * @param bindingResult binding result for bean validation
	 * @return created messages
	 */
	@PostMapping("/v1/_create")
	public MessagesResponse createMessages(@Valid @RequestBody CreateMessagesRequest messageRequest,
			BindingResult bindingResult) {

		if (bindingResult.hasErrors()) {
			throw new InvalidMessageRequest(bindingResult.getFieldErrors());
		}

		final List<Message> messages = messageRequest.toDomainMessages();
		messageService.create(messageRequest.getTenant(), messages, messageRequest.getAuthenticatedUser());
		return MessagesResponse.fromDomainMessages(messages);
	}

	/**
	 * Clears all localization data from the Redis cache.
	 *
	 * @return acknowledgment with {@code successful=true}
	 */
	@PostMapping("/cache-bust")
	public CacheBustResponse clearMessagesCache() {
		messageService.bustCache();
		return new CacheBustResponse(null, true);
	}

	/**
	 * Shared GET/POST v1 search: validates {@code module} then delegates to the service.
	 *
	 * @param locale message locale
	 * @param module comma-separated module names (required)
	 * @param tenantId tenant id
	 * @param codes optional code filter
	 * @return API response wrapper
	 */
	private MessagesResponse searchMessages(String locale, String module, String tenantId, Set<String> codes) {
		if (isBlank(module)) {
			throw new MessageSearchValidationException(MODULE_REQUIRED, MODULE_REQUIRED_MESSAGE);
		}
		final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder().locale(locale)
				.tenantId(new Tenant(tenantId)).codes(codes).module(module).build();
		List<Message> domainMessages = messageService.getFilteredMessages(searchCriteria);
		return MessagesResponse.fromDomainMessages(domainMessages);
	}

	/**
	 * Replaces messages for one module from the request body.
	 *
	 * @param messageRequest update payload
	 * @param bindingResult binding result for bean validation
	 * @return updated messages
	 */
	@PostMapping(value = "/v1/_update")
	public MessagesResponse update(@RequestBody @Valid final UpdateMessageRequest messageRequest,
			final BindingResult bindingResult) {
		if (bindingResult.hasErrors()) {
			throw new InvalidMessageRequest(bindingResult.getFieldErrors());
		}
		final List<Message> messages = messageRequest.toDomainMessages();
		messageService.updateMessagesForModule(messageRequest.getTenant(), messages,
				messageRequest.getAuthenticatedUser());
		return MessagesResponse.fromDomainMessages(messages);
	}

	/**
	 * Deletes messages identified in the request body.
	 *
	 * @param deleteMessagesRequest delete payload
	 * @param bindingResult binding result for bean validation
	 * @return delete acknowledgment
	 */
	@PostMapping(value = "/v1/_delete")
	public DeleteMessagesResponse delete(@RequestBody @Valid final DeleteMessagesRequest deleteMessagesRequest,
			final BindingResult bindingResult) {
		if (bindingResult.hasErrors()) {
			throw new InvalidMessageRequest(bindingResult.getFieldErrors());
		}
		messageService.delete(deleteMessagesRequest.getMessageIdentities());
		return new DeleteMessagesResponse(true);
	}

}