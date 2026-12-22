package org.upyog.tp.web.models.notification;

import lombok.*;

/**
 * Model/DTO representing SMSRequest in the Tree Pruning Services module.
 */
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@ToString
public class SMSRequest {
	private String mobileNumber;
	private String message;

}
