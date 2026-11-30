package org.egov.infra.mdms.repository.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.producer.Producer;
import org.egov.infra.mdms.repository.ConfigRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Repository
@Slf4j
public class ConfigRepositoryImpl implements ConfigRepository {

    private final Producer producer;
    private final ApplicationConfig applicationConfig;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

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

    @Override
    public void create(Config config) {
        log.info("Publishing config create event: {}", config);
        producer.push(applicationConfig.getSaveConfigTopicName(), config);
    }

    @Override
    public void createStaging(Config config) {
        log.info("Publishing config staging event: {}", config);
        producer.push(applicationConfig.getSaveConfigStagingTopicName(), config);
    }

    @Override
    public void updateDraft(Config config) {
        log.info("Publishing generic config draft update: {}", config);
        producer.push(applicationConfig.getUpdateConfigDraftTopicName(), config);
    }

    @Override
    public void update(Config config) {
        log.info("Publishing config status update event: {}", config);
        producer.push(applicationConfig.getUpdateConfigStatusTopicName(), config);
    }

    @Override
    public boolean existsPendingConfig(String tenantId, String configType, String environment, String themeType) {
        String sql = "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid=? AND configtype=? AND UPPER(environment)=UPPER(?) AND themetype IS NOT DISTINCT FROM ? AND status='PENDING'";

        Integer count = jdbcTemplate.queryForObject(
                sql, Integer.class, tenantId, configType, environment, themeType);

        return count != null && count > 0;
    }

    @Override
    public boolean existsConfig(String tenantId, String configType, String environment, String themeType) {
        String sql = "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid=? AND configtype=? AND UPPER(environment)=UPPER(?) AND themetype IS NOT DISTINCT FROM ?";

        Integer count = jdbcTemplate.queryForObject(
                sql, Integer.class, tenantId, configType, environment, themeType);

        return count != null && count > 0;
    }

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

    @Override
    public boolean existsConfigName(
            String tenantId, String configType, String environment, String themeType, String configName) {

        String sql = "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid=? AND configtype=? AND UPPER(environment)=UPPER(?) AND themetype IS NOT DISTINCT FROM ? " +
                "AND LOWER(themename)=LOWER(?)";

        Integer count = jdbcTemplate.queryForObject(
                sql, Integer.class, tenantId, configType, environment, themeType, configName);

        return count != null && count > 0;
    }

    @Override
    public void deactivateAllConfigs(String tenantId, String configType, String environment, String themeType) {
        String sql = "UPDATE ug_configs SET isactive=false " +
                "WHERE tenantid=? AND configtype=? AND UPPER(environment)=UPPER(?) AND themetype IS NOT DISTINCT FROM ? AND isactive=true";

        jdbcTemplate.update(sql, tenantId, configType, environment, themeType);
    }

    @Override
    public boolean existsActiveConfig(String tenantId, String configType, String environment, String themeType) {
        String sql = "SELECT COUNT(*) FROM ug_configs " +
                "WHERE tenantid=? AND configtype=? AND UPPER(environment)=UPPER(?) AND themetype IS NOT DISTINCT FROM ? AND isactive=true";

        Integer count = jdbcTemplate.queryForObject(
                sql, Integer.class, tenantId, configType, environment, themeType);

        return count != null && count > 0;
    }

    @Override
    public void activateOldestConfig(String tenantId, String configType, String environment, String themeType) {
        String sql = "UPDATE ug_configs SET isactive=true WHERE id=(" +
                "SELECT id FROM ug_configs WHERE tenantid=? AND configtype=? AND UPPER(environment)=UPPER(?) AND themetype IS NOT DISTINCT FROM ? " +
                "AND status IN ('DEFAULT','APPROVED') ORDER BY createdtime ASC LIMIT 1)";

        jdbcTemplate.update(sql, tenantId, configType, environment, themeType);
    }

    @Override
    public void setDefaultConfig(
            String id, String tenantId, String configType, String environment, String themeType) {

        deactivateAllConfigs(tenantId, configType, environment, themeType);

        String sql = "UPDATE ug_configs SET isactive=true " +
                "WHERE id=? AND tenantid=? AND configtype=? AND UPPER(environment)=UPPER(?) AND themetype IS NOT DISTINCT FROM ? " +
                "AND status IN ('DEFAULT','APPROVED')";

        jdbcTemplate.update(sql, id, tenantId, configType, environment, themeType);
    }

