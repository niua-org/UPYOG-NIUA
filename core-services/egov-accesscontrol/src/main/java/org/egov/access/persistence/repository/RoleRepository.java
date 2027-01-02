package org.egov.access.persistence.repository;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.egov.access.domain.model.Role;
import org.egov.access.persistence.repository.querybuilder.RoleQueryBuilder;
import org.egov.access.web.contract.role.RoleRequest;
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

import com.jayway.jsonpath.JsonPath;



/**
 * JDBC and MDMS persistence for access-control roles.
 */
@SuppressWarnings("java:S2143") // JDBC java.sql.Date for column binding; see SONAR_EXCEPTIONS.md
@Repository
public class RoleRepository {

	private static final Logger LOGGER = LoggerFactory.getLogger(RoleRepository.class);

	private static final String PARAM_DESCRIPTION = "description";

	private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
	private final RestTemplate restTemplate;
	private final String roleFilter;
	private final String url;
	private final String rolePath;
	private final String moduleName;
	private final String rolesMaster;

	public RoleRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate, RestTemplate restTemplate,
			@Value("${mdms.roles.filter}") String roleFilter,
			@Value("${egov.mdms.host}${egov.mdms.path}") String url,
			@Value("${mdms.role.path}") String rolePath,
			@Value("${mdms.rolemodule.name}") String moduleName,
			@Value("${mdms.rolemaster.name}") String rolesMaster) {
		this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
		this.restTemplate = restTemplate;
		this.roleFilter = roleFilter;
		this.url = url;
		this.rolePath = rolePath;
		this.moduleName = moduleName;
		this.rolesMaster = rolesMaster;
	}
	
	public List<Role> createRole(final RoleRequest roleRequest) {

		if (LOGGER.isInfoEnabled()) {
			LOGGER.info("Create Role Repository roleCount={}",
					roleRequest.getRoles() != null ? roleRequest.getRoles().size() : 0);
		}
		final String roleInsert = RoleQueryBuilder.insertRoleQuery();

		List<Role> roles = roleRequest.getRoles();

		List<Map<String, Object>> batchValues = new ArrayList<>(roles.size());
		for (Role role : roles) {
			batchValues.add(new MapSqlParameterSource("name", role.getName()).addValue("code", role.getCode())
					.addValue(PARAM_DESCRIPTION, role.getDescription())
					.addValue("createdby", Long.valueOf(roleRequest.getRequestInfo().getUserInfo().getId()))
					.addValue("createddate", new java.sql.Date(new java.util.Date().getTime()))
					.addValue("lastmodifiedby", Long.valueOf(roleRequest.getRequestInfo().getUserInfo().getId()))
					.addValue("lastmodifieddate", new java.sql.Date(new java.util.Date().getTime())).getValues());
		}

		namedParameterJdbcTemplate.batchUpdate(roleInsert, batchValues.toArray(new Map[roles.size()]));

		return roles;

	}

	public List<Role> updateRole(final RoleRequest roleRequest) {

		if (LOGGER.isInfoEnabled()) {
			LOGGER.info("update Role Repository roleCount={}",
					roleRequest.getRoles() != null ? roleRequest.getRoles().size() : 0);
		}
		final String roleUpdate = RoleQueryBuilder.updateRoleQuery();

		List<Role> roles = roleRequest.getRoles();

		List<Map<String, Object>> batchValues = new ArrayList<>(roles.size());

		for (Role role : roles) {
			batchValues.add(new MapSqlParameterSource("name", role.getName()).addValue("code", role.getCode())
					.addValue(PARAM_DESCRIPTION, role.getDescription())
					.addValue("lastmodifiedby", Long.valueOf(roleRequest.getRequestInfo().getUserInfo().getId()))
					.addValue("lastmodifieddate", new java.sql.Date(new java.util.Date().getTime())).getValues());
		}

		namedParameterJdbcTemplate.batchUpdate(roleUpdate, batchValues.toArray(new Map[roles.size()]));

		return roles;
	}

	public boolean checkRoleNameDuplicationValidationErrors(String roleName) {

		final String query = RoleQueryBuilder.checkRoleNameDuplicationValidationErrors();

		final Map<String, Object> parametersMap = new HashMap<>();

		parametersMap.put("name", roleName);
		SqlRowSet sqlRowSet = namedParameterJdbcTemplate.queryForRowSet(query, parametersMap);

		if (!sqlRowSet.next()) {
			return false;
		}
		String code = sqlRowSet.getString(1);
		return code != null && !code.isEmpty();
	}
