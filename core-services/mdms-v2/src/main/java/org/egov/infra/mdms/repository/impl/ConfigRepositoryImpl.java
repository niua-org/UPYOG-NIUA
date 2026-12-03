package org.egov.infra.mdms.repository.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.producer.Producer;
import org.egov.infra.mdms.repository.ConfigRepository;
import org.egov.infra.mdms.constants.ConfigConstants;
import org.egov.tracer.model.CustomException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Stores configuration records and publishes asynchronous lifecycle events.
 */
@Repository
@Slf4j
public class ConfigRepositoryImpl implements ConfigRepository {

    private final Producer producer;
    private final ApplicationConfig applicationConfig;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Creates the configuration repository.
     *
     * @param producer Kafka event producer
     * @param applicationConfig configured event topics
     * @param jdbcTemplate database access helper
     * @param objectMapper JSON serializer
     */
    public ConfigRepositoryImpl(
            Producer producer,
            ApplicationConfig applicationConfig,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper) {
        this.producer = producer;
        this.applicationConfig = applicationConfig;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /** Publishes a create event for a configuration. */
    @Override
    public void create(Config config) {
        log.info("Publishing config create event for id {}", config.getId());
        producer.push(applicationConfig.getSaveConfigTopicName(), config);
    }

    /** Publishes a new configuration or draft for persistence. */
    @Override
    public void createStaging(Config config) {
        log.info("Publishing config staging event for id {}", config.getId());
        producer.push(applicationConfig.getSaveConfigStagingTopicName(), config);
    }

    /** Publishes an update event for a saved draft. */
    @Override
    public void updateDraft(Config config) {
        log.info("Publishing config draft update for id {}", config.getId());
        producer.push(applicationConfig.getUpdateConfigDraftTopicName(), config);
    }

    /** Persists a workflow status transition before returning to the caller. */
    @Override
    @Transactional
    public void update(Config config, String action) {
        String environment = config.getEnvironment() == null ? "PROD" : config.getEnvironment();
        int updated = jdbcTemplate.update(
                "UPDATE ug_configs SET status = ?, workflowid = ?, isactive = ?, " +
                        "lastmodifiedby = ?, lastmodifiedtime = ? " +
                        "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                        "AND UPPER(environment) = UPPER(?) AND status = 'PENDING'",
                config.getStatus(),
                config.getWorkflowId(),
                Boolean.TRUE.equals(config.getIsActive()),
                config.getLastModifiedBy(),
                config.getLastModifiedTime() == null ? System.currentTimeMillis() : config.getLastModifiedTime(),
                config.getId(),
                config.getTenantId(),
                config.getConfigType(),
                environment);
        if (updated != 1) {
            throw new CustomException(
                    ConfigConstants.CONFIG_STATE_INVALID,
                    ConfigConstants.CONFIG_NO_LONGER_PENDING);
        }
        auditConfig(config, action);
        log.info("Persisted config status transition for id {} with status {}", config.getId(), config.getStatus());
    }

    /** Loads a configuration using its id and tenant scope. */
    @Override
    public Config findByIdAndTenantId(String id, String tenantId) {
        List<Config> results = jdbcTemplate.query(
                "SELECT * FROM ug_configs WHERE id = ?::uuid AND tenantid = ?",
                configRowMapper(),
                id,
                tenantId);
        return results.isEmpty() ? null : results.get(0);
    }

    /** Checks whether a pending configuration exists in the same scope. */
    @Override
    public boolean existsPendingConfig(Config config) {
        String sql = "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid = ? AND configtype = ? AND UPPER(environment) = UPPER(?) " +
                "AND themetype IS NOT DISTINCT FROM ? " +
                "AND businessservice IS NOT DISTINCT FROM ? AND module IS NOT DISTINCT FROM ? " +
                "AND status = 'PENDING'";
        Integer count = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                config.getTenantId(),
                config.getConfigType(),
                config.getEnvironment(),
                config.getThemeType(),
                config.getBusinessService(),
                config.getModule());
        return count != null && count > 0;
    }

    /** Checks whether a configuration exists in the given theme scope. */
    @Override
    public boolean existsConfig(String tenantId, String configType, String environment, String themeType) {
        String sql = "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid = ? AND configtype = ? AND UPPER(environment) = UPPER(?) " +
                "AND themetype IS NOT DISTINCT FROM ?";
        Integer count = jdbcTemplate.queryForObject(
                sql, Integer.class, tenantId, configType, environment, themeType);
        return count != null && count > 0;
    }

