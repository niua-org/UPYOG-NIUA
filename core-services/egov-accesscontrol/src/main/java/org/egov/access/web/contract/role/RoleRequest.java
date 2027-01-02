package org.egov.access.web.contract.role;

import java.util.List;


import jakarta.validation.constraints.NotNull;
import org.egov.access.domain.model.Role;
import org.egov.common.contract.request.RequestInfo;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * RoleRequest for the access-control (org.egov.access.web.contract.role).
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Data
public class RoleRequest {

	@NotNull
	@JsonProperty("RequestInfo")
	private RequestInfo requestInfo;

	private List<Role> roles;
}