public List<Role> getAllMDMSRoles(RoleSearchCriteria roleSearchCriteria) throws JSONException, UnsupportedEncodingException {
		String res = "";
		String rFilter = roleFilter;
		List<String> rolecodes = roleSearchCriteria.getCodes();
		StringBuilder rolecodelist = new StringBuilder();
		
		for(int i=0;i<rolecodes.size();i++) {
			rolecodelist.append("'");
			rolecodelist.append(rolecodes.get(i));
			rolecodelist.append("'");
			if(i != rolecodes.size()-1)
				rolecodelist.append(",");
		}
		rFilter = rFilter.replace("$code", rolecodelist.toString());
		MdmsCriteriaReq mcq = getRoleMDMSCriteria(roleSearchCriteria, rFilter);
		LOGGER.info("Role Filter: {}", rFilter);
		LOGGER.info("The URL is: {}", url);
		
		try {
		res = restTemplate.postForObject(url, mcq, String.class);
		} catch(Exception e){
			LOGGER.error("Error while fetching roles from MDMS: {}", e.getMessage());
		}

		Object jsonObject = JsonPath.read(res,rolePath);
		JSONArray mdmsArray = new JSONArray(jsonObject.toString());
		LOGGER.info("Role  from MDMS: {}", jsonObject);
		
		
		return convertToRole(mdmsArray);
	}

private MdmsCriteriaReq getRoleMDMSCriteria(RoleSearchCriteria roleSearchCriteria,String roleFilter) {
	String mName = "";
	
	mName = moduleName;
	String tenantId = "";
	tenantId = roleSearchCriteria.getTenantId();
	LOGGER.info("Tenant id from repository: {}", tenantId);
	MdmsCriteriaReq mcq = new MdmsCriteriaReq();
	List<MasterDetail> masterDetails = new ArrayList<>();
	List<ModuleDetail> moduleDetail = new ArrayList<>();
	mcq.setRequestInfo(getRInfo());
	MdmsCriteria mc = new MdmsCriteria();
	if(tenantId.contains(".")){
		 String[] stateid = tenantId.split("\\.");
		 LOGGER.info("State IDs are :{}", (Object) stateid);
		 mc.setTenantId(stateid[0]);
		 
	 } else {
		 mc.setTenantId(tenantId);
		 
	 }
	ModuleDetail md = new ModuleDetail();
	md.setModuleName(mName);
	MasterDetail masterDetail = new MasterDetail();
	masterDetail.setName(rolesMaster);
	if(!roleSearchCriteria.getCodes().isEmpty()){
	masterDetail.setFilter(roleFilter);
	}
	masterDetails.add(masterDetail);
	md.setMasterDetails(masterDetails);
	moduleDetail.add(md);
	mc.setModuleDetails(moduleDetail);
	mcq.setMdmsCriteria(mc);
	return mcq;
}



private List<Role> convertToRole(JSONArray roleArray)
		throws JSONException {
	List<Role> roleList = new ArrayList<>();
	for (int i = 0; i < roleArray.length(); i++) {
		Role role = new Role();
		if(roleArray.getJSONObject(i).has("code")){
			role.setCode(roleArray.getJSONObject(i).getString("code"));
		} else {role.setCode("");}
		if(roleArray.getJSONObject(i).has("name")){
		role.setName(roleArray.getJSONObject(i).getString("name"));
		} else {role.setName("");}
		if(roleArray.getJSONObject(i).has(PARAM_DESCRIPTION)){
		role.setDescription(roleArray.getJSONObject(i).getString(PARAM_DESCRIPTION));
		} else {role.setDescription("");}
		roleList.add(role);
	}
 
	 return roleList;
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

	

}
