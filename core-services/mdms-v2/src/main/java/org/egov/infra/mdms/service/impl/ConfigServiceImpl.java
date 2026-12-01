package org.egov.infra.mdms.service.impl;

import lombok.RequiredArgsConstructor;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.repository.ConfigRepository;
import org.egov.infra.mdms.service.ConfigService;
import org.egov.infra.mdms.service.WorkflowService;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Implements configuration lifecycle validation and workflow orchestration.
 */
@RequiredArgsConstructor
@Service
public class ConfigServiceImpl implements ConfigService {

    private static final String THEME_CONFIG_TYPE = "THEME";
    private static final String FORM_CONFIG_TYPE = "FORM";
    private static final String DRAFT = "DRAFT";
    private static final String PENDING = "PENDING";
    private static final String APPROVED = "APPROVED";
    private static final String DEPLOYED = "DEPLOYED";
    private static final String PUBLISH = "PUBLISH";
    private static final String CONFIG_ADMIN_ROLE = "CONFIG_ADMIN";
    private static final int MAX_SEARCH_LIMIT = 500;

    private final ConfigRepository configRepository;
    private final WorkflowService workflowService;
    private final ApplicationConfig applicationConfig;

    /**
     * Creates and publishes a configuration using the default publish action.
     *
     * @param config configuration details
     * @param requestInfo authenticated request information
     * @return the created configuration
     */
    @Override
    public Config create(Config config, RequestInfo requestInfo) {
        return create(config, requestInfo, PUBLISH);
    }

    /**
     * Creates a configuration as a draft or publishes it for approval.
     *
     * @param config configuration details
     * @param requestInfo authenticated request information
     * @param action DRAFT or PUBLISH
     * @return the created configuration
     */
    @Override
    public Config create(Config config, RequestInfo requestInfo, String action) {
        validateConfigType(config);
        String operation = normalizeAction(action);
        applyWorkflowDefaults(config);
        initializeMetadata(config, requestInfo, true);
        validateThemeCreation(config);
        validateNoPendingSubmission(config);

        config.setStatus(DRAFT.equals(operation) ? DRAFT : PENDING);
        config.setIsActive(false);
        if (PUBLISH.equals(operation)) {
            config.setWorkflowId(workflowService.createWorkflow(config, requestInfo));
        }

        configRepository.createStaging(config);
        return config;
    }

    /**
     * Updates a draft using the default publish action.
     *
     * @param config updated configuration details
     * @param requestInfo authenticated request information
     * @return the updated configuration
     */
    @Override
    public Config update(Config config, RequestInfo requestInfo) {
        return update(config, requestInfo, PUBLISH);
    }

    /**
     * Updates a saved draft or publishes it for approval.
     *
     * @param config updated configuration details
     * @param requestInfo authenticated request information
     * @param action DRAFT or PUBLISH
     * @return the updated configuration
     */
    @Override
    public Config update(Config config, RequestInfo requestInfo, String action) {
        validateConfigType(config);
        String operation = normalizeAction(action);

        if (config.getId() == null || config.getId().isBlank()) {
            if (DRAFT.equals(operation)) {
                throw configError("CONFIG_ID_REQUIRED", "Config id is mandatory when updating a draft");
            }
            return create(config, requestInfo, operation);
        }

        Config stored = findStoredConfig(config.getId(), config.getTenantId());
        requireDraft(stored);
        requireMatchingScope(config, stored);

        config.setTenantId(stored.getTenantId());
        config.setConfigType(stored.getConfigType());
        config.setEnvironment(stored.getEnvironment());
        config.setThemeType(stored.getThemeType());
        config.setBusinessService(stored.getBusinessService());
        config.setModule(stored.getModule());
        config.setCreatedBy(stored.getCreatedBy());
        config.setCreatedTime(stored.getCreatedTime());
        initializeMetadata(config, requestInfo, false);

        validateDraftUpdate(config);
        if (PUBLISH.equals(operation)) {
            validateNoPendingSubmission(config);
            config.setStatus(PENDING);
            config.setWorkflowId(workflowService.createWorkflow(config, requestInfo));
        } else {
            config.setStatus(DRAFT);
            config.setWorkflowId(null);
        }

        config.setIsActive(false);
        configRepository.updateDraft(config);
        return config;
    }