    @Override
    public void setFormActive(Config config, boolean active) {
        if (config == null || config.getId() == null || config.getTenantId() == null) {
            throw new IllegalArgumentException("FORM id and tenantId are mandatory");
        }

        String environment = config.getEnvironment() == null
                ? "PROD"
                : config.getEnvironment();

        String sql = "UPDATE ug_configs " +
                "SET isactive = ?, lastmodifiedby = ?, lastmodifiedtime = ? " +
                "WHERE id = ?::uuid AND tenantid = ? AND configtype = 'FORM' " +
                "AND UPPER(environment) = UPPER(?) AND status = 'DEPLOYED'";

        int updated = jdbcTemplate.update(
                sql,
                active,
                config.getLastModifiedBy(),
                config.getLastModifiedTime() == null
                        ? System.currentTimeMillis()
                        : config.getLastModifiedTime(),
                config.getId(),
                config.getTenantId(),
                environment);

        if (updated != 1) {
            throw new IllegalStateException(
                    "FORM must be DEPLOYED before it can be activated or deactivated");
        }
    }

    @Override
    @Transactional
    public void deployConfig(Config config) {
        if (config == null || config.getId() == null || config.getTenantId() == null) {
            throw new IllegalArgumentException("Config id and tenantId are mandatory for deployment");
        }

        String environment = config.getEnvironment() == null ? "PROD" : config.getEnvironment();

        // Validate approval before changing the currently deployed configuration.
        String approvedSql = "SELECT COUNT(*) FROM ug_configs " +
                "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                "AND UPPER(environment) = UPPER(?) AND status = 'APPROVED'";

        Integer approved = jdbcTemplate.queryForObject(
                approvedSql, Integer.class, config.getId(), config.getTenantId(),
                config.getConfigType(), environment);

        if (approved == null || approved != 1) {
            throw new IllegalStateException("Only an APPROVED configuration can be deployed");
        }

        // Only THEME has one active configuration per tenant/environment/themeType.
        if ("THEME".equalsIgnoreCase(config.getConfigType())) {
            String deactivateSql = "UPDATE ug_configs SET isactive = FALSE, status = 'APPROVED' " +
                    "WHERE tenantid = ? AND configtype = 'THEME' " +
                    "AND UPPER(environment) = UPPER(?) " +
                    "AND themetype IS NOT DISTINCT FROM ? AND isactive = TRUE";
            jdbcTemplate.update(deactivateSql, config.getTenantId(), environment, config.getThemeType());
        }

        String activateSql = "UPDATE ug_configs SET isactive = TRUE, status = 'DEPLOYED' " +
                "WHERE id = ?::uuid AND tenantid = ? AND configtype = ? " +
                "AND UPPER(environment) = UPPER(?) AND status = 'APPROVED'";
        int updated = jdbcTemplate.update(
                activateSql, config.getId(), config.getTenantId(),
                config.getConfigType(), environment);

        if (updated != 1) {
            throw new IllegalStateException("Configuration deployment failed");
        }
    }

    @Override
    public List<Config> search(
            String tenantId, String configType, String environment, String themeType, Boolean isActive) {

        StringBuilder sql = new StringBuilder(
                "SELECT * FROM ug_configs WHERE tenantid=? AND configtype=? AND UPPER(environment)=UPPER(?)");

        if (themeType != null && !themeType.isBlank()) {
            sql.append(" AND themetype IS NOT DISTINCT FROM ?");
        }

        if (Boolean.TRUE.equals(isActive)) {
            sql.append(" AND isactive=true");
        }

        sql.append(" ORDER BY createdtime ASC");

        return jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> {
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
                            config.setAdditionalDetails(
                                    objectMapper.readValue(additionalDetails, Map.class));
                        }
                    } catch (Exception e) {
                        throw new IllegalStateException("Unable to parse config JSON", e);
                    }

                    return config;
                },
                themeType != null && !themeType.isBlank()
                        ? new Object[]{tenantId, configType, environment, themeType}
                        : new Object[]{tenantId, configType, environment}
        );
    }
}
