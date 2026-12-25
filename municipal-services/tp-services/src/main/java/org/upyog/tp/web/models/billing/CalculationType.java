package org.upyog.tp.web.models.billing;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * MDMS fee calculation rule defining rate, amount, and applicability for Tree Pruning.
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
