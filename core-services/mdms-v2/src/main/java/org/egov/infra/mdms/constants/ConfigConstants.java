package org.egov.infra.mdms.constants;

/**
 * Defines configuration types, workflow values, roles, error codes and messages.
 */
public final class ConfigConstants {

    /** Prevents instantiation of this utility constants class. */
    private ConfigConstants() {
    }

    /** Theme configuration type. */
    public static final String THEME_CONFIG_TYPE = "THEME";
    /** Form configuration type. */
    public static final String FORM_CONFIG_TYPE = "FORM";
    /** Default deployment environment. */
    public static final String DEFAULT_ENVIRONMENT = "PROD";
    /** Draft workflow status. */
    public static final String DRAFT = "DRAFT";
    /** Pending approval status. */
    public static final String PENDING = "PENDING";
    /** Approved configuration status. */
    public static final String APPROVED = "APPROVED";
    /** Rejected configuration status. */
    public static final String REJECTED = "REJECTED";
    /** Deployed or active configuration status. */
    public static final String DEPLOYED = "DEPLOYED";
    /** Default configuration status. */
    public static final String DEFAULT = "DEFAULT";
    /** Creates or publishes a configuration. */
    public static final String PUBLISH = "PUBLISH";
    /** Approves a pending configuration. */
    public static final String APPROVE = "APPROVE";
    /** Rejects a pending configuration. */
    public static final String REJECT = "REJECT";
    /** Activates a configuration. */
    public static final String ACTIVATE = "ACTIVATE";
    /** Deactivates a configuration. */
    public static final String DEACTIVATE = "DEACTIVATE";
    /** Deploys an approved configuration. */
    public static final String DEPLOY = "DEPLOY";
    /** Sets an approved configuration as default. */
    public static final String SET_DEFAULT = "SET_DEFAULT";
    /** Role required to approve or reject configurations. */
    public static final String CONFIG_ADMIN_ROLE = "CONFIG_ADMIN";
    /** Role required to browse and select approved themes. */
    public static final String THEME_ADMIN_ROLE = "THEME_ADMIN";
    /** Maximum number of configurations returned by one search. */
    public static final int MAX_SEARCH_LIMIT = 500;
    /** Default zero-based offset for configuration search. */
    public static final int DEFAULT_SEARCH_OFFSET = 0;
    /** Default page size for configuration search. */
    public static final int DEFAULT_SEARCH_LIMIT = 100;
    /** Localhost spelling accepted for preview origins. */
    public static final String LOOPBACK_HOST = "localhost";
    /** IPv4 loopback spelling accepted for preview origins. */
    public static final String IPV4_LOOPBACK_HOST = "127.0.0.1";

    /** Error code for invalid configuration state transitions. */
    public static final String CONFIG_STATE_INVALID = "CONFIG_STATE_INVALID";
    /** Error code for configuration deployment failures. */
    public static final String CONFIG_DEPLOYMENT_FAILED = "CONFIG_DEPLOYMENT_FAILED";
    /** Error code for unsupported configuration actions. */
    public static final String CONFIG_ACTION_INVALID = "CONFIG_ACTION_INVALID";
    /** Error code when a configuration is not found. */
    public static final String CONFIG_NOT_FOUND = "CONFIG_NOT_FOUND";

