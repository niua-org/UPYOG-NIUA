package org.egov.infra.mdms.service.impl;

import static org.egov.infra.mdms.constants.ConfigConstants.*;

import lombok.RequiredArgsConstructor;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigCriteria;
import org.egov.infra.mdms.repository.ConfigRepository;
import org.egov.infra.mdms.constants.ConfigConstants;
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
                throw configError(
                        ConfigConstants.CONFIG_ID_REQUIRED,
                        "Config id is mandatory when updating a draft");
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
            throw configError(
                    ConfigConstants.CONFIG_ID_AND_TENANT_REQUIRED,
                    ConfigConstants.CONFIG_ID_AND_TENANT_REQUIRED_MESSAGE);
        }

        String operation = action == null ? "" : action.trim().toUpperCase(Locale.ROOT);
        Config config = findStoredConfig(requestConfig.getId(), requestConfig.getTenantId());

        if (isPrivilegedAction(operation)) {
            return applyPrivilegedWorkflowAction(config, operation, requestInfo);
        }

        return applyStandardWorkflowAction(config, operation, requestInfo);
    }

    private Config applyPrivilegedWorkflowAction(Config config, String operation, RequestInfo requestInfo) {
        requireConfigAdmin(requestInfo);
        applyActor(config, requestInfo);
        if (DEACTIVATE.equals(operation)) {
            return deactivateFormConfiguration(config);
        }
        if (ACTIVATE.equals(operation) || DEPLOY.equals(operation)) {
            return activateOrDeployConfiguration(config);
        }
        return markConfigurationAsDefault(config);
    }

    private Config deactivateFormConfiguration(Config config) {
        if (!isFormConfig(config)) {
            throw configError(
                    ConfigConstants.CONFIG_ACTION_INVALID,
                    ConfigConstants.CONFIG_ACTION_UNSUPPORTED_MESSAGE);
        }
        configRepository.setFormActive(config, false);
        config.setIsActive(false);
        return config;
    }

    private Config activateOrDeployConfiguration(Config config) {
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

    private Config markConfigurationAsDefault(Config config) {
        if (!APPROVED.equalsIgnoreCase(config.getStatus())) {
            throw stateInvalidError(ConfigConstants.CONFIG_APPROVED_REQUIRED_DEFAULT);
        }
        configRepository.setDefaultConfig(config);
        config.setIsActive(true);
        config.setStatus(DEPLOYED);
        return config;
    }

    private Config applyStandardWorkflowAction(Config config, String operation, RequestInfo requestInfo) {
        if (!APPROVE.equals(operation) && !REJECT.equals(operation)) {
            throw configError(
                    ConfigConstants.CONFIG_ACTION_INVALID,
                    ConfigConstants.CONFIG_ACTION_UNSUPPORTED);
        }
        if (!PENDING.equalsIgnoreCase(config.getStatus())) {
            throw stateInvalidError(ConfigConstants.CONFIG_PENDING_REQUIRED_ACTION);
        }

        if (APPROVE.equals(operation)) {
            applyApprovalOutcome(config);
        } else {
            config.setStatus(REJECTED);
            config.setIsActive(false);
        }

        applyActor(config, requestInfo);
        config.setWorkflowId(workflowService.transitionWorkflow(config, requestInfo, operation));
        configRepository.update(config, operation);
        return config;
    }

    private void applyApprovalOutcome(Config config) {
        if (isFormConfig(config) || (isThemeConfig(config) && configRepository.isFirstConfig(config.getId()))) {
            config.setStatus(DEPLOYED);
            config.setIsActive(true);
        } else {
            config.setStatus(APPROVED);
            config.setIsActive(false);
        }
    }

    private CustomException stateInvalidError(String message) {
        return configError(ConfigConstants.CONFIG_STATE_INVALID, message);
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
    public List<Config> search(ConfigCriteria criteria, RequestInfo requestInfo) {
        if (criteria == null || isBlank(criteria.getTenantId()) || isBlank(criteria.getConfigType())) {
            throw configError(
                    ConfigConstants.CONFIG_SEARCH_SCOPE_REQUIRED,
                    ConfigConstants.CONFIG_SEARCH_SCOPE_REQUIRED_MESSAGE);
        }
        int offset = criteria.getOffset() == null ? 0 : criteria.getOffset();
        int limit = criteria.getLimit() == null ? MAX_SEARCH_LIMIT : criteria.getLimit();
        if (offset < 0 || limit < 1 || limit > MAX_SEARCH_LIMIT) {
            throw configError(
                    ConfigConstants.CONFIG_SEARCH_PAGING_INVALID,
                    "offset must be non-negative and limit must be between 1 and " + MAX_SEARCH_LIMIT);
        }

        String safeStatus = criteria.getStatus();
        if (!hasConfigAdminRole(requestInfo)) {
            if (!isBlank(criteria.getStatus()) && !DEPLOYED.equalsIgnoreCase(criteria.getStatus())) {
                throw configError(
                        ConfigConstants.CONFIG_ADMIN_REQUIRED,
                        "CONFIG_ADMIN role is required to search unpublished configs");
            }
            safeStatus = DEPLOYED;
        }

        ConfigCriteria queryCriteria = ConfigCriteria.builder()
                .tenantId(criteria.getTenantId())
                .configType(criteria.getConfigType())
                .environment(isBlank(criteria.getEnvironment())
                        ? DEFAULT_ENVIRONMENT
                        : criteria.getEnvironment().trim().toUpperCase(Locale.ROOT))
                .themeType(criteria.getThemeType())
                .businessService(criteria.getBusinessService())
                .module(criteria.getModule())
                .status(safeStatus)
                .isActive(criteria.getIsActive())
                .offset(offset)
                .limit(limit)
                .build();

        return configRepository.search(queryCriteria);
    }

    /**
     * Validates theme metadata and uniqueness during configuration creation.
     *
     * @param config configuration to validate
     */
    private void validateThemeCreation(Config config) {
        if (!isThemeConfig(config)) {
            return;
        }
        if (isBlank(config.getThemeType())) {
            throw configError(
                    ConfigConstants.THEME_TYPE_REQUIRED,
                    ConfigConstants.THEME_TYPE_REQUIRED_MESSAGE);
        }

        boolean exists = configRepository.existsConfig(
                config.getTenantId(), config.getConfigType(), config.getEnvironment(), config.getThemeType());
        if (!exists) {
            config.setThemeName("System Default");
            return;
        }

        if (isBlank(config.getThemeName())) {
            throw configError(
                    ConfigConstants.THEME_NAME_REQUIRED,
                    ConfigConstants.THEME_NAME_REQUIRED_MESSAGE);
        }
        if ("System Default".equalsIgnoreCase(config.getThemeName())) {
            throw configError(
                    ConfigConstants.THEME_NAME_RESERVED,
                    ConfigConstants.THEME_NAME_RESERVED_MESSAGE);
        }
        if (configRepository.existsConfigName(
                config.getTenantId(),
                config.getConfigType(),
                config.getEnvironment(),
                config.getThemeType(),
                config.getThemeName())) {
            throw configError(
                    ConfigConstants.THEME_NAME_DUPLICATE,
                    ConfigConstants.THEME_NAME_DUPLICATE_MESSAGE);
        }
    }

    /**
     * Validates fields required before updating a draft.
     *
     * @param config draft configuration
     */
    private void validateDraftUpdate(Config config) {
        if (isThemeConfig(config) && isBlank(config.getThemeName())) {
            throw configError(
                    ConfigConstants.THEME_NAME_REQUIRED,
                    ConfigConstants.THEME_NAME_REQUIRED_MESSAGE);
        }
    }

    /**
     * Rejects a submission when another pending configuration exists in the same scope.
     *
     * @param config configuration submission
     */
    private void validateNoPendingSubmission(Config config) {
        if (configRepository.existsPendingConfig(config)) {
            throw configError(
                    ConfigConstants.CONFIG_PENDING_EXISTS,
                    ConfigConstants.CONFIG_PENDING_EXISTS_MESSAGE);
        }
    }

    /**
     * Validates mandatory tenant and configuration type fields.
     *
     * @param config configuration request
     */
    private void validateConfigType(Config config) {
        if (config == null) {
            throw configError(
                    ConfigConstants.CONFIG_REQUIRED,
                    ConfigConstants.CONFIG_REQUIRED_MESSAGE);
        }
        if (isBlank(config.getTenantId())) {
            throw configError(
                    ConfigConstants.CONFIG_TENANT_REQUIRED,
                    ConfigConstants.CONFIG_TENANT_REQUIRED_MESSAGE);
        }
        if (isBlank(config.getConfigType())) {
            throw configError(
                    ConfigConstants.CONFIG_TYPE_REQUIRED,
                    ConfigConstants.CONFIG_TYPE_REQUIRED_MESSAGE);
        }
    }

    /**
     * Finds a stored configuration using its id and tenant scope.
     *
     * @param id configuration id
     * @param tenantId tenant identifier
     * @return stored configuration
     */
    private Config findStoredConfig(String id, String tenantId) {
        if (isBlank(id)) {
            throw configError(
                    ConfigConstants.CONFIG_ID_REQUIRED,
                    ConfigConstants.CONFIG_ID_REQUIRED_MESSAGE);
        }
        if (isBlank(tenantId)) {
            throw configError(
                    ConfigConstants.CONFIG_TENANT_REQUIRED,
                    ConfigConstants.CONFIG_TENANT_REQUIRED_MESSAGE);
        }
        try {
            UUID.fromString(id);
        } catch (IllegalArgumentException exception) {
            throw configError(
                    ConfigConstants.CONFIG_ID_INVALID,
                    ConfigConstants.CONFIG_ID_INVALID_MESSAGE);
        }
        Config stored = configRepository.findByIdAndTenantId(id, tenantId);
        if (stored == null) {
            throw configError(
                    ConfigConstants.CONFIG_NOT_FOUND,
                    ConfigConstants.CONFIG_NOT_FOUND_MESSAGE);
        }
        return stored;
    }

    /**
     * Ensures that a configuration is still in draft state.
     *
     * @param config stored configuration
     */
    private void requireDraft(Config config) {
        if (!DRAFT.equalsIgnoreCase(config.getStatus())) {
            throw stateInvalidError(ConfigConstants.CONFIG_DRAFT_REQUIRED);
        }
    }

    /**
     * Ensures draft updates cannot change persisted scope fields.
     *
     * @param request update request
     * @param stored persisted configuration
     */
    private void requireMatchingScope(Config request, Config stored) {
        if ((!isBlank(request.getConfigType()) && !request.getConfigType().equalsIgnoreCase(stored.getConfigType()))
                || (!isBlank(request.getEnvironment()) && !request.getEnvironment().equalsIgnoreCase(stored.getEnvironment()))
                || (!isBlank(request.getThemeType()) && !request.getThemeType().equalsIgnoreCase(stored.getThemeType()))
                || (!isBlank(request.getBusinessService()) && !request.getBusinessService().equalsIgnoreCase(stored.getBusinessService()))
                || (!isBlank(request.getModule()) && !request.getModule().equalsIgnoreCase(stored.getModule()))) {
            throw configError(
                    ConfigConstants.CONFIG_SCOPE_MISMATCH,
                    ConfigConstants.CONFIG_SCOPE_MISMATCH_MESSAGE);
        }
    }

    /**
     * Normalizes create/update actions to PUBLISH or DRAFT.
     *
     * @param action requested action
     * @return normalized action
     */
    private String normalizeAction(String action) {
        if (isBlank(action) || PUBLISH.equalsIgnoreCase(action)) {
            return PUBLISH;
        }
        if (DRAFT.equalsIgnoreCase(action)) {
            return DRAFT;
        }
        throw configError(
                ConfigConstants.CONFIG_ACTION_INVALID,
                ConfigConstants.CONFIG_ACTION_UNSUPPORTED);
    }

    /**
     * Applies the default environment and workflow routing values.
     *
     * @param config configuration to update
     */
    private void applyWorkflowDefaults(Config config) {
        String environment = isBlank(config.getEnvironment())
                ? DEFAULT_ENVIRONMENT : config.getEnvironment();
        config.setEnvironment(environment.trim().toUpperCase(Locale.ROOT));
        config.setBusinessService(applicationConfig.getConfigBusinessService());
        config.setModule(applicationConfig.getConfigWorkflowModule());
    }

    /**
     * Initializes audit and creation metadata for a configuration.
     *
     * @param config configuration to update
     * @param requestInfo authenticated request information
     * @param newRecord whether the configuration is newly created
     */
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

    /**
     * Applies the authenticated actor's audit metadata to a configuration.
     *
     * @param config configuration to update
     * @param requestInfo authenticated request information
     */
    private void applyActor(Config config, RequestInfo requestInfo) {
        config.setLastModifiedBy(actorId(requestInfo));
        config.setLastModifiedTime(System.currentTimeMillis());
    }

    /**
     * Extracts the actor UUID from request information.
     *
     * @param requestInfo authenticated request information
     * @return actor UUID, or null when unavailable
     */
    private String actorId(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            return null;
        }
        return requestInfo.getUserInfo().getUuid();
    }

    /**
     * Checks whether the requester has the CONFIG_ADMIN role.
     *
     * @param requestInfo authenticated request information
     * @return true when CONFIG_ADMIN is present
     */
    private boolean hasConfigAdminRole(RequestInfo requestInfo) {
        return requestInfo != null
                && requestInfo.getUserInfo() != null
                && requestInfo.getUserInfo().getRoles() != null
                && requestInfo.getUserInfo().getRoles().stream()
                .anyMatch(role -> role != null && CONFIG_ADMIN_ROLE.equalsIgnoreCase(role.getCode()));
    }

    /**
     * Requires the CONFIG_ADMIN role for a workflow action.
     *
     * @param requestInfo authenticated request information
     */
    private void requireConfigAdmin(RequestInfo requestInfo) {
        if (!hasConfigAdminRole(requestInfo)) {
            throw configError(
                    ConfigConstants.CONFIG_ADMIN_REQUIRED,
                    "CONFIG_ADMIN role is required for this action");
        }
    }

    /**
     * Checks whether an action requires privileged MDMS access.
     *
     * @param action normalized workflow action
     * @return true for privileged deployment actions
     */
    private boolean isPrivilegedAction(String action) {
        return ACTIVATE.equals(action)
                || DEPLOY.equals(action)
                || SET_DEFAULT.equals(action)
                || DEACTIVATE.equals(action);
    }

    /**
     * Checks whether a configuration is a theme configuration.
     *
     * @param config configuration to inspect
     * @return true for THEME configuration type
     */
    private boolean isThemeConfig(Config config) {
        return THEME_CONFIG_TYPE.equalsIgnoreCase(config.getConfigType());
    }

    /**
     * Checks whether a configuration is a form configuration.
     *
     * @param config configuration to inspect
     * @return true for FORM configuration type
     */
    private boolean isFormConfig(Config config) {
        return FORM_CONFIG_TYPE.equalsIgnoreCase(config.getConfigType());
    }

    /**
     * Checks whether a string is null or blank.
     *
     * @param value value to inspect
     * @return true when the value is null or blank
     */
    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * Creates a configuration-specific custom exception.
     *
     * @param code error code
     * @param message error message
     * @return custom exception
     */
    private CustomException configError(String code, String message) {
        return new CustomException(code, message);
    }
}