    /** Determines whether the configuration is the first theme in its scope. */
    @Override
    public boolean isFirstConfig(String id) {
        String sql = "SELECT COUNT(*) FROM ug_configs current_config " +
                "WHERE current_config.id = ?::uuid " +
                "AND current_config.configtype = 'THEME' " +
                "AND NOT EXISTS (" +
                "SELECT 1 FROM ug_configs other_config " +
                "WHERE other_config.tenantid = current_config.tenantid " +
                "AND other_config.configtype = current_config.configtype " +
                "AND UPPER(other_config.environment) = UPPER(current_config.environment) " +
                "AND other_config.themetype IS NOT DISTINCT FROM current_config.themetype " +
                "AND other_config.id <> current_config.id)";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, id);
        return count != null && count == 1;
    }

    /** Checks whether a theme name already exists in the given scope. */
    @Override
    public boolean existsConfigName(
            String tenantId, String configType, String environment, String themeType, String configName) {
        String sql = "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid = ? AND configtype = ? AND UPPER(environment) = UPPER(?) " +
                "AND themetype IS NOT DISTINCT FROM ? AND LOWER(themename) = LOWER(?)";
        Integer count = jdbcTemplate.queryForObject(
                sql, Integer.class, tenantId, configType, environment, themeType, configName);
        return count != null && count > 0;
    }

    /** Sets an approved configuration as the only active default in its scope. */
    @Override
    @Transactional
    public void setDefaultConfig(Config config) {
        String environment = config.getEnvironment() == null ? "PROD" : config.getEnvironment();
        String eligibleSql = "SELECT COUNT(*) FROM ug_configs " +
                "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                "AND UPPER(environment) = UPPER(?) AND themetype IS NOT DISTINCT FROM ? " +
                "AND status IN ('DEFAULT', 'APPROVED')";
        Integer eligible = jdbcTemplate.queryForObject(
                eligibleSql,
                Integer.class,
                config.getId(),
                config.getTenantId(),
                config.getConfigType(),
                environment,
                config.getThemeType());
        if (eligible == null || eligible != 1) {
            throw new CustomException(
                    ConfigConstants.CONFIG_STATE_INVALID,
                    ConfigConstants.CONFIG_APPROVED_REQUIRED_DEFAULT);
        }

        deactivateAndAudit(config, environment);

        int updated = jdbcTemplate.update(
                "UPDATE ug_configs SET isactive = true, status = 'DEPLOYED', " +
                        "lastmodifiedby = ?, lastmodifiedtime = ? " +
                        "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                        "AND UPPER(environment) = UPPER(?) AND themetype IS NOT DISTINCT FROM ? " +
                        "AND status IN ('DEFAULT', 'APPROVED')",
                config.getLastModifiedBy(),
                config.getLastModifiedTime() == null ? System.currentTimeMillis() : config.getLastModifiedTime(),
                config.getId(),
                config.getTenantId(),
                config.getConfigType(),
                environment,
                config.getThemeType());
        if (updated != 1) {
            throw new CustomException(
                    ConfigConstants.CONFIG_DEPLOYMENT_FAILED,
                    ConfigConstants.CONFIG_DEPLOYMENT_DEFAULT_FAILED);
        }
        auditConfig(config, "SET_DEFAULT");
    }

    /** Activates or deactivates an already deployed form. */
    @Override
    @Transactional
    public void setFormActive(Config config, boolean active) {
        String environment = config.getEnvironment() == null ? "PROD" : config.getEnvironment();
        int updated = jdbcTemplate.update(
                "UPDATE ug_configs SET isactive = ?, lastmodifiedby = ?, lastmodifiedtime = ? " +
                        "WHERE id = ?::uuid AND tenantid = ? AND configtype = 'FORM' " +
                        "AND UPPER(environment) = UPPER(?) AND status = 'DEPLOYED'",
                active,
                config.getLastModifiedBy(),
                config.getLastModifiedTime() == null ? System.currentTimeMillis() : config.getLastModifiedTime(),
                config.getId(),
                config.getTenantId(),
                environment);
        if (updated != 1) {
            throw new CustomException(
                    ConfigConstants.CONFIG_STATE_INVALID,
                    ConfigConstants.CONFIG_FORM_NOT_DEPLOYED);
        }
        auditConfig(config, active ? "ACTIVATE" : "DEACTIVATE");
    }

    /** Deploys an approved configuration and records an audit snapshot. */
    @Override
    @Transactional
    public void deployConfig(Config config) {
        String environment = config.getEnvironment() == null ? "PROD" : config.getEnvironment();
        Integer approved = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ug_configs " +
                        "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                        "AND UPPER(environment) = UPPER(?) AND status = 'APPROVED'",
                Integer.class,
                config.getId(),
                config.getTenantId(),
                config.getConfigType(),
                environment);
        if (approved == null || approved != 1) {
            throw new CustomException(
                    ConfigConstants.CONFIG_STATE_INVALID,
                    ConfigConstants.CONFIG_APPROVED_REQUIRED_DEPLOY);
        }

        if ("THEME".equalsIgnoreCase(config.getConfigType())) {
            deactivateAndAudit(config, environment);
        }

        int updated = jdbcTemplate.update(
                "UPDATE ug_configs SET isactive = true, status = 'DEPLOYED', " +
                        "lastmodifiedby = ?, lastmodifiedtime = ? " +
                        "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                        "AND UPPER(environment) = UPPER(?) AND status = 'APPROVED'",
                config.getLastModifiedBy(),
                config.getLastModifiedTime() == null ? System.currentTimeMillis() : config.getLastModifiedTime(),
                config.getId(),
                config.getTenantId(),
                config.getConfigType(),
                environment);
        if (updated != 1) {
            throw new CustomException(
                    ConfigConstants.CONFIG_DEPLOYMENT_FAILED,
                    ConfigConstants.CONFIG_DEPLOYMENT_FAILED_MESSAGE);
        }
        auditConfig(config, "DEPLOY");
    }

    /** Searches configurations with scope, status, active-state and paging filters. */
    @Override
    public List<Config> search(
            String tenantId,
            String configType,
            String environment,
            String themeType,
            String businessService,
            String module,
            String status,
            Boolean isActive,
            int offset,
            int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM ug_configs WHERE tenantid = ? AND configtype = ? " +
                        "AND UPPER(environment) = UPPER(?)");
        List<Object> parameters = new ArrayList<>();
        parameters.add(tenantId);
        parameters.add(configType);
        parameters.add(environment);

        appendFilter(sql, parameters, "themetype", themeType);
        appendFilter(sql, parameters, "businessservice", businessService);
        appendFilter(sql, parameters, "module", module);
        appendFilter(sql, parameters, "status", status);
        if (isActive != null) {
            sql.append(" AND isactive = ?");
            parameters.add(isActive);
        }
        sql.append(" ORDER BY createdtime ASC LIMIT ? OFFSET ?");
        parameters.add(limit);
        parameters.add(offset);

        return jdbcTemplate.query(sql.toString(), configRowMapper(), parameters.toArray());
    }

    private void appendFilter(StringBuilder sql, List<Object> parameters, String column, String value) {
        if (value != null && !value.isBlank()) {
            sql.append(" AND ").append(column).append(" = ?");
            parameters.add(value);
        }
    }

    private void auditConfig(Config config, String operation) {
        jdbcTemplate.update(
                "INSERT INTO ug_configs_audit (" +
                        "id, configid, tenantid, themetype, configtype, themename, config, isactive, status, " +
                        "workflowid, createdby, createdtime, lastmodifiedby, lastmodifiedtime, environment, " +
                        "businessservice, module, additionaldetails, operation) " +
                        "SELECT gen_random_uuid(), id, tenantid, themetype, configtype, themename, config, " +
                        "isactive, status, workflowid, createdby, createdtime, lastmodifiedby, lastmodifiedtime, " +
                        "environment, businessservice, module, additionaldetails, ? " +
                        "FROM ug_configs WHERE id = ?::uuid AND tenantid = ?",
                operation,
                config.getId(),
                config.getTenantId());
    }

    private void deactivateAndAudit(Config config, String environment) {
        jdbcTemplate.update(
                "WITH changed AS (" +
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
                        "environment, businessservice, module, additionaldetails, 'DEACTIVATE' FROM changed",
                config.getLastModifiedBy(),
                config.getLastModifiedTime() == null ? System.currentTimeMillis() : config.getLastModifiedTime(),
                config.getTenantId(),
                config.getConfigType(),
                environment,
                config.getThemeType());
    }

    private RowMapper<Config> configRowMapper() {
        return this::mapConfig;
    }

    private Config mapConfig(ResultSet rs, int rowNum) throws SQLException {
        Config config = new Config();
        config.setId(rs.getString("id"));
        config.setTenantId(rs.getString("tenantid"));
        config.setConfigType(rs.getString("configtype"));
        config.setThemeType(rs.getString("themetype"));
        config.setThemeName(rs.getString("themename"));
        config.setStatus(rs.getString("status"));
        config.setWorkflowId(rs.getString("workflowid"));
        config.setIsActive(rs.getBoolean("isactive"));
        config.setCreatedBy(rs.getString("createdby"));
        config.setCreatedTime(rs.getLong("createdtime"));
        config.setLastModifiedBy(rs.getString("lastmodifiedby"));
        config.setLastModifiedTime(rs.getLong("lastmodifiedtime"));
        config.setEnvironment(rs.getString("environment"));
        config.setBusinessService(rs.getString("businessservice"));
        config.setModule(rs.getString("module"));

        try {
            String json = rs.getString("config");
            if (json != null) {
                config.setConfig(objectMapper.readValue(json, Map.class));
            }
            String additionalDetails = rs.getString("additionaldetails");
            if (additionalDetails != null) {
                config.setAdditionalDetails(objectMapper.readValue(additionalDetails, Map.class));
            }
        } catch (IOException exception) {
            throw new CustomException("CONFIG_JSON_INVALID", "Unable to parse configuration data");
        }
        return config;
    }
}
