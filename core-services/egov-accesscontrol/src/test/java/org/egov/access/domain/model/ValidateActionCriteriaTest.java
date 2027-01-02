package org.egov.access.domain.model;

import org.egov.access.domain.criteria.ValidateActionCriteria;
import org.junit.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

public class ValidateActionCriteriaTest {

	@Test
	public void testActionValidationCriteriaHasRolesToBeValidatedFor() {
		ValidateActionCriteria validateActionCriteria = ValidateActionCriteria.builder()
				.roleNames(Arrays.asList("role1, role2")).tenantId("tenant").actionUrl("url").build();

		assertThat(validateActionCriteria).returns(Arrays.asList("role1, role2"), ValidateActionCriteria::getRoleNames)
				.returns("tenant", ValidateActionCriteria::getTenantId)
				.returns("url", ValidateActionCriteria::getActionUrl);
	}
}