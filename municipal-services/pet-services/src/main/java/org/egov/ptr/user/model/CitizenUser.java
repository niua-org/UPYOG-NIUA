package org.egov.ptr.user.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Subset of an egov-user citizen record used for PET identity resolution and response enrichment.
 * Unknown fields are ignored so egov-user may add attributes without breaking this service.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class CitizenUser {

	/** Citizen uuid in egov-user. */
	private String uuid;
	/** Full name held by egov-user. */
	private String name;
	/** Mobile number held by egov-user. */
	private String mobileNumber;
	/** Email held by egov-user. */
	private String emailId;
	/** Tenant the citizen belongs to. */
	private String tenantId;
}
