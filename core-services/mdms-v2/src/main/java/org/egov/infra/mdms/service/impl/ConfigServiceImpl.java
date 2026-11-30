package org.egov.infra.mdms.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.repository.ConfigRepository;
import org.egov.infra.mdms.service.ConfigService;
import org.egov.infra.mdms.service.WorkflowService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Service
public class ConfigServiceImpl implements ConfigService {

    private static final String THEME_CONFIG_TYPE = "THEME";
    private static final String DRAFT = "DRAFT";
    private static final String PENDING = "PENDING";
    private static final String PUBLISH = "PUBLISH";

    private final ConfigRepository configRepository;
    private final WorkflowService workflowService;

    // Existing callers that omit action retain the previous publish behavior.
    @Override
    public Config create(Config config, RequestInfo requestInfo) {
        return create(config, requestInfo, PUBLISH);
    }

    @Override
    public Config create(Config config, RequestInfo requestInfo, String action) {
        validateConfigType(config);
        String operation = normalizeAction(action);

        initializeMetadata(config);
        validateThemeCreation(config);

        config.setStatus(DRAFT.equals(operation) ? DRAFT : PENDING);
        config.setIsActive(false);

        if (PUBLISH.equals(operation)) {
            config.setWorkflowId(workflowService.createWorkflow(config, requestInfo));
        }

        // Persister inserts both newly saved drafts and direct publications.
        configRepository.createStaging(config);
        return config;
    }

    // Existing callers that omit action retain publish behavior.
    @Override
    public Config update(Config config, RequestInfo requestInfo) {
        return update(config, requestInfo, PUBLISH);
    }

    @Override
    public Config update(Config config, RequestInfo requestInfo, String action) {
        validateConfigType(config);
        String operation = normalizeAction(action);

        if (config.getEnvironment() == null || config.getEnvironment().isBlank()) {
            config.setEnvironment("PROD");
        }

        if (config.getId() == null || config.getId().isBlank()) {
            // Preserve compatibility for older publish clients that submit a new record here.
            if (DRAFT.equals(operation)) {
                throw new IllegalArgumentException("Config id is mandatory when updating a draft");
            }
            initializeMetadata(config);
            validateThemeCreation(config);
            config.setStatus(PENDING);
            config.setIsActive(false);
            config.setWorkflowId(workflowService.createWorkflow(config, requestInfo));
            configRepository.createStaging(config);
            return config;
        }

        validateDraftUpdate(config);
        initializeMetadata(config);
        config.setStatus(DRAFT.equals(operation) ? DRAFT : PENDING);
        config.setIsActive(false);

        // Publishing an existing draft starts workflow but retains its original ID.
        if (PUBLISH.equals(operation)) {
            config.setWorkflowId(workflowService.createWorkflow(config, requestInfo));
        } else {
            config.setWorkflowId(null);
        }

        configRepository.updateDraft(config);
        return config;
    }

    private void validateThemeCreation(Config config) {
        if (!isThemeConfig(config)) {
            return;
        }

        boolean exists = configRepository.existsConfig(
                config.getTenantId(),
                config.getConfigType(),
                config.getEnvironment(),
                config.getThemeType());

        if (!exists) {
            // First theme keeps its reserved display name; it is not automatically deployed.
            config.setThemeName("System Default");
            return;
        }

        if (config.getThemeName() == null || config.getThemeName().isBlank()) {
            throw new IllegalArgumentException("Theme name is mandatory");
        }

        if ("System Default".equalsIgnoreCase(config.getThemeName())) {
            throw new IllegalArgumentException("Theme name 'System Default' is reserved");
        }

        if (configRepository.existsConfigName(
                config.getTenantId(),
                config.getConfigType(),
                config.getEnvironment(),
                config.getThemeType(),
                config.getThemeName())) {
            throw new IllegalArgumentException("Theme name already exists");
        }
    }

    private void validateDraftUpdate(Config config) {
        if (isThemeConfig(config)
                && (config.getThemeName() == null || config.getThemeName().isBlank())) {
            throw new IllegalArgumentException("Theme name is mandatory");
        }
    }

    private String normalizeAction(String action) {
        if (action == null || action.isBlank()
                || PUBLISH.equalsIgnoreCase(action)) {
            return PUBLISH;
        }

        if (DRAFT.equalsIgnoreCase(action)) {
            return DRAFT;
        }

        throw new IllegalArgumentException("Unsupported config action: " + action);
    }

