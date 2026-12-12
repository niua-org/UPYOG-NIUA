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


@Getter
@Builder
@EqualsAndHashCode
@NoArgsConstructor
@AllArgsConstructor
public class MessageSearchCriteria {
	
	private Tenant tenantId;

	@Size(max = 255)
	private String locale;

	@Size(max = 255)
	private String module;
	
	private Set<String> codes;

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
