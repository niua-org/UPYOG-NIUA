/*
 * eGov suite of products aim to improve the internal efficiency,transparency,
 * accountability and the service delivery of the government  organizations.
 *
 *  Copyright (C) 2016  eGovernments Foundation
 *
 *  The updated version of eGov suite of products as by eGovernments Foundation
 *  is available at http://www.egovernments.org
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program. If not, see http://www.gnu.org/licenses/ or
 *  http://www.gnu.org/licenses/gpl.html .
 *
 *  In addition to the terms of the GPL license to be adhered to in using this
 *  program, the following additional terms are to be complied with:
 *
 *      1) All versions of this program, verbatim or modified must carry this
 *         Legal Notice.
 *
 *      2) Any misrepresentation of the origin of the material is prohibited. It
 *         is required that all modified versions of this material be marked in
 *         reasonable ways as different from the original version.
 *
 *      3) This license does not grant any rights to any user of the program
 *         with regards to rights under trademark law for use of the trade names
 *         or trademarks of eGovernments Foundation.
 *
 *  In case of any queries, you can reach eGovernments Foundation at contact@egovernments.org.
 */

package org.egov.access.persistence.repository;

import com.jayway.jsonpath.JsonPath;
import org.egov.access.domain.model.Action;
import org.egov.access.util.Utils;
import org.egov.access.persistence.repository.querybuilder.ActionQueryBuilder;
import org.egov.tracer.model.CustomException;
import org.egov.access.persistence.repository.rowmapper.ActionSearchRowMapper;
import org.egov.access.persistence.repository.rowmapper.ModuleSearchRowMapper;
import org.egov.access.web.contract.action.ActionRequest;
import org.egov.access.web.contract.action.ActionService;
import org.egov.access.web.contract.action.Module;
import org.egov.common.contract.request.RequestInfo;
import org.egov.mdms.model.MasterDetail;
import org.egov.mdms.model.MdmsCriteria;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.mdms.model.ModuleDetail;
import org.json.JSONArray;
import org.json.JSONException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.RestTemplate;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.StringJoiner;
import java.util.stream.Collectors;

/**
 * Persists actions and assembles role-scoped action trees from JDBC and MDMS.
 */
@SuppressWarnings("java:S2143") // JDBC java.sql.Date for column binding; see SONAR_EXCEPTIONS.md
@Repository
public class ActionRepository {

	private static final Logger LOGGER = LoggerFactory.getLogger(ActionRepository.class);

	private static final String PARAM_QUERY_PARAMS = "queryparams";
	private static final String PARAM_ENABLED = "enabled";
	private static final String PARAM_TENANT_ID = "tenantid";

	private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
	private final RestTemplate restTemplate;
	private final String roleFilter;
	private final String actionFilter;
	private final String actionSearchFilter;
	private final String url;
	private final String roleActionPath;
	private final String actionPath;
	private final String roleActionModule;
	private final String actionTestModule;
	private final String actionModule;
	private final String roleActionMaster;
	private final String actionMaster;
	private final String actionTestPath;

