package org.egov.access.web.contract;

import org.egov.access.web.contract.validateaction.ActionValidationContract;
import org.egov.access.web.contract.validateaction.ValidateActionResponse;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class ValidateActionResponseTest {

	@Test
	public void testThatValidateActionResponseContractContainsInfoAboutResponseInfoAndActionValidation() {
		ResponseInfo responseInfo = ResponseInfo.builder().build();
		ActionValidationContract actionValidation = ActionValidationContract.builder().allowed("TRUE").build();
		ValidateActionResponse validateActionResponse = ValidateActionResponse.builder().responseInfo(responseInfo)
				.actionValidation(actionValidation).build();

		assertThat(validateActionResponse).returns(responseInfo, ValidateActionResponse::getResponseInfo)
				.returns(actionValidation, ValidateActionResponse::getActionValidation);
	}
}