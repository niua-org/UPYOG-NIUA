package org.egov.access.web.contract;

import org.egov.access.web.contract.role.RoleContract;
import org.egov.access.web.contract.validateaction.TenantRoleContract;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class TenantRoleContractTest {

	@Test
	public void testThatTenantRoleContainsInfoAboutTenantAndRoles() {
		RoleContract role1 = RoleContract.builder().name("Employee").description("Employee of an org").build();
		RoleContract role2 = RoleContract.builder().name("Employee").description("Employee of an org").build();
		List<RoleContract> roles = new ArrayList<>(Arrays.asList(role1, role2));
		TenantRoleContract tenantRole = TenantRoleContract.builder().tenantId("ap.public").roles(roles).build();

		assertThat(tenantRole.getTenantId()).isEqualTo("ap.public");
		assertThat(tenantRole.getRoles()).containsAll(roles);
	}
}