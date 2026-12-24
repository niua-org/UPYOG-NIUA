package org.egov.access.domain.model;

import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.junit.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

public class RoleSearchCriteriaTest {

	@Test
	public void testForEqualsAndHashCode() {
		RoleSearchCriteria searchCriteria1 = RoleSearchCriteria.builder().codes(Arrays.asList("EMP")).build();
		RoleSearchCriteria searchCriteria2 = RoleSearchCriteria.builder().codes(Arrays.asList("EMP")).build();

		assertThat(searchCriteria1).isEqualTo(searchCriteria2);
		assertThat(searchCriteria1.hashCode()).isEqualTo(searchCriteria2.hashCode());
	}

	@Test
	public void testForNotEqualObjects() {
		RoleSearchCriteria searchCriteria1 = RoleSearchCriteria.builder().codes(Arrays.asList("CITIZEN,EMPLOYEE"))
				.build();
		RoleSearchCriteria searchCriteria2 = RoleSearchCriteria.builder().codes(Arrays.asList("CITIZEN")).build();

		assertThat(searchCriteria1).isNotEqualTo(searchCriteria2);
		assertThat(searchCriteria1.hashCode()).isNotEqualTo(searchCriteria2.hashCode());
	}

	@Test
	public void testGetCodes() {
		RoleSearchCriteria searchCriteria = RoleSearchCriteria.builder().codes(Arrays.asList("CITIZEN", "EMPLOYEE"))
				.build();
		assertThat(searchCriteria.getCodes()).isEqualTo(Arrays.asList("CITIZEN", "EMPLOYEE"));
	}
}