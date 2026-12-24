package org.egov.access.persistence.repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.Role;
import org.egov.access.domain.model.RoleAction;
import org.egov.access.web.contract.action.RoleActionsRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.stereotype.Repository;

/**
 * RoleAction repository for the access-control (org.egov.access.persistence.repository).
 */
@Repository
public class RoleActionRepository {

	private static final Logger LOGGER = LoggerFactory.getLogger(RoleActionRepository.class);

	private static final String PARAM_ROLE_CODE = "rolecode";

	private static final String GET_ACTIONS_BASEDON_IDS = "select id from eg_action where name IN (:sqlStringifiedCodes)";

	private static final String CHECK_UNIQUE_VALIDATION_FOR_ROLEACTIONS =
			"select rolecode from eg_roleaction where actionid IN (:actionid) and tenantid =:tenantid and rolecode =:rolecode";

	private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

	public RoleActionRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
		this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
	}

	public List<RoleAction> createRoleActions(final RoleActionsRequest actionRequest) {

		LOGGER.info("Create Role Actions Repository::{}", actionRequest);
		final String roleActionsInsert = "insert into eg_roleaction(rolecode,actionid,tenantid) values (:rolecode,:actionid,:tenantid)";

		List<Integer> actionList = getActionsBasedOnIds(actionRequest);

		Role role = actionRequest.getRole();

		List<RoleAction> roleActionList = new ArrayList<>();

		List<Map<String, Object>> batchValues = new ArrayList<>(actionList.size());
		for (Integer actionid : actionList) {
			batchValues.add(new MapSqlParameterSource(PARAM_ROLE_CODE, role.getCode()).addValue("actionid", actionid)
					.addValue("tenantid", actionRequest.getTenantId()).getValues());

			RoleAction roleAction = new RoleAction();

			roleAction.setActionId(actionid);
			roleAction.setRoleCode(role.getCode());
			roleAction.setTenantId(actionRequest.getTenantId());

			roleActionList.add(roleAction);
		}

		namedParameterJdbcTemplate.batchUpdate(roleActionsInsert, batchValues.toArray(new Map[actionList.size()]));

		return roleActionList;
	}

	private List<Integer> getActionsBasedOnIds(final RoleActionsRequest actionRequest) {

		List<String> sqlStringifiedCodes = new ArrayList<>();
		for (Action actionName : actionRequest.getActions()) {
			sqlStringifiedCodes.add(actionName.getName());
		}

		final Map<String, Object> parametersMap = new HashMap<>();

		parametersMap.put("sqlStringifiedCodes", sqlStringifiedCodes);

		SqlRowSet sqlrowset = namedParameterJdbcTemplate.queryForRowSet(GET_ACTIONS_BASEDON_IDS, parametersMap);

		List<Integer> actionList = new ArrayList<>();

		while (sqlrowset.next()) {
			actionList.add(sqlrowset.getInt("id"));
		}

		return actionList;

	}

	public boolean checkActionNamesAreExistOrNot(final RoleActionsRequest actionRequest) {

		LOGGER.info("checkActionNamesAreExistOrNot::{}", actionRequest);

		if (!actionRequest.getActions().isEmpty()) {

			List<String> sqlStringifiedCodes = new ArrayList<>();
			for (Action actionName : actionRequest.getActions()) {
				sqlStringifiedCodes.add(actionName.getName());
			}

			final Map<String, Object> parametersMap = new HashMap<>();

			parametersMap.put("sqlStringifiedCodes", sqlStringifiedCodes);

			SqlRowSet sqlrowset = namedParameterJdbcTemplate.queryForRowSet(GET_ACTIONS_BASEDON_IDS, parametersMap);

			List<Integer> actionList = new ArrayList<>();

			while (sqlrowset.next()) {
				actionList.add(sqlrowset.getInt("id"));
			}

			return actionList.size() == actionRequest.getActions().size();

		}

		return false;
	}

	public boolean addUniqueValidationForTenantAndRoleAndAction(final RoleActionsRequest actionRequest) {

		List<Integer> actionList = getActionsBasedOnIds(actionRequest);

		if (!actionList.isEmpty()) {

			final Map<String, Object> parametersMap = new HashMap<>();

			parametersMap.put(PARAM_ROLE_CODE, actionRequest.getRole().getCode());
			parametersMap.put("tenantid", actionRequest.getTenantId());
			parametersMap.put("actionid", actionList);

			SqlRowSet sqlrowset = namedParameterJdbcTemplate.queryForRowSet(CHECK_UNIQUE_VALIDATION_FOR_ROLEACTIONS,
					parametersMap);

			if (sqlrowset.next()) {
				String rolecode = sqlrowset.getString(PARAM_ROLE_CODE);
				return rolecode == null || rolecode.isEmpty();
			}

		}

		return true;
	}

}