package org.egov.access.web.contract.validateaction;

import lombok.*;

/**
 * ActionValidationContract for the access-control (org.egov.access.web.contract.validateaction).
 */
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActionValidationContract {
	@NonNull
	private String allowed;
}
