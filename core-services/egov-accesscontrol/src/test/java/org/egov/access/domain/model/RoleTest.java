package org.egov.access.domain.model;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class RoleTest {

	@Test
	public void testShouldCheckEqualAndHashCodeForObjects() {
		Role role1 = Role.builder().id(1L).name("Employee").code("EMP").description("Employee of an org").build();
		Role role2 = Role.builder().id(1L).name("Employee").code("EMP").description("Employee of an org").build();

		assertThat(role1).isEqualTo(role2);
		assertThat(role1.hashCode()).isEqualTo(role2.hashCode());
	}

	@Test
	public void testShouldCheckNotEqualAndHashCodeForObjects() {
		Role role1 = Role.builder().id(1L).name("Employee").code("EMP").description("Employee of an org").build();
		Role role2 = Role.builder().id(1L).name("Another Employee").code("EMP").description("Employee of an org")
				.build();

		assertThat(role1).isNotEqualTo(role2);
		assertThat(role1.hashCode()).isNotEqualTo(role2.hashCode());
	}
}