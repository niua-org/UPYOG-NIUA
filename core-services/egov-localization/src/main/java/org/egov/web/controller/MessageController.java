package org.egov.web.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.egov.domain.model.MessageRequest;
import org.egov.domain.model.MessageSearchCriteria;
import org.egov.domain.model.Tenant;
import org.egov.domain.service.MessageService;
import org.egov.web.exception.MessageSearchValidationException;
import org.egov.web.contract.*;
import org.egov.web.exception.InvalidMessageRequest;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * REST API for searching and managing localization messages. Search endpoints require
 * {@code module} as a comma-separated list of module names (see {@link MessageSearchCriteria}).
 */
@RestController
@Validated
@RequestMapping("/messages")
public class MessageController {

	private static final String MODULE_REQUIRED = "MODULE_REQUIRED";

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
	 * @param module required comma-separated module names
	 * @param tenantId tenant id
	 * @param codes optional filter by message codes
	 * @return messages matching the criteria
	 */
	@GetMapping()
	public MessagesResponse getMessagesForLocale(@RequestParam("locale") String locale,
			@RequestParam(value = "module", required = false) String module,
			@RequestParam("tenantId") String tenantId,
			@RequestParam(value = "codes", required = false) Set<String> codes) {
		return searchMessages(locale, module, tenantId, codes);
	}

	/**
	 * Search messages (POST variant of {@link #getMessagesForLocale}).
	 *
	 * @param locale message locale
	 * @param module required comma-separated module names
	 * @param tenantId tenant id
	 * @param codes optional filter by message codes
	 * @return messages matching the criteria
	 */
	@PostMapping("/v1/_search")
	public MessagesResponse getMessages(@RequestParam("locale") String locale,
			@RequestParam(value = "module", required = false) String module,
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

		List<org.egov.domain.model.Message> domainMessages = messageService
				.getFilteredMessages(messageRequest.getMessageSearchCriteria());
		return createResponse(domainMessages);
	}

	@PostMapping("/v1/_upsert")
	public MessagesResponse upsertMessages(@Valid @RequestBody CreateMessagesRequest messageRequest,
			BindingResult bindingResult) {

		if (bindingResult.hasErrors())
			throw new InvalidMessageRequest(bindingResult.getFieldErrors());

		final List<org.egov.domain.model.Message> messages = messageRequest.toDomainMessages();
		messageService.upsert(messageRequest.getTenant(), messages, messageRequest.getAuthenticatedUser());
		return createResponse(messages);
	}

	@PostMapping("/v1/_create")
	public MessagesResponse createMessages(@Valid @RequestBody CreateMessagesRequest messageRequest,
			BindingResult bindingResult) {

		if (bindingResult.hasErrors())
			throw new InvalidMessageRequest(bindingResult.getFieldErrors());

		final List<org.egov.domain.model.Message> messages = messageRequest.toDomainMessages();
		messageService.create(messageRequest.getTenant(), messages, messageRequest.getAuthenticatedUser());
		return createResponse(messages);
	}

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
			throw new MessageSearchValidationException(MODULE_REQUIRED, "Search requires at least one module name");
		}
		final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder().locale(locale)
				.tenantId(new Tenant(tenantId)).codes(codes).module(module).build();
		List<org.egov.domain.model.Message> domainMessages = messageService.getFilteredMessages(searchCriteria);
		return createResponse(domainMessages);
	}

	private MessagesResponse createResponse(List<org.egov.domain.model.Message> domainMessages) {
		return new MessagesResponse(domainMessages.stream().map(Message::new).collect(Collectors.toList()));
	}

	@PostMapping(value = "/v1/_update")
	public MessagesResponse update(@RequestBody @Valid final UpdateMessageRequest messageRequest,
			final BindingResult bindingResult) {
		if (bindingResult.hasErrors()) {
			throw new InvalidMessageRequest(bindingResult.getFieldErrors());
		}
		final List<org.egov.domain.model.Message> messages = messageRequest.toDomainMessages();
		messageService.updateMessagesForModule(messageRequest.getTenant(), messages,
				messageRequest.getAuthenticatedUser());
		return createResponse(messages);
	}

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