    /**
     * Applies an approval, rejection or privileged deployment action to a stored record.
     *
     * @param requestConfig request containing only the target id and tenant
     * @param action workflow or deployment action
     * @param requestInfo authenticated request information
     * @return the updated persisted configuration
     */
    @Override
    public Config updateWorkflowStatus(
            Config requestConfig,
            String action,
            RequestInfo requestInfo) {
        if (requestConfig == null || isBlank(requestConfig.getId()) || isBlank(requestConfig.getTenantId())) {
            throw configError("CONFIG_ID_AND_TENANT_REQUIRED", "Config id and tenantId are mandatory");
        }

        String operation = action == null ? "" : action.trim().toUpperCase(Locale.ROOT);
        Config config = findStoredConfig(requestConfig.getId(), requestConfig.getTenantId());

        if (isPrivilegedAction(operation)) {
            requireConfigAdmin(requestInfo);
            applyActor(config, requestInfo);
            if ("DEACTIVATE".equals(operation)) {
                if (!isFormConfig(config)) {
                    throw configError("CONFIG_ACTION_UNSUPPORTED", "DEACTIVATE is supported only for FORM configs");
                }
                configRepository.setFormActive(config, false);
                config.setIsActive(false);
                return config;
            }

            if ("ACTIVATE".equals(operation) || "DEPLOY".equals(operation)) {
                if (isFormConfig(config)) {
                    configRepository.setFormActive(config, true);
                    config.setIsActive(true);
                } else {
                    configRepository.deployConfig(config);
                    config.setStatus(DEPLOYED);
                    config.setIsActive(true);
                }
                return config;
            }

            if (!APPROVED.equalsIgnoreCase(config.getStatus())) {
                throw configError("CONFIG_STATE_INVALID", "Only an APPROVED configuration can be set as default");
            }
            configRepository.setDefaultConfig(config);
            config.setIsActive(true);
            config.setStatus(DEPLOYED);
            return config;
        }

        if (!"APPROVE".equals(operation) && !"REJECT".equals(operation)) {
            throw configError("CONFIG_ACTION_INVALID", "Unsupported configuration action");
        }
        if (!PENDING.equalsIgnoreCase(config.getStatus())) {
            throw configError("CONFIG_STATE_INVALID", "Only a PENDING configuration can be approved or rejected");
        }

        if ("APPROVE".equals(operation)) {
            if (isFormConfig(config) || (isThemeConfig(config) && configRepository.isFirstConfig(config.getId()))) {
                config.setStatus(DEPLOYED);
                config.setIsActive(true);
            } else {
                config.setStatus(APPROVED);
                config.setIsActive(false);
            }
        } else {
            config.setStatus("REJECTED");
            config.setIsActive(false);
        }

        applyActor(config, requestInfo);
        config.setWorkflowId(workflowService.transitionWorkflow(config, requestInfo, operation));
        configRepository.update(config, operation);
        return config;
    }

