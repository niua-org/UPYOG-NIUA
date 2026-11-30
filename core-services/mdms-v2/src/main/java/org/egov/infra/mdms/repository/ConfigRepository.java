package org.egov.infra.mdms.repository;

import java.util.List;
import org.egov.infra.mdms.model.Config;

public interface ConfigRepository {

    void create(Config config);

    void createStaging(Config config);

    void updateDraft(Config config);

    void update(Config config);

    List<Config> search(String tenantId, String configType, String environment, String themeType, Boolean isActive);

    boolean existsPendingConfig(String tenantId, String configType, String environment, String themeType);

    boolean existsConfig(String tenantId, String configType, String environment, String themeType);

    boolean isFirstConfig(String id);

    boolean existsConfigName(String tenantId, String configType, String environment, String themeType, String configName);

    void deactivateAllConfigs(String tenantId, String configType, String environment, String themeType);

    boolean existsActiveConfig(String tenantId, String configType, String environment, String themeType);

    void activateOldestConfig(String tenantId, String configType, String environment, String themeType);

    void setDefaultConfig(String id, String tenantId, String configType, String environment, String themeType);

    void deployConfig(Config config);

    // FORM activation is independent; it must not deactivate other forms.
    void setFormActive(Config config, boolean active);
}
