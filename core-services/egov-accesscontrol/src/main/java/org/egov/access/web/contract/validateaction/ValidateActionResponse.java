package org.egov.access.web.contract.validateaction;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.egov.common.contract.response.ResponseInfo;

/**
 * ValidateActionResponse for the access-control (org.egov.access.web.contract.validateaction).
 */
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ValidateActionResponse {
	private ResponseInfo responseInfo;
	private ActionValidationContract actionValidation;
}
