package org.egov.infra.mdms.repository;

import java.util.List;
import org.egov.infra.mdms.model.Config;

/**
 * Persistence and event-publishing operations for generic configurations.
 */
public interface ConfigRepository {

    /** Publishes a configuration create event. */
    void create(Config config);

    /** Publishes a new configuration or draft for persistence. */
    void createStaging(Config config);

    /** Publishes an update to an existing draft. */
    void updateDraft(Config config);

    /** Publishes a workflow status update. */
    void update(Config config, String action);

    /** Loads one configuration scoped by identifier and tenant. */
    Config findByIdAndTenantId(String id, String tenantId);

    /** Checks whether a pending configuration exists in the same scope. */
    boolean existsPendingConfig(Config config);

    /** Checks whether a configuration exists in the given theme scope. */
    boolean existsConfig(String tenantId, String configType, String environment, String themeType);

    /** Determines whether the configuration is the first theme in its scope. */
    boolean isFirstConfig(String id);

    /** Checks whether a theme name already exists in the given scope. */
    boolean existsConfigName(
            String tenantId, String configType, String environment, String themeType, String configName);

    /** Sets the selected approved configuration as the default in its scope. */
    void setDefaultConfig(Config config);

    /** Activates or deactivates an already deployed form. */
    void setFormActive(Config config, boolean active);

    /** Deploys an approved configuration and records an audit snapshot. */
    void deployConfig(Config config);

    /** Searches configurations with scope, status, active-state and paging filters. */
    List<Config> search(
            String tenantId,
            String configType,
            String environment,
            String themeType,
            String businessService,
            String module,
            String status,
            Boolean isActive,
            int offset,
            int limit);
}