	public ActionRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate, RestTemplate restTemplate,
			@Value("${role.mdms.filter}") String roleFilter,
			@Value("${action.mdms.filter}") String actionFilter,
			@Value("${action.mdms.search.filter}") String actionSearchFilter,
			@Value("${egov.mdms.host}${egov.mdms.path}") String url,
			@Value("${mdms.roleaction.path}") String roleActionPath,
			@Value("${mdms.actions.path}") String actionPath,
			@Value("${mdms.roleactionmodule.name}") String roleActionModule,
			@Value("${mdms.actionstestmodule.name}") String actionTestModule,
			@Value("${mdms.actionsmodule.name}") String actionModule,
			@Value("${mdms.roleactionmaster.names}") String roleActionMaster,
			@Value("${mdms.actionmaster.names}") String actionMaster,
			@Value("${mdms.actionstest.path}") String actionTestPath) {
		this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
		this.restTemplate = restTemplate;
		this.roleFilter = roleFilter;
		this.actionFilter = actionFilter;
		this.actionSearchFilter = actionSearchFilter;
		this.url = url;
		this.roleActionPath = roleActionPath;
		this.actionPath = actionPath;
		this.roleActionModule = roleActionModule;
		this.actionTestModule = actionTestModule;
		this.actionModule = actionModule;
		this.roleActionMaster = roleActionMaster;
		this.actionMaster = actionMaster;
		this.actionTestPath = actionTestPath;
	}

	public List<Action> createAction(final ActionRequest actionRequest) {

		logActionMutation("Create Action Repository", actionRequest);
		final String actionInsert = ActionQueryBuilder.insertActionQuery();

		List<Action> actions = actionRequest.getActions();

		List<Map<String, Object>> batchValues = new ArrayList<>(actions.size());
		for (Action action : actions) {
			batchValues.add(new MapSqlParameterSource("name", action.getName()).addValue("url", action.getUrl())
					.addValue("servicecode", action.getServiceCode()).addValue(PARAM_QUERY_PARAMS, action.getQueryParams())
					.addValue("parentmodule", action.getParentModule()).addValue("ordernumber", action.getOrderNumber())
					.addValue("displayname", action.getDisplayName()).addValue(PARAM_ENABLED, action.isEnabled())
					.addValue("createdby", Long.valueOf(actionRequest.getRequestInfo().getUserInfo().getId()))
					.addValue("lastmodifiedby", Long.valueOf(actionRequest.getRequestInfo().getUserInfo().getId()))
					.addValue("createddate", new java.sql.Date(new java.util.Date().getTime()))
					.addValue("lastmodifieddate", new java.sql.Date(new java.util.Date().getTime())).getValues());
		}

		namedParameterJdbcTemplate.batchUpdate(actionInsert, batchValues.toArray(new Map[actions.size()]));
		return actions;
	}

	public List<Action> updateAction(final ActionRequest actionRequest) {

		logActionMutation("update Action Repository", actionRequest);
		final String actionUpdate = ActionQueryBuilder.updateActionQuery();

		List<Action> actions = actionRequest.getActions();

		List<Map<String, Object>> batchValues = new ArrayList<>(actions.size());
		for (Action action : actions) {
			batchValues.add(new MapSqlParameterSource("url", action.getUrl())
					.addValue("servicecode", action.getServiceCode()).addValue(PARAM_QUERY_PARAMS, action.getQueryParams())
					.addValue("parentmodule", action.getParentModule()).addValue("ordernumber", action.getOrderNumber())
					.addValue("displayname", action.getDisplayName()).addValue(PARAM_ENABLED, action.isEnabled())
					.addValue("lastmodifiedby", Long.valueOf(actionRequest.getRequestInfo().getUserInfo().getId()))
					.addValue("lastmodifieddate", new java.sql.Date(new java.util.Date().getTime()))
					.addValue("name", action.getName()).getValues());
		}

		namedParameterJdbcTemplate.batchUpdate(actionUpdate, batchValues.toArray(new Map[actions.size()]));
		return actions;
	}

	public boolean checkActionNameExit(String actionName) {

		String query = ActionQueryBuilder.checkActionNameExit();

		final Map<String, Object> parametersMap = new HashMap<>();

		parametersMap.put("name", actionName);
		SqlRowSet sqlRowSet = namedParameterJdbcTemplate.queryForRowSet(query, parametersMap);

		return sqlRowSet.next() && sqlRowSet.getLong("id") > 0;
	}

	public boolean checkCombinationOfUrlAndqueryparamsExist(String url, String queryParams) {

		String query = ActionQueryBuilder.checkCombinationOfUrlAndqueryparamsExist();

		final Map<String, Object> parametersMap = new HashMap<>();

		parametersMap.put("url", url);
		parametersMap.put(PARAM_QUERY_PARAMS, queryParams);

		SqlRowSet sqlRowSet = namedParameterJdbcTemplate.queryForRowSet(query, parametersMap);

		return sqlRowSet.next() && sqlRowSet.getLong("id") > 0;

	}

	private Map<String, List<Action>> getActionsQueryBuilder(ActionRequest actionRequest) {

		ActionSearchRowMapper actionRowMapper = new ActionSearchRowMapper();

		final Map<String, Object> parametersMap = new HashMap<>();

		parametersMap.put("code", actionRequest.getRoleCodes());
		parametersMap.put(PARAM_TENANT_ID, actionRequest.getTenantId());

		String query = "select id,name,displayname,servicecode,url,queryparams,enabled,parentmodule,ordernumber from eg_action action where id IN(select actionid from eg_roleaction roleaction where roleaction.rolecode IN ( select code from eg_ms_role where code in (:code)) and roleaction.tenantid =:tenantid and action.id = roleaction.actionid )";

		if (actionRequest.getEnabled() != null) {
			query = query + " and enabled =:enabled ORDER BY id ASC";
			parametersMap.put(PARAM_ENABLED, actionRequest.getEnabled());
		} else {
			query = query + " ORDER BY id ASC";
		}

		LOGGER.info("Action Query : {}", query);
		namedParameterJdbcTemplate.query(query, parametersMap, actionRowMapper);
		return actionRowMapper.getActionMap();
	}

	private List<Module> getServiceQueryBuilder(ActionRequest actionRequest, Map<String, List<Action>> actionMap) {

		ModuleSearchRowMapper moduleRowMapper = new ModuleSearchRowMapper();

		Set<Entry<String, List<Action>>> set = actionMap.entrySet();

		Iterator<Entry<String, List<Action>>> iterator = set.iterator();

		List<String> codes = new ArrayList<>();

		while (iterator.hasNext()) {
			Entry<String, List<Action>> entry = iterator.next();
			codes.add(entry.getKey());
		}

		final Map<String, Object> parametersMap = new HashMap<>();

		parametersMap.put("codes", codes);
		parametersMap.put(PARAM_TENANT_ID, actionRequest.getTenantId());

		String query = "select id,name,code,parentmodule,displayname,enabled from service service where service.code in (:codes) and tenantid=:tenantid";

		if (actionRequest.getEnabled() != null) {
			query = query + " and enabled =:enabled ";
			parametersMap.put(PARAM_ENABLED, actionRequest.getEnabled());
		}

		LOGGER.info("services Query : {}", query);
		return namedParameterJdbcTemplate.query(query, parametersMap, moduleRowMapper);

	}

	private List<Module> getAllServicesQueryBuilder(ActionRequest actionRequest, List<Module> moduleList) {

		StringBuilder allservicesQueryBuilder = new StringBuilder();

		ModuleSearchRowMapper moduleRowMapper = new ModuleSearchRowMapper();

		List<Long> moduleCodes = new ArrayList<>();
		for (Module module : moduleList) {
			moduleCodes.add(module.getId());
		}

		final Map<String, Object> parametersMap = new HashMap<>();

		parametersMap.put("moduleCodes", moduleCodes);
		parametersMap.put(PARAM_TENANT_ID, actionRequest.getTenantId());

		allservicesQueryBuilder.append("(WITH RECURSIVE nodes(id,code,name,parentmodule,displayname,enabled) AS ("
				+ " SELECT s1.id,s1.code, s1.name, s1.parentmodule,s1.displayname,s1.enabled"
				+ " FROM service s1 WHERE " + " id IN (:moduleCodes) UNION ALL"
				+ " SELECT s1.id,s1.code, s1.name, s1.parentmodule,s1.displayname,s1.enabled"
				+ " FROM nodes s2, service s1 WHERE CAST(s1.parentmodule as bigint) = s2.id");

		if (actionRequest.getEnabled() != null) {
			parametersMap.put(PARAM_ENABLED, actionRequest.getEnabled());

			allservicesQueryBuilder.append(" and s1.tenantid =:tenantid and s1.enabled =:enabled )");

		} else {
			allservicesQueryBuilder.append(" and s1.tenantid = :tenantid )");
		}

		allservicesQueryBuilder.append(" SELECT * FROM nodes )" + " UNION"
				+ " (WITH RECURSIVE nodes(id,code,name,parentmodule,displayname,enabled) AS ("
				+ " SELECT s1.id,s1.code, s1.name, s1.parentmodule,s1.displayname,s1.enabled"
				+ " FROM service s1 WHERE " + " id IN (:moduleCodes) UNION ALL"
				+ " SELECT s1.id,s1.code, s1.name, s1.parentmodule,s1.displayname,s1.enabled"
				+ " FROM nodes s2, service s1 WHERE CAST(s2.parentmodule as bigint) = s1.id");
		if (actionRequest.getEnabled() != null) {
			parametersMap.put(PARAM_ENABLED, actionRequest.getEnabled());

			allservicesQueryBuilder
					.append(" and s1.tenantid =:tenantid and s1.enabled =:enabled ) SELECT * FROM nodes )");

		} else {
			allservicesQueryBuilder.append(" and s1.tenantid = :tenantid ) SELECT * FROM nodes )");
		}

		LOGGER.info("All Services Query : {}", allservicesQueryBuilder);
		return namedParameterJdbcTemplate.query(allservicesQueryBuilder.toString(), parametersMap, moduleRowMapper);
	}

	public ActionService getAllActionsBasedOnRoles(ActionRequest actionRequest) {

		ActionService service = new ActionService();

		service.setModules(new ArrayList<>());

		List<Module> moduleList = null;

		List<Module> allServiceList = null;

		Map<String, List<Action>> actionMap = getActionsQueryBuilder(actionRequest);

		if (!actionMap.isEmpty()) {

			moduleList = getServiceQueryBuilder(actionRequest, actionMap);

		}

		if (moduleList != null && !moduleList.isEmpty()) {

			allServiceList = getAllServicesQueryBuilder(actionRequest, moduleList);

		}

		if (allServiceList != null && !allServiceList.isEmpty()) {

			List<Module> rootModules = prepareListOfRootModules(allServiceList, actionMap);

			for (Module module : rootModules) {

				getSubmodule(module, allServiceList, actionMap);

			}

			removeMainModuleDoesnotExistActions(rootModules);

			service.setModules(rootModules);
		}

		return service;
	}

	private List<Module> prepareListOfRootModules(List<Module> moduleList, Map<String, List<Action>> actionMap) {

		List<Module> mainModules = new ArrayList<>();

		for (Module module : moduleList) {

			if (module.getParentModule() == null || module.getParentModule().isEmpty()) {

				List<Module> subModule = new ArrayList<>();
				if (actionMap.containsKey(module.getCode())) {

					module.setActionList(actionMap.get(module.getCode()));
				}

				module.setSubModules(subModule);

				mainModules.add(module);

			}
		}

		return mainModules;
	}

	private Module getSubmodule(Module module, List<Module> allModules, Map<String, List<Action>> actionMap) {

		if (module.getSubModules().size() != 0) {

			List<Module> subModuleList = new ArrayList<>();

			module.setSubModules(subModuleList);
		}

		for (Module module1 : allModules) {

			if (module.getId().toString().equals(module1.getParentModule())) {

				if (actionMap.containsKey(module.getCode())) {

					module.setActionList(actionMap.get(module.getCode()));
				}

				module.getSubModules().add(module1);

			}

		}

		if (module.getSubModules().size() != 0) {

			for (Module sub : module.getSubModules()) {

				List<Module> subModuleList = new ArrayList<>();

				sub.setSubModules(subModuleList);
				getSubmodule(sub, allModules, actionMap);
			}
		}

		return module;
	}

	private void removeMainModuleDoesnotExistActions(List<Module> modules) {
		modules.removeIf(module -> module.getSubModules() != null && module.getSubModules().isEmpty()
				&& module.getActionList() == null);
	}

	public List<Action> getAllActions(ActionRequest actionRequest) {
		Map<String, List<Action>> actionMap = getActionsQueryBuilder(actionRequest);
		List<Module> allServiceList = resolveAllServicesForActionMap(actionRequest, actionMap);
		return flattenActionsWithPaths(actionMap, allServiceList);
	}

	private List<Module> resolveAllServicesForActionMap(ActionRequest actionRequest,
			Map<String, List<Action>> actionMap) {
		if (actionMap.isEmpty()) {
			return Collections.emptyList();
		}
		List<Module> moduleList = getServiceQueryBuilder(actionRequest, actionMap);
		if (moduleList.isEmpty()) {
			return Collections.emptyList();
		}
		return getAllServicesQueryBuilder(actionRequest, moduleList);
	}

	private List<Action> flattenActionsWithPaths(Map<String, List<Action>> actionMap, List<Module> allServiceList) {
		List<Action> actionList = new ArrayList<>();
		for (List<Action> actions : actionMap.values()) {
			for (Action action : actions) {
				action.setPath(resolveActionPath(action, allServiceList));
				actionList.add(action);
			}
		}
		return actionList;
	}
	

	public List<Action> getAllMDMSActions(ActionRequest actionRequest)
			throws JSONException, UnsupportedEncodingException {
		List<String> rolecodes = actionRequest.getRoleCodes();
		Utils.validateRoleCodes(rolecodes);
		String tenantid = actionRequest.getTenantId() != null ? actionRequest.getTenantId() : "";
		boolean enabled = actionRequest.getEnabled() == null || Boolean.TRUE.equals(actionRequest.getEnabled());

		String roleActionsResponse = fetchMdmsRoleActionsResponse(actionRequest, buildQuotedCsv(rolecodes), tenantid);
		JSONArray mdmsArray = new JSONArray(JsonPath.read(roleActionsResponse, roleActionPath).toString());
		String actionIdList = joinMdmsActionIds(mdmsArray);

		String actFilter = actionFilter.replace("$actionid", actionIdList).replace("$enabled", Boolean.toString(enabled));
		String actSearchFilter = actionSearchFilter.replace("$actionid", actionIdList);
		String filterToUse = actionRequest.getEnabled() != null ? actFilter : actSearchFilter;

		String actionResponse = fetchMdmsActionsResponse(actionRequest, filterToUse, tenantid);
		String jsonpath = actionRequest.getActionMaster() != null
				? actionTestPath + actionRequest.getActionMaster()
				: actionPath;
		JSONArray actionsArray = new JSONArray(JsonPath.read(actionResponse, jsonpath).toString());
		return convertToAction(actionRequest, actionsArray);
	}

	private String fetchMdmsRoleActionsResponse(ActionRequest actionRequest, String quotedRoleCodes, String tenantid) {
		String rFilter = roleFilter.replace("$rolecode", quotedRoleCodes);
		MdmsCriteriaReq mcq = getRoleActionMDMSCriteria(actionRequest, rFilter);
		try {
			String res = restTemplate.postForObject(url, mcq, String.class);
			if (res == null || res.isBlank()) {
				throw new CustomException("MDMS_FETCH_ERROR", "Failed to fetch role actions from MDMS");
			}
			return res;
		} catch (CustomException ex) {
			throw ex;
		} catch (Exception e) {
			LOGGER.error("Exception while fetching role actions from MDMS for tenant {}: {}", tenantid,
					e.getMessage());
			throw new CustomException("MDMS_FETCH_ERROR", "Failed to fetch role actions from MDMS");
		}
	}

	private String fetchMdmsActionsResponse(ActionRequest actionRequest, String filterToUse, String tenantid) {
		MdmsCriteriaReq actionmcq = new MdmsCriteriaReq();
		List<MasterDetail> actionmasterDetails = new ArrayList<>();
		List<ModuleDetail> actionmoduleDetail = new ArrayList<>();
		actionmcq.setRequestInfo(getRInfo());
		MdmsCriteria actionmc = new MdmsCriteria();
		actionmc.setTenantId(resolveMdmsTenantId(tenantid));
		getMdmsActionCriteria(actionRequest, filterToUse, actionmcq, actionmasterDetails, actionmoduleDetail, actionmc);
		return restTemplate.postForObject(url, actionmcq, String.class);
	}

	private static String resolveMdmsTenantId(String tenantid) {
		if (tenantid.contains(".")) {
			return tenantid.split("\\.")[0];
		}
		return tenantid;
	}

	private static String buildQuotedCsv(List<String> values) {
		return values.stream().map(value -> "'" + value + "'").collect(Collectors.joining(","));
	}

	private static String joinMdmsActionIds(JSONArray mdmsArray) throws JSONException {
		StringBuilder actionids = new StringBuilder();
		for (int i = 0; i < mdmsArray.length(); i++) {
			if (!actionids.isEmpty()) {
				actionids.append(',');
			}
			actionids.append(mdmsArray.getJSONObject(i).getInt("actionid"));
		}
		return actionids.toString();
	}

