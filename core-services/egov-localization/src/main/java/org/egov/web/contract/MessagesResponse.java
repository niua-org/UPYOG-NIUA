package org.egov.web.contract;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.stream.Collectors;

/**
 * API wrapper for a list of localization messages returned by search and mutation endpoints.
 */
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class MessagesResponse {

	private List<Message> messages;

	/**
	 * Builds the API response from domain messages.
	 *
	 * @param domainMessages messages returned by the service (may be empty, never null)
	 * @return response wrapping one contract {@link Message} per domain message, order preserved
	 */
	public static MessagesResponse fromDomainMessages(List<org.egov.domain.model.Message> domainMessages) {
		return new MessagesResponse(domainMessages.stream().map(Message::new).collect(Collectors.toList()));
	}

}