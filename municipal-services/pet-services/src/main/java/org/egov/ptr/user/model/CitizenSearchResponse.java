package org.egov.ptr.user.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response envelope for the citizen records returned by egov-user {@code /user/_search}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class CitizenSearchResponse {

	/** Citizens returned by egov-user. */
	private List<CitizenUser> user;
}
