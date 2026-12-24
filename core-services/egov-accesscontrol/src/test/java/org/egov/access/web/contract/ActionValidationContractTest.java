package org.egov.access.web.contract;

import org.egov.access.web.contract.validateaction.ActionValidationContract;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class ActionValidationContractTest {

	@Test
	public void testThatActionValidationContractContainsInfoAboutActionAllow() {
		ActionValidationContract actionValidation = ActionValidationContract.builder().allowed("TRUE").build();

		assertThat(actionValidation.getAllowed()).isEqualTo("TRUE");
	}
}