    /** Message used when a configuration is no longer pending. */
    public static final String CONFIG_NO_LONGER_PENDING = "Configuration is no longer PENDING";
    /** Message requiring an approved configuration before it can be default. */
    public static final String CONFIG_APPROVED_REQUIRED_DEFAULT =
            "Only an APPROVED configuration can be set as default";
    /** Message used when setting the default configuration fails. */
    public static final String CONFIG_DEPLOYMENT_DEFAULT_FAILED =
            "Configuration could not be set as default";
    /** Message used when a form is not in deployed state. */
    public static final String CONFIG_FORM_NOT_DEPLOYED =
            "FORM must be DEPLOYED before it can be activated or deactivated";
    /** Message requiring an approved configuration before deployment. */
    public static final String CONFIG_APPROVED_REQUIRED_DEPLOY =
            "Only an APPROVED configuration can be deployed";
    /** Message used when generic configuration deployment fails. */
    public static final String CONFIG_DEPLOYMENT_FAILED_MESSAGE =
            "Configuration deployment failed";
    /** Message used for unsupported configuration actions. */
    public static final String CONFIG_ACTION_UNSUPPORTED =
            "Unsupported configuration action";
    /** Message requiring pending status for approval or rejection. */
    public static final String CONFIG_PENDING_REQUIRED_ACTION =
            "Only a PENDING configuration can be approved or rejected";
    /** Message used when an id and tenant do not identify a configuration. */
    public static final String CONFIG_NOT_FOUND_MESSAGE =
            "Configuration was not found for the supplied id and tenant";
    /** Message requiring draft or approved status before updating. */
    public static final String CONFIG_DRAFT_REQUIRED =
            "Only a DRAFT or APPROVED configuration can be updated";
    public static final String CONFIG_ID_REQUIRED = "CONFIG_ID_REQUIRED";
    public static final String CONFIG_ID_REQUIRED_MESSAGE = "Config id is mandatory";
    public static final String CONFIG_ID_AND_TENANT_REQUIRED = "CONFIG_ID_AND_TENANT_REQUIRED";
    public static final String CONFIG_ID_AND_TENANT_REQUIRED_MESSAGE =
            "Config id and tenantId are mandatory";
    public static final String CONFIG_ACTION_UNSUPPORTED_MESSAGE =
            "DEACTIVATE is supported only for FORM configs";
    public static final String CONFIG_SEARCH_CRITERIA_REQUIRED =
            "CONFIG_SEARCH_CRITERIA_REQUIRED";
    public static final String CONFIG_SEARCH_CRITERIA_REQUIRED_MESSAGE =
            "Config search criteria are mandatory";
    public static final String CONFIG_SEARCH_SCOPE_REQUIRED =
            "CONFIG_SEARCH_SCOPE_REQUIRED";
    public static final String CONFIG_SEARCH_SCOPE_REQUIRED_MESSAGE =
            "tenantId and configType are mandatory";
    public static final String CONFIG_SEARCH_PAGING_INVALID =
            "CONFIG_SEARCH_PAGING_INVALID";
    public static final String CONFIG_ADMIN_REQUIRED = "CONFIG_ADMIN_REQUIRED";
    public static final String CONFIG_AUTH_REQUIRED = "CONFIG_AUTH_REQUIRED";
    public static final String CONFIG_AUTH_REQUIRED_MESSAGE = "A valid login is required to search unpublished configs";
    public static final String CONFIG_AUTH_UNAVAILABLE = "CONFIG_AUTH_UNAVAILABLE";
    public static final String CONFIG_AUTH_UNAVAILABLE_MESSAGE = "Could not verify login; egov-user is unavailable";
    public static final String CONFIG_TENANT_REQUIRED = "CONFIG_TENANT_REQUIRED";
    public static final String CONFIG_TENANT_REQUIRED_MESSAGE = "tenantId is mandatory";
    public static final String CONFIG_TYPE_REQUIRED = "CONFIG_TYPE_REQUIRED";
    public static final String CONFIG_TYPE_REQUIRED_MESSAGE = "configType is mandatory";
    /** Error used when a search ID is not a UUID. */
    public static final String CONFIG_ID_INVALID = "CONFIG_ID_INVALID";
    public static final String CONFIG_ID_INVALID_MESSAGE = "Config id must be a UUID";
    /** Error used when a non-admin requests an unpublished theme from a disallowed origin. */
    public static final String THEME_PREVIEW_ORIGIN_INVALID = "THEME_PREVIEW_ORIGIN_INVALID";
    public static final String THEME_PREVIEW_ORIGIN_INVALID_MESSAGE =
            "Theme preview is not allowed from this origin";
    public static final String CONFIG_SCOPE_MISMATCH = "CONFIG_SCOPE_MISMATCH";
    public static final String CONFIG_SCOPE_MISMATCH_MESSAGE =
            "Configuration scope cannot be changed while updating a draft";
    public static final String THEME_TYPE_REQUIRED = "THEME_TYPE_REQUIRED";
    public static final String THEME_TYPE_REQUIRED_MESSAGE =
            "themeType is mandatory for THEME configs";
    public static final String THEME_NAME_REQUIRED = "THEME_NAME_REQUIRED";
    public static final String THEME_NAME_REQUIRED_MESSAGE = "Theme name is mandatory";
    public static final String THEME_NAME_RESERVED = "THEME_NAME_RESERVED";
    public static final String THEME_NAME_RESERVED_MESSAGE =
            "Theme name 'System Default' is reserved";
    public static final String THEME_NAME_DUPLICATE = "THEME_NAME_DUPLICATE";
    public static final String THEME_NAME_DUPLICATE_MESSAGE = "Theme name already exists";
    public static final String CONFIG_PENDING_EXISTS = "CONFIG_PENDING_EXISTS";
    public static final String CONFIG_PENDING_EXISTS_MESSAGE =
            "A configuration submission is already pending for this scope";
    public static final String CONFIG_REQUIRED = "CONFIG_REQUIRED";
    public static final String CONFIG_REQUIRED_MESSAGE = "Config request is mandatory";
    public static final String CONFIG_WORKFLOW_SERVICE_INVALID =
            "CONFIG_WORKFLOW_SERVICE_INVALID";
    public static final String CONFIG_WORKFLOW_SERVICE_INVALID_MESSAGE =
            "The workflow business service is not allowed for this configuration";
    public static final String CONFIG_WORKFLOW_ERROR = "CONFIG_WORKFLOW_ERROR";
    public static final String CONFIG_WORKFLOW_ERROR_MESSAGE =
            "Unable to process the configuration workflow action";
    public static final String CONFIG_WORKFLOW_RESPONSE_INVALID =
            "CONFIG_WORKFLOW_RESPONSE_INVALID";
    public static final String CONFIG_WORKFLOW_RESPONSE_INVALID_MESSAGE =
            "Workflow service did not return a workflow identifier";
    public static final String CONFIG_JSON_INVALID = "CONFIG_JSON_INVALID";
    public static final String CONFIG_JSON_INVALID_MESSAGE =
            "Unable to parse configuration data";
}
