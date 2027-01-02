package org.egov.access.web.contract.role;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import org.egov.common.contract.response.ResponseInfo;

import java.util.List;

/**
 * RoleResponse for the access-control (org.egov.access.web.contract.role).
 */
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class RoleResponse {
	private ResponseInfo responseInfo;
	private List<RoleContract> roles;
}
