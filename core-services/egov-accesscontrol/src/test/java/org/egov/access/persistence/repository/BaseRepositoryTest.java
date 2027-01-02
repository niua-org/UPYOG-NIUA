package org.egov.access.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.egov.access.domain.criteria.ActionSearchCriteria;
import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.egov.access.domain.criteria.ValidateActionCriteria;
import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.ActionValidation;
import org.egov.access.domain.model.Role;
import org.egov.access.persistence.repository.querybuilder.ActionFinderQueryBuilder;
import org.egov.access.persistence.repository.querybuilder.RoleFinderQueryBuilder;
import org.egov.access.persistence.repository.querybuilder.ValidateActionQueryBuilder;
import org.egov.access.persistence.repository.rowmapper.ActionRowMapper;
import org.egov.access.persistence.repository.rowmapper.ActionValidationRowMapper;
import org.egov.access.persistence.repository.rowmapper.RoleRowMapper;
import org.junit.Test;
import org.junit.runner.RunWith;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.junit4.SpringRunner;

@RunWith(SpringRunner.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
public class BaseRepositoryTest {

	@Autowired
	private BaseRepository baseRepository;

	@Test
	@Sql(scripts = { "/sql/clearRole.sql", "/sql/insertRoleData.sql" })
	public void testRoleFinderLogsWhenDebugEnabled() {
		Logger logger = (Logger) LoggerFactory.getLogger(BaseRepository.class);
		Level previous = logger.getLevel();
		logger.setLevel(Level.DEBUG);
		try {
			RoleSearchCriteria roleSearchCriteria = RoleSearchCriteria.builder().codes(Arrays.asList("CITIZEN")).build();
			List<Role> roles = baseRepository.run(new RoleFinderQueryBuilder(roleSearchCriteria), new RoleRowMapper());
			assertThat(roles).isNotEmpty();
		} finally {
			logger.setLevel(previous);
		}
	}

	@Test
	@Sql(scripts = { "/sql/clearAction.sql", "/sql/clearRole.sql", "/sql/insertActionData.sql",
			"/sql/insertRoleData.sql" })
	public void testActionValidationWhenAllowed() {
		ValidateActionCriteria criteria = ValidateActionCriteria.builder()
				.roleNames(Arrays.asList("Citizen", "Super User")).tenantId("ap.public").actionUrl("/pgr/receivingmode")
				.build();

		ValidateActionQueryBuilder queryBuilder = new ValidateActionQueryBuilder(criteria);

		List<ActionValidation> validations = baseRepository.run(queryBuilder, new ActionValidationRowMapper());

		ActionValidation validation = validations.get(0);
		assertThat(validation.isAllowed()).isTrue();
	}

	@Test
	@Sql(scripts = { "/sql/clearAction.sql", "/sql/clearRole.sql", "/sql/insertActionData.sql",
			"/sql/insertRoleData.sql" })
	public void testActionValidationWhenNotAllowed() {
		ValidateActionCriteria criteria = ValidateActionCriteria.builder().roleNames(Arrays.asList("Employee"))
				.tenantId("ap.public").actionUrl("/pgr/receivingmode").build();

		ValidateActionQueryBuilder queryBuilder = new ValidateActionQueryBuilder(criteria);

		List<ActionValidation> validations = baseRepository.run(queryBuilder, new ActionValidationRowMapper());

		ActionValidation validation = validations.get(0);
		assertThat(validation.isAllowed()).isFalse();
	}

	@Test
	@Sql(scripts = { "/sql/clearRole.sql", "/sql/insertRoleData.sql" })
	public void testRoleFinderForGivenCodes() {
		RoleSearchCriteria roleSearchCriteria = RoleSearchCriteria.builder().codes(Arrays.asList("CITIZEN", "EMPLOYEE"))
				.build();
		RoleFinderQueryBuilder queryBuilder = new RoleFinderQueryBuilder(roleSearchCriteria);
		List<Role> roles = baseRepository.run(queryBuilder, new RoleRowMapper());
		assertThat(roles).hasSize(2);
		assertThat(roles.get(0)).returns("Citizen", Role::getName)
				.returns("Citizen who can raise complaint", Role::getDescription);
	}

	@Test
	@Sql(scripts = { "/sql/clearRole.sql", "/sql/insertRoleData.sql" })
	public void testRoleFinderWhenNoCodesAreGiven() {
		RoleSearchCriteria roleSearchCriteria = RoleSearchCriteria.builder().build();
		RoleFinderQueryBuilder queryBuilder = new RoleFinderQueryBuilder(roleSearchCriteria);
		List<Role> roles = baseRepository.run(queryBuilder, new RoleRowMapper());
		assertThat(roles).hasSize(3);
		assertThat(roles.get(0).getName()).isEqualTo("Citizen");
		assertThat(roles.get(1).getName()).isEqualTo("Employee");
		assertThat(roles.get(2).getName()).isEqualTo("Super User");
	}

	@Test
	@Sql(scripts = { "/sql/clearAction.sql", "/sql/insertActionData.sql" })
	public void testShouldReturnActionForUserRole() {
		ActionSearchCriteria actionSearchCriteria = ActionSearchCriteria.builder().tenantId("ap.public")
				.roleCodes(Arrays.asList("CITIZEN", "SUPERUSER")).build();
		ActionFinderQueryBuilder queryBuilder = new ActionFinderQueryBuilder(actionSearchCriteria);
		List<Action> actions = baseRepository.run(queryBuilder, new ActionRowMapper());
		assertThat(actions).hasSize(8);
		Action sample = actions.get(0);
		String createdDay = sample.getCreatedDate().toString();
		String modifiedDay = sample.getLastModifiedDate().toString();
		assertThat(sample).returns(Long.valueOf(3), Action::getId)
				.returns("Get ComplaintType by type,count and tenantId", Action::getName)
				.returns("/pgr/services", Action::getUrl)
				.returns("Get ComplaintType by type,count and tenantId", Action::getDisplayName)
				.returns("ap.public", Action::getTenantId)
				.returns(Integer.valueOf(5), Action::getOrderNumber)
				.returns(false, Action::isEnabled)
				.returns(Long.valueOf(1), Action::getCreatedBy)
				.returns(Long.valueOf(1), Action::getLastModifiedBy)
				.returns(createdDay, a -> a.getCreatedDate().toString())
				.returns(modifiedDay, a -> a.getLastModifiedDate().toString())
				.returns("PgrComp", Action::getParentModule)
				.returns("PGR", Action::getServiceCode);

	}
}