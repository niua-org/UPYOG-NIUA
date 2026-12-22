package org.upyog.tp.web.models.billing;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Model/DTO representing CalculationType in the Tree Pruning Services module.
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Setter
@Getter
@ToString
public class CalculationType {
	String applicationType;
	String serviceType;
	String feeType;
	BigDecimal amount;
}
