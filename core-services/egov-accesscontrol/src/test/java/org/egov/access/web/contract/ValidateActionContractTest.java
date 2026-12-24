package org.egov.access.web.contract;

import org.egov.access.web.contract.role.RoleContract;
import org.egov.access.web.contract.validateaction.TenantRoleContract;
import org.egov.access.web.contract.validateaction.ValidateActionContract;
import org.junit.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

public class ValidateActionContractTest {

	@Test
	public void testThatValidateActionContractContainsInfoAboutTenantRoleAndActionUrl() {
		RoleContract role = RoleContract.builder().name("role name").build();
		TenantRoleContract tenantRole = TenantRoleContract.builder().tenantId("ap.public").roles(Arrays.asList(role))
				.build();
		ValidateActionContract validateAction = ValidateActionContract.builder().tenantRole(tenantRole).actionUrl("url")
				.build();

		assertThat(validateAction).returns(tenantRole, ValidateActionContract::getTenantRole)
				.returns("url", ValidateActionContract::getActionUrl);

	}
}