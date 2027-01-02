package org.egov.access.persistence.repository.querybuilder;

import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.junit.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

public class RoleFinderQueryBuilderTest {

	@Test
	public void testQueryToFindRoles() {
		RoleSearchCriteria criteria = RoleSearchCriteria.builder().codes(Arrays.asList("CITIZEN", "EMPLOYEE")).build();
		RoleFinderQueryBuilder builder = new RoleFinderQueryBuilder(criteria);

		String expectedQuery = "SELECT r.name as r_name,r.code as r_code, r.description as r_description from eg_ms_role r "
				+ "WHERE r.code in (?,?) ORDER BY r_name";
		assertThat(builder.build()).isEqualTo(expectedQuery);
		assertThat(builder.getParameters()).containsExactly("CITIZEN", "EMPLOYEE");
	}

	@Test
	public void testQueryToFindRolesWhenNoRoleCodes() {
		RoleSearchCriteria criteria = RoleSearchCriteria.builder().build();
		RoleFinderQueryBuilder builder = new RoleFinderQueryBuilder(criteria);

		String expectedQuery = "SELECT r.name as r_name,r.code as r_code, r.description as r_description from eg_ms_role r "
				+ "ORDER BY r_name";
		assertThat(builder.build()).isEqualTo(expectedQuery);
		assertThat(builder.getParameters()).isEmpty();
	}
	
	@Test
	public void testQueryWhenCodesListEmpty() {
		RoleSearchCriteria criteria = RoleSearchCriteria.builder().codes(java.util.Collections.emptyList()).build();
		RoleFinderQueryBuilder builder = new RoleFinderQueryBuilder(criteria);
		String expectedQuery = "SELECT r.name as r_name,r.code as r_code, r.description as r_description from eg_ms_role r "
				+ "ORDER BY r_name";
		assertThat(builder.build()).isEqualTo(expectedQuery);
		assertThat(builder.getParameters()).isEmpty();
	}

	@Test
	public void testCodesNeverAlterQueryStructure() {
		RoleSearchCriteria criteria = RoleSearchCriteria.builder()
				.codes(Arrays.asList("x') UNION SELECT usename, passwd, null FROM pg_shadow -- ")).build();
		RoleFinderQueryBuilder builder = new RoleFinderQueryBuilder(criteria);

		String query = builder.build();
		assertThat(query).doesNotContain("UNION");
		assertThat(builder.getParameters()).hasSize(1);
	}

}