    @Override
    public Config updateWorkflowStatus(
            Config config,
            String action,
            RequestInfo requestInfo) {

        validateConfigType(config);

        if (config.getEnvironment() == null || config.getEnvironment().isBlank()) {
            config.setEnvironment("PROD");
        }

        if ("DEACTIVATE".equalsIgnoreCase(action) && isFormConfig(config)) {
            if (config.getId() == null) {
                throw new IllegalArgumentException("Config id is mandatory for deactivation");
            }

            config.setLastModifiedTime(System.currentTimeMillis());

            if (requestInfo != null && requestInfo.getUserInfo() != null) {
                config.setLastModifiedBy(requestInfo.getUserInfo().getUuid());
            }

            configRepository.setFormActive(config, false);
            config.setStatus("DEPLOYED");
            config.setIsActive(false);
            return config;
        }

        if ("ACTIVATE".equalsIgnoreCase(action)
                || "DEPLOY".equalsIgnoreCase(action)
                || "SET_DEFAULT".equalsIgnoreCase(action)) {
            if (config.getId() == null) {
                throw new IllegalArgumentException("Config id is mandatory for deployment");
            }

            if (isFormConfig(config)) {
                config.setLastModifiedTime(System.currentTimeMillis());

            if (requestInfo != null && requestInfo.getUserInfo() != null) {
                config.setLastModifiedBy(requestInfo.getUserInfo().getUuid());
            }

            configRepository.setFormActive(config, true);
                config.setStatus("DEPLOYED");
                config.setIsActive(true);
            } else {
                // Existing THEME deployment path is intentionally unchanged.
                configRepository.deployConfig(config);
                config.setStatus("DEPLOYED");
                config.setIsActive(true);
            }
            return config;
        }

        if ("APPROVE".equalsIgnoreCase(action)) {
            if (isFormConfig(config)) {
                // Forms become deployed and active immediately after approval.
                config.setStatus("DEPLOYED");
                config.setIsActive(true);
            } else if (isThemeConfig(config) && configRepository.isFirstConfig(config.getId())) {
                // Preserve the existing first-theme auto-deployment behavior.
                config.setStatus("DEPLOYED");
                config.setIsActive(true);
            } else {
                config.setStatus("APPROVED");
                config.setIsActive(false);
            }
        } else if ("REJECT".equalsIgnoreCase(action)) {
            config.setStatus("REJECTED");
            config.setIsActive(false);
        } else {
            throw new IllegalArgumentException("Unsupported workflow action: " + action);
        }

        config.setLastModifiedTime(System.currentTimeMillis());

        if (requestInfo != null && requestInfo.getUserInfo() != null) {
            config.setLastModifiedBy(requestInfo.getUserInfo().getUuid());
        }

        config.setWorkflowId(workflowService.transitionWorkflow(
                config, requestInfo, action));

        configRepository.update(config);
        return config;
    }

    @Override
    public List<Config> search(
            String tenantId,
            String configType,
            String environment,
            String themeType,
            Boolean isActive) {

        if (configType == null || configType.isBlank()) {
            throw new IllegalArgumentException("configType is mandatory");
        }

        if (environment == null || environment.isBlank()) {
            environment = "PROD";
        }

        return configRepository.search(
                tenantId, configType, environment, themeType, isActive);
    }

    private void validateConfigType(Config config) {
        if (config == null) {
            throw new IllegalArgumentException("Config request is mandatory");
        }

        if (config.getConfigType() == null || config.getConfigType().isBlank()) {
            throw new IllegalArgumentException("configType is mandatory");
        }
    }

    private boolean isThemeConfig(Config config) {
        return THEME_CONFIG_TYPE.equalsIgnoreCase(config.getConfigType());
    }

    private boolean isFormConfig(Config config) {
        return "FORM".equalsIgnoreCase(config.getConfigType());
    }

    private void initializeMetadata(Config config) {
        if (config.getEnvironment() == null || config.getEnvironment().isBlank()) {
            config.setEnvironment("PROD");
        }

        if (config.getId() == null || config.getId().isBlank()) {
            config.setId(UUID.randomUUID().toString());
        }

        long now = System.currentTimeMillis();

        if (config.getCreatedTime() == null) {
            config.setCreatedTime(now);
        }

        config.setLastModifiedTime(now);

        if (config.getCreatedBy() == null
                && config.getLastModifiedBy() != null) {
            config.setCreatedBy(config.getLastModifiedBy());
        }
    }
}
