package org.egov.access.persistence.repository.querybuilder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * RoleQueryBuilder for the access-control (org.egov.access.persistence.repository.querybuilder).
 */
@Component
public class RoleQueryBuilder {

	private static final Logger logger = LoggerFactory.getLogger(RoleQueryBuilder.class);

	private static final String CHECK_ROLE_NAME_DUPLICATION_QUERY = "select code from eg_ms_role where name=:name";

	private RoleQueryBuilder() {
		// utility
	}

	public static String insertRoleQuery() {

		logger.info("RoleQueryBuilder : InsertRoleQuery");
		return "INSERT INTO eg_ms_role(name,code,description,createdby,createddate,lastmodifiedby,lastmodifieddate) values "
				+ "(:name,:code,:description,:createdby,:createddate,:lastmodifiedby,:lastmodifieddate)";
	}

	public static String updateRoleQuery() {
		logger.info("RoleQueryBuilder : updateRoleQuery");
		return "update eg_ms_role set code=:code,description=:description,lastmodifiedby=:lastmodifiedby,lastmodifieddate=:lastmodifieddate where name=:name";
	}

	public static String checkRoleNameDuplicationValidationErrors() {
		logger.info("RoleQueryBuilder : checkRoleNameDuplicationValidationErrors");
		return CHECK_ROLE_NAME_DUPLICATION_QUERY;
	}

}