    /**
     * Searches configurations while limiting results to the caller's permissions.
     *
     * @param tenantId tenant identifier
     * @param configType configuration type
     * @param environment deployment environment
     * @param themeType optional theme type
     * @param businessService optional workflow scope
     * @param module optional workflow module
     * @param status optional configuration status
     * @param isActive optional active-state filter
     * @param offset zero-based offset
     * @param limit maximum number of results
     * @param requestInfo authenticated request information
     * @return matching configurations
     */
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
            int limit,
            RequestInfo requestInfo) {
        if (isBlank(tenantId) || isBlank(configType)) {
            throw configError("CONFIG_SEARCH_SCOPE_REQUIRED", "tenantId and configType are mandatory");
        }
        if (offset < 0 || limit < 1 || limit > MAX_SEARCH_LIMIT) {
            throw configError(
                    "CONFIG_SEARCH_PAGING_INVALID",
                    "offset must be non-negative and limit must be between 1 and " + MAX_SEARCH_LIMIT);
        }

        String safeStatus = status;
        if (!hasConfigAdminRole(requestInfo)) {
            if (!isBlank(status) && !DEPLOYED.equalsIgnoreCase(status)) {
                throw configError("CONFIG_ADMIN_REQUIRED", "CONFIG_ADMIN role is required to search unpublished configs");
            }
            safeStatus = DEPLOYED;
        }

        return configRepository.search(
                tenantId,
                configType,
                isBlank(environment) ? "PROD" : environment.trim().toUpperCase(Locale.ROOT),
                themeType,
                businessService,
                module,
                safeStatus,
                isActive,
                offset,
                limit);
    }

    private void validateThemeCreation(Config config) {
        if (!isThemeConfig(config)) {
            return;
        }
        if (isBlank(config.getThemeType())) {
            throw configError("THEME_TYPE_REQUIRED", "themeType is mandatory for THEME configs");
        }

        boolean exists = configRepository.existsConfig(
                config.getTenantId(), config.getConfigType(), config.getEnvironment(), config.getThemeType());
        if (!exists) {
            config.setThemeName("System Default");
            return;
        }

        if (isBlank(config.getThemeName())) {
            throw configError("THEME_NAME_REQUIRED", "Theme name is mandatory");
        }
        if ("System Default".equalsIgnoreCase(config.getThemeName())) {
            throw configError("THEME_NAME_RESERVED", "Theme name 'System Default' is reserved");
        }
        if (configRepository.existsConfigName(
                config.getTenantId(),
                config.getConfigType(),
                config.getEnvironment(),
                config.getThemeType(),
                config.getThemeName())) {
            throw configError("THEME_NAME_DUPLICATE", "Theme name already exists");
        }
    }

    private void validateDraftUpdate(Config config) {
        if (isThemeConfig(config) && isBlank(config.getThemeName())) {
            throw configError("THEME_NAME_REQUIRED", "Theme name is mandatory");
        }
    }

    private void validateNoPendingSubmission(Config config) {
        if (configRepository.existsPendingConfig(config)) {
            throw configError("CONFIG_PENDING_EXISTS", "A configuration submission is already pending for this scope");
        }
    }

    private void validateConfigType(Config config) {
        if (config == null) {
            throw configError("CONFIG_REQUIRED", "Config request is mandatory");
        }
        if (isBlank(config.getTenantId())) {
            throw configError("CONFIG_TENANT_REQUIRED", "tenantId is mandatory");
        }
        if (isBlank(config.getConfigType())) {
            throw configError("CONFIG_TYPE_REQUIRED", "configType is mandatory");
        }
    }

    private Config findStoredConfig(String id, String tenantId) {
        if (isBlank(id)) {
            throw configError("CONFIG_ID_REQUIRED", "Config id is mandatory");
        }
        if (isBlank(tenantId)) {
            throw configError("CONFIG_TENANT_REQUIRED", "tenantId is mandatory");
        }
        try {
            UUID.fromString(id);
        } catch (IllegalArgumentException exception) {
            throw configError("CONFIG_ID_INVALID", "Config id must be a UUID");
        }
        Config stored = configRepository.findByIdAndTenantId(id, tenantId);
        if (stored == null) {
            throw configError("CONFIG_NOT_FOUND", "Configuration was not found for the supplied id and tenant");
        }
        return stored;
    }

    private void requireDraft(Config config) {
        if (!DRAFT.equalsIgnoreCase(config.getStatus())) {
            throw configError("CONFIG_STATE_INVALID", "Only a DRAFT configuration can be updated");
        }
    }

    private void requireMatchingScope(Config request, Config stored) {
        if ((!isBlank(request.getConfigType()) && !request.getConfigType().equalsIgnoreCase(stored.getConfigType()))
                || (!isBlank(request.getEnvironment()) && !request.getEnvironment().equalsIgnoreCase(stored.getEnvironment()))
                || (!isBlank(request.getThemeType()) && !request.getThemeType().equalsIgnoreCase(stored.getThemeType()))
                || (!isBlank(request.getBusinessService()) && !request.getBusinessService().equalsIgnoreCase(stored.getBusinessService()))
                || (!isBlank(request.getModule()) && !request.getModule().equalsIgnoreCase(stored.getModule()))) {
            throw configError("CONFIG_SCOPE_MISMATCH", "Configuration scope cannot be changed while updating a draft");
        }
    }

    private String normalizeAction(String action) {
        if (isBlank(action) || PUBLISH.equalsIgnoreCase(action)) {
            return PUBLISH;
        }
        if (DRAFT.equalsIgnoreCase(action)) {
            return DRAFT;
        }
        throw configError("CONFIG_ACTION_INVALID", "Unsupported configuration action");
    }

    private void applyWorkflowDefaults(Config config) {
        String environment = isBlank(config.getEnvironment()) ? "PROD" : config.getEnvironment();
        config.setEnvironment(environment.trim().toUpperCase(Locale.ROOT));
        config.setBusinessService(applicationConfig.getConfigBusinessService());
        config.setModule(applicationConfig.getConfigWorkflowModule());
    }

    private void initializeMetadata(Config config, RequestInfo requestInfo, boolean newRecord) {
        String actor = actorId(requestInfo);
        if (newRecord) {
            if (isBlank(config.getId())) {
                config.setId(UUID.randomUUID().toString());
            }
            if (config.getCreatedTime() == null) {
                config.setCreatedTime(System.currentTimeMillis());
            }
            config.setCreatedBy(actor);
        }
        config.setLastModifiedBy(actor);
        config.setLastModifiedTime(System.currentTimeMillis());
    }

    private void applyActor(Config config, RequestInfo requestInfo) {
        config.setLastModifiedBy(actorId(requestInfo));
        config.setLastModifiedTime(System.currentTimeMillis());
    }

    private String actorId(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            return null;
        }
        return requestInfo.getUserInfo().getUuid();
    }

    private boolean hasConfigAdminRole(RequestInfo requestInfo) {
        return requestInfo != null
                && requestInfo.getUserInfo() != null
                && requestInfo.getUserInfo().getRoles() != null
                && requestInfo.getUserInfo().getRoles().stream()
                .anyMatch(role -> role != null && CONFIG_ADMIN_ROLE.equalsIgnoreCase(role.getCode()));
    }

    private void requireConfigAdmin(RequestInfo requestInfo) {
        if (!hasConfigAdminRole(requestInfo)) {
            throw configError("CONFIG_ADMIN_REQUIRED", "CONFIG_ADMIN role is required for this action");
        }
    }

    private boolean isPrivilegedAction(String action) {
        return "ACTIVATE".equals(action)
                || "DEPLOY".equals(action)
                || "SET_DEFAULT".equals(action)
                || "DEACTIVATE".equals(action);
    }

    private boolean isThemeConfig(Config config) {
        return THEME_CONFIG_TYPE.equalsIgnoreCase(config.getConfigType());
    }

    private boolean isFormConfig(Config config) {
        return FORM_CONFIG_TYPE.equalsIgnoreCase(config.getConfigType());
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private CustomException configError(String code, String message) {
        return new CustomException(code, message);
    }
}
