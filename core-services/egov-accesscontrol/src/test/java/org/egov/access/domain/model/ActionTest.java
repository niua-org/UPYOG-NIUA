package org.egov.access.domain.model;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class ActionTest {

	@Test
	public void testShouldCheckEqualAndHashCodeForObjects() {
		Action action1 = Action.builder().id(1L).name("Create Complaint").url("/createcomplaint")
				.displayName("Create Complaint").serviceCode("test").build();
		Action action2 = Action.builder().id(1L).name("Create Complaint").url("/createcomplaint")
				.displayName("Create Complaint").serviceCode("test").build();

		assertThat(action1).isEqualTo(action2);
		assertThat(action1.hashCode()).isEqualTo(action2.hashCode());
	}

	@Test
	public void testShouldCheckNotEqualAndHashCodeForObjects() {
		Action action1 = Action.builder().id(1L).name("Create Complaint").url("/createcomplaint")
				.displayName("Create Complaint").serviceCode("test").build();
		Action action2 = Action.builder().id(2L).name("Update Complaint").url("/updatecomplaint")
				.displayName("Update Complaint").serviceCode("test").build();

		assertThat(action1).isNotEqualTo(action2);
		assertThat(action1.hashCode()).isNotEqualTo(action2.hashCode());
	}
}