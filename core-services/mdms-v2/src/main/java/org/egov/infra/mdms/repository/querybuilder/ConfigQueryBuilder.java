package org.egov.infra.mdms.repository.querybuilder;

import org.springframework.stereotype.Component;

/** Builds SQL statements used by the configuration repository. */
@Component
public class ConfigQueryBuilder {

    public static final String UPDATE_STATUS_QUERY =
            "UPDATE ug_configs SET status = ?, workflowid = ?, isactive = ?, " +
            "lastmodifiedby = ?, lastmodifiedtime = ? " +
            "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
            "AND UPPER(environment) = UPPER(?) AND status = 'PENDING'";

    public static final String FIND_BY_ID_QUERY =
            "SELECT * FROM ug_configs WHERE id = ?::uuid AND tenantid = ?";

    public String updateStatusQuery() {
        return UPDATE_STATUS_QUERY;
    }

    public String findByIdQuery() {
        return FIND_BY_ID_QUERY;
    }

    public String existsPendingQuery() {
        return "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid = ? AND configtype = ? AND UPPER(environment) = UPPER(?) " +
                "AND themetype IS NOT DISTINCT FROM ? " +
                "AND businessservice IS NOT DISTINCT FROM ? AND module IS NOT DISTINCT FROM ? " +
                "AND status = 'PENDING'";
    }

    public String existsConfigQuery() {
        return "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid = ? AND configtype = ? AND UPPER(environment) = UPPER(?) " +
                "AND themetype IS NOT DISTINCT FROM ?";
    }

    public String isFirstConfigQuery() {
        return "SELECT COUNT(*) FROM ug_configs current_config " +
                "WHERE current_config.id = ?::uuid " +
                "AND current_config.configtype = 'THEME' " +
                "AND NOT EXISTS (" +
                "SELECT 1 FROM ug_configs other_config " +
                "WHERE other_config.tenantid = current_config.tenantid " +
                "AND other_config.configtype = current_config.configtype " +
                "AND UPPER(other_config.environment) = UPPER(current_config.environment) " +
                "AND other_config.themetype IS NOT DISTINCT FROM current_config.themetype " +
                "AND other_config.id <> current_config.id)";
    }

    public String existsConfigNameQuery() {
        return "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid = ? AND configtype = ? AND UPPER(environment) = UPPER(?) " +
                "AND themetype IS NOT DISTINCT FROM ? AND LOWER(themename) = LOWER(?)";
    }

    public String eligibleDefaultQuery() {
        return "SELECT COUNT(*) FROM ug_configs " +
                "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                "AND UPPER(environment) = UPPER(?) AND themetype IS NOT DISTINCT FROM ? " +
                "AND status IN ('DEFAULT', 'APPROVED')";
    }

    public String setDefaultQuery() {
        return "UPDATE ug_configs SET isactive = true, status = 'DEPLOYED', " +
                "lastmodifiedby = ?, lastmodifiedtime = ? " +
                "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                "AND UPPER(environment) = UPPER(?) AND themetype IS NOT DISTINCT FROM ? " +
                "AND status IN ('DEFAULT', 'APPROVED')";
    }

    public String setFormActiveQuery() {
        return "UPDATE ug_configs SET isactive = ?, lastmodifiedby = ?, lastmodifiedtime = ? " +
                "WHERE id = ?::uuid AND tenantid = ? AND configtype = 'FORM' " +
                "AND UPPER(environment) = UPPER(?) AND status = 'DEPLOYED'";
    }

    public String approvedConfigQuery() {
        return "SELECT COUNT(*) FROM ug_configs " +
                "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                "AND UPPER(environment) = UPPER(?) AND status = 'APPROVED'";
    }

    public String deployConfigQuery() {
        return "UPDATE ug_configs SET isactive = true, status = 'DEPLOYED', " +
                "lastmodifiedby = ?, lastmodifiedtime = ? " +
                "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                "AND UPPER(environment) = UPPER(?) AND status = 'APPROVED'";
    }

    public String searchBaseQuery() {
        return "SELECT * FROM ug_configs WHERE tenantid = ? AND configtype = ? " +
                "AND UPPER(environment) = UPPER(?)";
    }

    public String auditQuery() {
        return "INSERT INTO ug_configs_audit (" +
                "id, configid, tenantid, themetype, configtype, themename, config, isactive, status, " +
                "workflowid, createdby, createdtime, lastmodifiedby, lastmodifiedtime, environment, " +
                "businessservice, module, additionaldetails, operation) " +
                "SELECT gen_random_uuid(), id, tenantid, themetype, configtype, themename, config, " +
                "isactive, status, workflowid, createdby, createdtime, lastmodifiedby, lastmodifiedtime, " +
                "environment, businessservice, module, additionaldetails, ? " +
                "FROM ug_configs WHERE id = ?::uuid AND tenantid = ?";
    }

    public String deactivateAndAuditQuery() {
        return "WITH changed AS (" +
                "UPDATE ug_configs SET isactive = false, status = 'APPROVED', " +
                "lastmodifiedby = ?, lastmodifiedtime = ? " +
                "WHERE tenantid = ? AND configtype = ? AND UPPER(environment) = UPPER(?) " +
                "AND themetype IS NOT DISTINCT FROM ? AND isactive = true " +
                "RETURNING *" +
                ") INSERT INTO ug_configs_audit (" +
                "id, configid, tenantid, themetype, configtype, themename, config, isactive, status, " +
                "workflowid, createdby, createdtime, lastmodifiedby, lastmodifiedtime, environment, " +
                "businessservice, module, additionaldetails, operation) " +
                "SELECT gen_random_uuid(), id, tenantid, themetype, configtype, themename, config, " +
                "isactive, status, workflowid, createdby, createdtime, lastmodifiedby, lastmodifiedtime, " +
                "environment, businessservice, module, additionaldetails, 'DEACTIVATE' FROM changed";
    }
}