private MdmsCriteriaReq getRoleActionMDMSCriteria(ActionRequest actionRequest, String roleFilter) {
	MdmsCriteriaReq mcq = new MdmsCriteriaReq();
	List<MasterDetail> masterDetails = new ArrayList<>();
	List<ModuleDetail> moduleDetail = new ArrayList<>();
	mcq.setRequestInfo(getRInfo());
	MdmsCriteria mc = new MdmsCriteria();
	mc.setTenantId(actionRequest.getTenantId());
	ModuleDetail md = new ModuleDetail();
	md.setModuleName(roleActionModule);
	MasterDetail masterDetail = new MasterDetail();
	masterDetail.setName(roleActionMaster);
	masterDetail.setFilter(roleFilter);
	masterDetails.add(masterDetail);
	md.setMasterDetails(masterDetails);
	moduleDetail.add(md);
	mc.setModuleDetails(moduleDetail);
	mcq.setMdmsCriteria(mc);
	return mcq;
}

private void getMdmsActionCriteria(ActionRequest actionRequest, String actionFilter, MdmsCriteriaReq actionmcq,
		List<MasterDetail> actionmasterDetails, List<ModuleDetail> actionmoduleDetail, MdmsCriteria actionmc) {
	ModuleDetail actionmd = new ModuleDetail();
	
	
	MasterDetail actionmasterDetail = new MasterDetail();
	if(actionRequest.getActionMaster() != null){
		actionmd.setModuleName(actionTestModule);
		actionmasterDetail.setName(actionRequest.getActionMaster()); 
	} else {
		actionmd.setModuleName(actionModule);
		actionmasterDetail.setName(actionMaster);
	}
	
	actionmasterDetail.setFilter(actionFilter);
	actionmasterDetails.add(actionmasterDetail);
	actionmd.setMasterDetails(actionmasterDetails);
	actionmoduleDetail.add(actionmd);
	actionmc.setModuleDetails(actionmoduleDetail);
	actionmcq.setMdmsCriteria(actionmc);
}

	private List<Action> convertToAction(ActionRequest actionRequest, JSONArray actionsArray) throws JSONException {
		List<Action> actionList = new ArrayList<>();
		for (int i = 0; i < actionsArray.length(); i++) {
			actionList.add(mapJsonObjectToAction(actionsArray.getJSONObject(i), actionRequest));
		}
		return actionList;
	}

	private Action mapJsonObjectToAction(org.json.JSONObject jsonObject, ActionRequest actionRequest)
			throws JSONException {
		Action act = new Action();
		act.setDisplayName(jsonObject.optString("displayName", ""));
		act.setUrl(jsonObject.optString("url", ""));
		act.setEnabled(resolveEnabledFlag(jsonObject));
		act.setId(jsonObject.has("id") ? jsonObject.getLong("id") : 0L);
		act.setName(jsonObject.optString("name", ""));
		act.setOrderNumber(jsonObject.has("orderNumber") ? jsonObject.getInt("orderNumber") : 0);
		act.setParentModule(jsonObject.has("parentModule") ? jsonObject.get("parentModule").toString() : "");
		act.setPath(jsonObject.optString("path", ""));
		act.setQueryParams(jsonObject.has("queryParams") ? jsonObject.get("queryParams").toString() : "");
		act.setServiceCode(jsonObject.optString("serviceCode", ""));
		act.setNavigationURL(jsonObject.optString("navigationURL", ""));
		act.setLeftIcon(jsonObject.optString("leftIcon", ""));
		act.setRightIcon(jsonObject.optString("rightIcon", ""));
		act.setTenantId(actionRequest.getTenantId());
		return act;
	}

	private boolean resolveEnabledFlag(org.json.JSONObject jsonObject) throws JSONException {
		if (!jsonObject.has(PARAM_ENABLED)) {
			return false;
		}
		Object enabledValue = jsonObject.get(PARAM_ENABLED);
		if (enabledValue instanceof Boolean booleanValue) {
			return booleanValue;
		}
		if (enabledValue instanceof String stringValue) {
			return Boolean.parseBoolean(stringValue);
		}
		return false;
	}
    
	public static RequestInfo getRInfo()
	{
				RequestInfo ri = new RequestInfo();
				ri.setAction("action");
				ri.setAuthToken("a487e887-cafd-41cf-bb8a-2245acbb6c01");
					ri.setApiId("apiId");
				ri.setVer("version");
				ri.setDid("did");
				ri.setKey("key");
				ri.setMsgId("msgId");
				ri.setRequesterId("requestId");
		return ri;
	}
	
	private String getPath(String serviceCode, List<Module> modules) {

		String path = "";

		for (Module module : modules) {

			if (serviceCode.equals(module.getCode())) {

				if (module.getParentModule() == null || module.getParentModule().isEmpty()) {

					path = module.getName();
					return path;

				}

				path = module.getName();

				path = getCompletePath(module, path, modules);

			}
		}

		return path;
	}

	private String getCompletePath(Module module, String path, List<Module> modules) {
		if (modules.isEmpty() || module.getParentModule() == null) {
			return path;
		}
		for (Module loopmodule : modules) {
			if (!module.getParentModule().equals(loopmodule.getId().toString())) {
				continue;
			}
			String prefixed = loopmodule.getName() + "." + path;
			if (loopmodule.getParentModule() == null || loopmodule.getParentModule().isEmpty()) {
				return prefixed;
			}
			String path2 = getCompletePath(loopmodule, "", modules);
			return path2.isEmpty() ? prefixed : path2 + prefixed;
		}
		return path;
	}

	private String resolveActionPath(Action action, List<Module> allServiceList) {
		if (allServiceList.isEmpty()) {
			return "";
		}
		String path = getPath(action.getServiceCode(), allServiceList);
		if (path.isEmpty()) {
			return path;
		}
		path = path + "." + action.getName();
		String[] output = path.split("\\.");
		for (Module mod : allServiceList) {
			if (mod.getName().equals(output[0]) && mod.getParentModule() != null) {
				return "";
			}
		}
		return path;
	}

	private void logActionMutation(String label, ActionRequest actionRequest) {
		if (LOGGER.isInfoEnabled()) {
			LOGGER.info("{} tenant={} actionNames={}", label, actionRequest.getTenantId(),
					actionNamesForLog(actionRequest));
		}
	}

	private static String actionNamesForLog(final ActionRequest actionRequest) {
		if (actionRequest.getActions() == null) {
			return "[]";
		}
		StringJoiner names = new StringJoiner(",");
		for (Action action : actionRequest.getActions()) {
			if (action.getName() != null) {
				names.add(action.getName());
			}
		}
		return names.toString();
	}

}
