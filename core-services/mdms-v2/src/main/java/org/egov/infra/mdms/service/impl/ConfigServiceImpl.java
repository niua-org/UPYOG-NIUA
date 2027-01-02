package org.egov.infra.mdms.service.impl;

import static org.egov.infra.mdms.constants.ConfigConstants.*;

import lombok.RequiredArgsConstructor;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigCriteria;
import org.egov.infra.mdms.repository.ConfigRepository;
import org.egov.infra.mdms.constants.ConfigConstants;
import org.egov.infra.mdms.service.ConfigAuthService;
import org.egov.infra.mdms.service.ConfigService;
import org.egov.infra.mdms.service.WorkflowService;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.Arrays;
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
    private final ConfigAuthService configAuthService;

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
        requireDraftOrApproved(stored);
        requireMatchingScope(config, stored);

        config.setTenantId(stored.getTenantId());
        config.setConfigType(stored.getConfigType());
        config.setEnvironment(stored.getEnvironment());
        config.setThemeType(stored.getThemeType());
        config.setThemeName(stored.getThemeName());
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
        validateWorkflowStatusRequest(requestConfig);
        String operation = normalizeWorkflowAction(action);
        Config config = findStoredConfig(requestConfig.getId(), requestConfig.getTenantId());
        if (isPrivilegedAction(operation)) {
            return applyPrivilegedWorkflowAction(config, operation, requestInfo);
        }
        return applyApproveRejectWorkflowAction(config, operation, requestInfo);
    }

    private void validateWorkflowStatusRequest(Config requestConfig) {
        if (requestConfig == null || isBlank(requestConfig.getId()) || isBlank(requestConfig.getTenantId())) {
            throw configError(
                    ConfigConstants.CONFIG_ID_AND_TENANT_REQUIRED,
                    ConfigConstants.CONFIG_ID_AND_TENANT_REQUIRED_MESSAGE);
        }
    }

    private static String normalizeWorkflowAction(String action) {
        return action == null ? "" : action.trim().toUpperCase(Locale.ROOT);
    }

    private Config applyPrivilegedWorkflowAction(Config config, String operation, RequestInfo requestInfo) {
        requireConfigAdmin(requestInfo);
        applyActor(config, requestInfo);
        if (DEACTIVATE.equals(operation)) {
            return deactivateFormConfig(config);
        }
        if (ACTIVATE.equals(operation) || DEPLOY.equals(operation)) {
            return activateOrDeployConfig(config);
        }
        return markDefaultConfig(config);
    }

    private Config deactivateFormConfig(Config config) {
        if (!isFormConfig(config)) {
            throw configError(
                    ConfigConstants.CONFIG_ACTION_INVALID,
                    ConfigConstants.CONFIG_ACTION_UNSUPPORTED_MESSAGE);
        }
        configRepository.setFormActive(config, false);
        config.setIsActive(false);
        return config;
    }

    private Config activateOrDeployConfig(Config config) {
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

    private Config markDefaultConfig(Config config) {
        if (!APPROVED.equalsIgnoreCase(config.getStatus())) {
            throw configError(
                    ConfigConstants.CONFIG_STATE_INVALID,
                    ConfigConstants.CONFIG_APPROVED_REQUIRED_DEFAULT);
        }
        configRepository.setDefaultConfig(config);
        config.setIsActive(true);
        config.setStatus(DEPLOYED);
        return config;
    }

    private Config applyApproveRejectWorkflowAction(Config config, String operation, RequestInfo requestInfo) {
        if (!APPROVE.equals(operation) && !REJECT.equals(operation)) {
            throw configError(
                    ConfigConstants.CONFIG_ACTION_INVALID,
                    ConfigConstants.CONFIG_ACTION_UNSUPPORTED);
        }
        if (!PENDING.equalsIgnoreCase(config.getStatus())) {
            throw configError(
                    ConfigConstants.CONFIG_STATE_INVALID,
                    ConfigConstants.CONFIG_PENDING_REQUIRED_ACTION);
        }
        applyApprovalOutcome(config, operation);
        applyActor(config, requestInfo);
        config.setWorkflowId(workflowService.transitionWorkflow(config, requestInfo, operation));
        configRepository.update(config, operation);
        return config;
    }

    private void applyApprovalOutcome(Config config, String operation) {
        if (REJECT.equals(operation)) {
            config.setStatus(REJECTED);
            config.setIsActive(false);
            return;
        }
        if (isFormConfig(config) || (isThemeConfig(config) && configRepository.isFirstConfig(config.getId()))) {
            config.setStatus(DEPLOYED);
            config.setIsActive(true);
        } else {
            config.setStatus(APPROVED);
            config.setIsActive(false);
        }
    }

    /** {@inheritDoc} */
    @Override
    public List<Config> search(ConfigCriteria criteria, RequestInfo requestInfo) {
        return search(criteria, requestInfo, null);
    }

    /**
     * Searches configurations using the browser origin to authorize unpublished theme previews.
     */
    @Override
    public List<Config> search(ConfigCriteria criteria, RequestInfo requestInfo, String origin) {
        validateSearchScope(criteria);
        SearchPaging paging = resolveSearchPaging(criteria);
        String safeStatus = normalizeStatus(criteria.getStatus());
        String searchId = isBlank(criteria.getId()) ? null : validateSearchId(criteria.getId());
        boolean theme = THEME_CONFIG_TYPE.equalsIgnoreCase(criteria.getConfigType());

        List<Config> themeIdResults = directThemeIdSearch(criteria, paging, theme, searchId, safeStatus);
        if (themeIdResults != null) {
            return themeIdResults;
        }

        SearchAccess access = resolveSearchAccess(criteria, requestInfo, origin, theme, searchId, safeStatus);
        safeStatus = applyNonAdminStatusPolicy(access, safeStatus);

        boolean listableWorkflowStatus = isListableWorkflowStatus(safeStatus);
        if (access.authenticatedPreview() && searchId == null
                && (!listableWorkflowStatus || DRAFT.equals(safeStatus))) {
            String creatorEnvironment = resolveCreatorEnvironment(criteria.getEnvironment(), safeStatus);
            return configRepository.search(repositoryCriteria(
                    criteria, paging, null, creatorEnvironment, safeStatus, access.actorId()));
        }
        String searchEnvironment = resolveSearchEnvironment(criteria.getEnvironment(), searchId, listableWorkflowStatus);
        return configRepository.search(repositoryCriteria(
                criteria, paging, searchId, searchEnvironment, safeStatus, null));
    }

    private void validateSearchScope(ConfigCriteria criteria) {
        if (criteria == null || isBlank(criteria.getTenantId()) || isBlank(criteria.getConfigType())) {
            throw configError(
                    ConfigConstants.CONFIG_SEARCH_SCOPE_REQUIRED,
                    ConfigConstants.CONFIG_SEARCH_SCOPE_REQUIRED_MESSAGE);
        }
    }

    private SearchPaging resolveSearchPaging(ConfigCriteria criteria) {
        int offset = criteria.getOffset() == null ? 0 : criteria.getOffset();
        int limit = criteria.getLimit() == null ? MAX_SEARCH_LIMIT : criteria.getLimit();
        if (offset < 0 || limit < 1 || limit > MAX_SEARCH_LIMIT) {
            throw configError(
                    ConfigConstants.CONFIG_SEARCH_PAGING_INVALID,
                    "offset must be non-negative and limit must be between 1 and " + MAX_SEARCH_LIMIT);
        }
        return new SearchPaging(offset, limit);
    }

    private static String normalizeStatus(String status) {
        return blank(status) ? null : status.trim().toUpperCase(Locale.ROOT);
    }

    private List<Config> directThemeIdSearch(
            ConfigCriteria criteria,
            SearchPaging paging,
            boolean theme,
            String searchId,
            String safeStatus) {
        if (!theme || searchId == null) {
            return null;
        }
        String resolvedStatus = safeStatus;
        if (resolvedStatus == null) {
            Config existing = configRepository.findByIdAndTenantId(searchId, criteria.getTenantId());
            if (existing != null && existing.getStatus() != null) {
                resolvedStatus = existing.getStatus().trim().toUpperCase(Locale.ROOT);
            }
        }
        String searchEnvironment = isBlank(criteria.getEnvironment())
                ? null
                : criteria.getEnvironment().trim().toUpperCase(Locale.ROOT);
        return configRepository.search(repositoryCriteria(
                criteria, paging, searchId, searchEnvironment, resolvedStatus, null));
    }

    private SearchAccess resolveSearchAccess(
            ConfigCriteria criteria,
            RequestInfo requestInfo,
            String origin,
            boolean theme,
            String searchId,
            String safeStatus) {
        boolean previewStatus = DRAFT.equals(safeStatus) || PENDING.equals(safeStatus);
        boolean preview = theme && previewStatus && !Boolean.TRUE.equals(criteria.getIsActive());
        boolean themeSelection = theme && searchId == null && safeStatus == null && !Boolean.TRUE.equals(criteria.getIsActive());
        boolean unpublished = preview || APPROVED.equals(safeStatus) || themeSelection;
        boolean verifyLogin = theme && (unpublished || (searchId == null && safeStatus == null
                && !Boolean.TRUE.equals(criteria.getIsActive())));
        User verifiedUser = verifyLogin && requestInfo != null && !isBlank(requestInfo.getAuthToken())
                ? configAuthService.authenticate(requestInfo.getAuthToken())
                : null;
        boolean admin = theme
                ? verifiedUser != null && hasConfigAdminRole(verifiedUser)
                : hasConfigAdminRole(requestInfo);
        boolean themeAdmin = theme && verifiedUser != null && hasThemeAdminRole(verifiedUser);
        boolean allowedOrigin = preview && isPreviewOriginAllowed(origin);
        String actorId = verifiedUser == null ? null : verifiedUser.getUuid();
        boolean authenticatedPreview = preview && !admin && !isBlank(actorId)
                && (allowedOrigin || isBlank(origin));
        return new SearchAccess(admin, themeAdmin, themeSelection, verifiedUser, authenticatedPreview, actorId);
    }

    private String applyNonAdminStatusPolicy(SearchAccess access, String safeStatus) {
        if (access.admin()) {
            return safeStatus;
        }
        if (access.themeSelection() && access.themeAdmin()) {
            return APPROVED;
        }
        if (safeStatus != null && !DEPLOYED.equals(safeStatus) && !access.authenticatedPreview()) {
            if (access.verifiedUser() == null) {
                throw configError(ConfigConstants.CONFIG_AUTH_REQUIRED, ConfigConstants.CONFIG_AUTH_REQUIRED_MESSAGE);
            }
            throw configError(
                    ConfigConstants.CONFIG_ADMIN_REQUIRED,
                    "CONFIG_ADMIN role is required to search unpublished configs");
        }
        if (!access.authenticatedPreview()) {
            return DEPLOYED;
        }
        return safeStatus;
    }

    private static boolean isListableWorkflowStatus(String safeStatus) {
        return DRAFT.equals(safeStatus) || PENDING.equals(safeStatus) || APPROVED.equals(safeStatus);
    }

    private static String resolveCreatorEnvironment(String environment, String safeStatus) {
        if (!blank(environment)) {
            return environment.trim().toUpperCase(Locale.ROOT);
        }
        if (DRAFT.equals(safeStatus)) {
            return null;
        }
        return DEFAULT_ENVIRONMENT;
    }

    private static String resolveSearchEnvironment(String environment, String searchId, boolean listableWorkflowStatus) {
        if (!blank(environment)) {
            return environment.trim().toUpperCase(Locale.ROOT);
        }
        if (searchId == null && !listableWorkflowStatus) {
            return DEFAULT_ENVIRONMENT;
        }
        return null;
    }

    private static ConfigCriteria repositoryCriteria(
            ConfigCriteria scope,
            SearchPaging paging,
            String id,
            String environment,
            String status,
            String creator) {
        return ConfigCriteria.builder()
                .id(id)
                .tenantId(scope.getTenantId())
                .configType(scope.getConfigType())
                .environment(environment)
                .themeType(scope.getThemeType())
                .businessService(scope.getBusinessService())
                .module(scope.getModule())
                .status(status)
                .isActive(scope.getIsActive())
                .offset(paging.offset())
                .limit(paging.limit())
                .creator(creator)
                .build();
    }

    private record SearchPaging(int offset, int limit) {}

    private record SearchAccess(
            boolean admin,
            boolean themeAdmin,
            boolean themeSelection,
            User verifiedUser,
            boolean authenticatedPreview,
            String actorId) {}

    /**
     * Validates an optional search ID without accepting shortened or non-UUID forms.
     *
     * @param id supplied identifier
     * @return trimmed identifier in its original case
     */
    private String validateSearchId(String id) {
        try {
            String normalized = id.trim();
            if (UUID.fromString(normalized).toString().equalsIgnoreCase(normalized)) {
                return normalized;
            }
        } catch (IllegalArgumentException ignored) {
            // Report invalid identifiers consistently with other config operations.
        }
        throw configError(ConfigConstants.CONFIG_ID_INVALID, ConfigConstants.CONFIG_ID_INVALID_MESSAGE);
    }

    /**
     * Checks an Origin or Referer against configured HTTP(S) origins. Loopback entries
     * without a port allow any port; other entries must match scheme, host and effective port.
     *
     * @param origin request header value
     * @return whether the origin is allowed
     */
    private boolean isPreviewOriginAllowed(String origin) {
        if (isBlank(origin) || applicationConfig.getThemePreviewAllowedOrigins() == null) {
            return false;
        }
        try {
            URI source = URI.create(origin.trim());
            if (source.getHost() == null || source.getUserInfo() != null
                    || !isHttpOrigin(source) || source.getPort() > 65535) {
                return false;
            }
            return Arrays.stream(applicationConfig.getThemePreviewAllowedOrigins().split(","))
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .anyMatch(value -> {
                        URI allowed = URI.create(value);
                        if (allowed.getHost() == null || allowed.getUserInfo() != null || !isHttpOrigin(allowed)
                                || allowed.getPort() > 65535
                                || (allowed.getRawPath() != null && !allowed.getRawPath().isEmpty()
                                    && !"/".equals(allowed.getRawPath()))
                                || allowed.getRawQuery() != null || allowed.getRawFragment() != null) {
                            return false;
                        }
                        if (isLoopbackHost(allowed.getHost()) && allowed.getPort() == -1) {
                            return isLoopbackHost(source.getHost());
                        }
                        return source.getScheme().equalsIgnoreCase(allowed.getScheme())
                                && source.getHost().equalsIgnoreCase(allowed.getHost())
                                && effectivePort(source) == effectivePort(allowed);
                    });
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    /**
     * Checks whether the URI uses an HTTP(S) scheme.
     *
     * @param uri origin to inspect
     * @return whether the scheme is HTTP or HTTPS
     */
    private boolean isHttpOrigin(URI uri) {
        return "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
    }

    /**
     * Uses the HTTP(S) default port when the origin omits an explicit port.
     *
     * @param uri origin to inspect
     * @return explicit port or the default for the scheme
     */
    private int effectivePort(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        int defaultPort = switch (scheme) {
            case "https" -> 443;
            case "http" -> 80;
            default -> throw new IllegalArgumentException("Unsupported scheme: " + uri.getScheme());
        };
        return uri.getPort() != -1 ? uri.getPort() : defaultPort;
    }

    /**
     * Recognizes the two supported loopback host spellings.
     *
     * @param host origin host
     * @return whether the host is localhost or its IPv4 loopback alias
     */
    private boolean isLoopbackHost(String host) {
        return LOOPBACK_HOST.equalsIgnoreCase(host) || IPV4_LOOPBACK_HOST.equals(host);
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
    private void requireDraftOrApproved(Config config) {
        if (!DRAFT.equalsIgnoreCase(config.getStatus()) && !APPROVED.equalsIgnoreCase(config.getStatus())) {
            throw configError(
                    ConfigConstants.CONFIG_STATE_INVALID,
                    ConfigConstants.CONFIG_DRAFT_REQUIRED);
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
        return requestInfo != null && hasConfigAdminRole(requestInfo.getUserInfo());
    }

    private boolean hasConfigAdminRole(User user) {
        return user != null && user.getRoles() != null && user.getRoles().stream()
                .anyMatch(role -> role != null && CONFIG_ADMIN_ROLE.equalsIgnoreCase(role.getCode()));
    }

    private boolean hasThemeAdminRole(User user) {
        return user != null && user.getRoles() != null && user.getRoles().stream()
                .anyMatch(role -> role != null && THEME_ADMIN_ROLE.equalsIgnoreCase(role.getCode()));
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
        return blank(value);
    }

    private static boolean blank(String value) {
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
