package org.egov.access.persistence.repository.rowmapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.access.domain.model.Action;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/**
 * Aggregates role-scoped actions from JDBC result rows keyed by service code.
 */
@Component
public class ActionSearchRowMapper implements RowMapper<Action> {

	private static final String COL_SERVICE_CODE = "servicecode";
	private static final String COL_ID = "id";
	private static final String COL_URL = "url";
	private static final String COL_NAME = "name";
	private static final String COL_DISPLAY_NAME = "displayname";
	private static final String COL_ENABLED = "enabled";
	private static final String COL_PARENT_MODULE = "parentmodule";
	private static final String COL_QUERY_PARAMS = "queryparams";
	private static final String COL_ORDER_NUMBER = "ordernumber";

	private final Map<String, List<Action>> actionMap = new HashMap<>();

	public Map<String, List<Action>> getActionMap() {
		return actionMap;
	}

	@Override
	public Action mapRow(final ResultSet rs, final int rowNum) throws SQLException {
		String serviceCode = rs.getString(COL_SERVICE_CODE);
		if (!actionMap.containsKey(serviceCode)) {
			List<Action> actionList = new ArrayList<>();
			actionMap.put(serviceCode, prepareActionObject(rs, actionList));
		} else {
			prepareActionObject(rs, actionMap.get(serviceCode));
		}
		return null;
	}

	private List<Action> prepareActionObject(ResultSet rs, List<Action> actionList) throws SQLException {
		Action action = new Action();
		action.setId(rs.getLong(COL_ID));
		action.setUrl(rs.getString(COL_URL));
		action.setName(rs.getString(COL_NAME));
		action.setServiceCode(rs.getString(COL_SERVICE_CODE));
		action.setDisplayName(rs.getString(COL_DISPLAY_NAME));
		action.setEnabled(rs.getBoolean(COL_ENABLED));
		action.setParentModule(rs.getString(COL_PARENT_MODULE));
		action.setQueryParams(rs.getString(COL_QUERY_PARAMS));
		action.setOrderNumber(rs.getInt(COL_ORDER_NUMBER));
		actionList.add(action);
		return actionList;
	}
}