package org.egov.domain.model;

import static org.apache.commons.lang3.StringUtils.isEmpty;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;


/**
 * Criteria for localization message search. {@link #module} is required on the API and may
 * contain several module names separated by commas; each segment is trimmed (for example
 * {@code "rainmaker-common, rainmaker-pt"}).
 */
@Getter
@Builder
@EqualsAndHashCode
@NoArgsConstructor
@AllArgsConstructor
public class MessageSearchCriteria {

	private Tenant tenantId;

	@Size(max = 255)
	private String locale;

	/** Comma-separated list of module names to load; each name is trimmed. */
	@Size(max = 255)
	private String module;
	
	private Set<String> codes;

	/**
	 * @return {@code true} when {@link #module} is null or blank (before comma splitting)
	 */
	public boolean isModuleAbsent() {
		return isEmpty(module);
	}

	/**
	 * Splits the {@code module} request value on commas, trims each segment, and drops empties.
	 *
	 * @return distinct module names; empty when {@link #module} is null/blank or only separators
	 */
	public List<String> parseModuleList() {
		if (isModuleAbsent()) {
			return Collections.emptyList();
		}
		return Arrays.stream(module.split(","))
				.map(String::trim)
				.filter(part -> !part.isEmpty())
				.distinct()
				.collect(Collectors.toList());
	}

	/**
	 * @return {@code true} when {@link #parseModuleList()} contains at least one module name
	 */
	public boolean hasEffectiveModule() {
		return !parseModuleList().isEmpty();
	}
}
