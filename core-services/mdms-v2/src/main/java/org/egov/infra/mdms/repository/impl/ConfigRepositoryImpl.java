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

import static org.egov.infra.mdms.constants.ConfigConstants.*;
import static org.egov.infra.mdms.repository.querybuilder.ConfigQueryBuilder.*;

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
        String environment = config.getEnvironment() == null ? DEFAULT_ENVIRONMENT : config.getEnvironment();
        int updated = jdbcTemplate.update(
                UPDATE_STATUS_QUERY,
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
                FIND_BY_ID_QUERY,
                configRowMapper(),
                id,
                tenantId);
        return results.isEmpty() ? null : results.get(0);
    }

    /** Checks whether a pending configuration exists in the same scope. */
    @Override
    public boolean existsPendingConfig(Config config) {
        Integer count = jdbcTemplate.queryForObject(
                EXISTS_PENDING_QUERY,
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
        Integer count = jdbcTemplate.queryForObject(
                EXISTS_CONFIG_QUERY, Integer.class, tenantId, configType, environment, themeType);
        return count != null && count > 0;
    }

    /** Determines whether the configuration is the first theme in its scope. */
    @Override
    public boolean isFirstConfig(String id) {
        Integer count = jdbcTemplate.queryForObject(
                IS_FIRST_CONFIG_QUERY, Integer.class, id);
        return count != null && count == 1;
    }

    /** Checks whether a theme name already exists in the given scope. */
    @Override
    public boolean existsConfigName(
            String tenantId, String configType, String environment, String themeType, String configName) {
        Integer count = jdbcTemplate.queryForObject(
                EXISTS_CONFIG_NAME_QUERY,
                Integer.class, tenantId, configType, environment, themeType, configName);
        return count != null && count > 0;
    }

    /** Sets an approved configuration as the only active default in its scope. */
    @Override
    @Transactional
    public void setDefaultConfig(Config config) {
        String environment = config.getEnvironment() == null
                ? DEFAULT_ENVIRONMENT : config.getEnvironment();
        Integer eligible = jdbcTemplate.queryForObject(
                ELIGIBLE_DEFAULT_QUERY,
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
                SET_DEFAULT_QUERY,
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
        auditConfig(config, SET_DEFAULT);
    }

    /** Activates or deactivates an already deployed form. */
    @Override
    @Transactional
    public void setFormActive(Config config, boolean active) {
        String environment = config.getEnvironment() == null ? DEFAULT_ENVIRONMENT : config.getEnvironment();
        int updated = jdbcTemplate.update(
                SET_FORM_ACTIVE_QUERY,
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
        auditConfig(config, active ? ACTIVATE : DEACTIVATE);
    }

    /** Deploys an approved configuration and records an audit snapshot. */
    @Override
    @Transactional
    public void deployConfig(Config config) {
        String environment = config.getEnvironment() == null ? DEFAULT_ENVIRONMENT : config.getEnvironment();
        Integer approved = jdbcTemplate.queryForObject(
                APPROVED_CONFIG_QUERY,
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

        if (THEME_CONFIG_TYPE.equalsIgnoreCase(config.getConfigType())) {
            deactivateAndAudit(config, environment);
        }

        int updated = jdbcTemplate.update(
                DEPLOY_CONFIG_QUERY,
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
        auditConfig(config, DEPLOY);
    }

    /** {@inheritDoc} */
    @Override
    public List<Config> search(
            String id,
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
        return search(id, tenantId, configType, environment, themeType, businessService, module,
                status, isActive, offset, limit, null);
    }

    /** {@inheritDoc} */
    @Override
    public List<Config> searchByCreator(
            String tenantId,
            String configType,
            String environment,
            String themeType,
            String businessService,
            String module,
            String status,
            Boolean isActive,
            int offset,
            int limit,
            String creator) {
        return search(null, tenantId, configType, environment, themeType, businessService, module,
                status, isActive, offset, limit, creator);
    }

    /** Builds optional filters before applying the database limit and offset. */
    private List<Config> search(
            String id,
            String tenantId,
            String configType,
            String environment,
            String themeType,
            String businessService,
            String module,
            String status,
            Boolean isActive,
            int offset,
            int limit,
            String creator) {
        StringBuilder sql = new StringBuilder(SEARCH_BASE_QUERY);
        List<Object> parameters = new ArrayList<>();
        parameters.add(tenantId);
        parameters.add(configType);

        // The service omits this filter for exact IDs and cross-environment workflow listings.
        if (environment != null && !environment.isBlank()) {
            sql.append(" AND UPPER(environment) = UPPER(?)");
            parameters.add(environment);
        }
        appendFilter(sql, parameters, "createdby", creator);
        if (id != null && !id.isBlank()) {
            sql.append(" AND id = ?::uuid");
            parameters.add(id);
        }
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
                AUDIT_QUERY,
                operation,
                config.getId(),
                config.getTenantId());
    }

    private void deactivateAndAudit(Config config, String environment) {
        jdbcTemplate.update(
                DEACTIVATE_AND_AUDIT_QUERY,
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
            throw new CustomException(
                    ConfigConstants.CONFIG_JSON_INVALID,
                    ConfigConstants.CONFIG_JSON_INVALID_MESSAGE);
        }
        return config;
    }
}
