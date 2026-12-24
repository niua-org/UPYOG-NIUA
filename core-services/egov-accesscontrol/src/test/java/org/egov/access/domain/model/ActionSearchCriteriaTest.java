package org.egov.access.domain.model;

import org.egov.access.domain.criteria.ActionSearchCriteria;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class ActionSearchCriteriaTest {

	@Test
	public void testForEqualsAndHashCode() {
		List<String> roleCodesList = new ArrayList<String>();
		roleCodesList.add("CITIZEN");
		roleCodesList.add("SUPERUSER");
		ActionSearchCriteria searchCriteria1 = ActionSearchCriteria.builder().roleCodes(roleCodesList).build();
		ActionSearchCriteria searchCriteria2 = ActionSearchCriteria.builder().roleCodes(roleCodesList).build();

		assertThat(searchCriteria1).isEqualTo(searchCriteria2);
		assertThat(searchCriteria1.hashCode()).isEqualTo(searchCriteria2.hashCode());
	}

	@Test
	public void testForNotEqualObjects() {
		List<String> roleCodesList1 = new ArrayList<String>();
		roleCodesList1.add("CITIZEN");
		roleCodesList1.add("SUPERUSER");
		ActionSearchCriteria searchCriteria1 = ActionSearchCriteria.builder().roleCodes(roleCodesList1).build();
		List<String> roleCodesList2 = new ArrayList<String>();
		roleCodesList2.add("CITIZEN");
		roleCodesList2.add("TEST");
		ActionSearchCriteria searchCriteria2 = ActionSearchCriteria.builder().roleCodes(roleCodesList2).build();

		assertThat(searchCriteria1).isNotEqualTo(searchCriteria2);
		assertThat(searchCriteria1.hashCode()).isNotEqualTo(searchCriteria2.hashCode());
	}
}