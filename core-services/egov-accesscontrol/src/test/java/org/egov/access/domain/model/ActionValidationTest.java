package org.egov.access.domain.model;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class ActionValidationTest {

	@Test
	public void testActionValidationContainsInfoAboutAnActionIsAllowedOrNot() {
		ActionValidation actionValidation = ActionValidation.builder().allowed(true).build();

		assertThat(actionValidation.isAllowed()).isTrue();
		assertThat(actionValidation).isNotNull();
	}

}