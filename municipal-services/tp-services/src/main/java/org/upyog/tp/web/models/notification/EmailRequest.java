package org.upyog.tp.web.models.notification;

import org.egov.common.contract.request.RequestInfo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Model/DTO representing EmailRequest in the Tree Pruning Services module.
 */
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Setter
@Getter
public class EmailRequest {
	private RequestInfo requestInfo;

	private Email email;
}
