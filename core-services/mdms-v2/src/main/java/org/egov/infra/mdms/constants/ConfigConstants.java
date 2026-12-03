package org.egov.infra.mdms.constants;

public final class ConfigConstants {

    private ConfigConstants() {
    }

    public static final String THEME_CONFIG_TYPE = "THEME";
    public static final String FORM_CONFIG_TYPE = "FORM";
    public static final String DEFAULT_ENVIRONMENT = "PROD";
    public static final String DRAFT = "DRAFT";
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String DEPLOYED = "DEPLOYED";
    public static final String DEFAULT = "DEFAULT";
    public static final String PUBLISH = "PUBLISH";
    public static final String ACTIVATE = "ACTIVATE";
    public static final String DEACTIVATE = "DEACTIVATE";
    public static final String DEPLOY = "DEPLOY";
    public static final String SET_DEFAULT = "SET_DEFAULT";
    public static final String CONFIG_ADMIN_ROLE = "CONFIG_ADMIN";
    public static final int MAX_SEARCH_LIMIT = 500;

    public static final String CONFIG_STATE_INVALID = "CONFIG_STATE_INVALID";
    public static final String CONFIG_DEPLOYMENT_FAILED = "CONFIG_DEPLOYMENT_FAILED";
    public static final String CONFIG_ACTION_INVALID = "CONFIG_ACTION_INVALID";
    public static final String CONFIG_NOT_FOUND = "CONFIG_NOT_FOUND";

    public static final String CONFIG_NO_LONGER_PENDING = "Configuration is no longer PENDING";
    public static final String CONFIG_APPROVED_REQUIRED_DEFAULT =
            "Only an APPROVED configuration can be set as default";
    public static final String CONFIG_DEPLOYMENT_DEFAULT_FAILED =
            "Configuration could not be set as default";
    public static final String CONFIG_FORM_NOT_DEPLOYED =
            "FORM must be DEPLOYED before it can be activated or deactivated";
    public static final String CONFIG_APPROVED_REQUIRED_DEPLOY =
            "Only an APPROVED configuration can be deployed";
    public static final String CONFIG_DEPLOYMENT_FAILED_MESSAGE =
            "Configuration deployment failed";
    public static final String CONFIG_ACTION_UNSUPPORTED =
            "Unsupported configuration action";
    public static final String CONFIG_PENDING_REQUIRED_ACTION =
            "Only a PENDING configuration can be approved or rejected";
    public static final String CONFIG_NOT_FOUND_MESSAGE =
            "Configuration was not found for the supplied id and tenant";
    public static final String CONFIG_DRAFT_REQUIRED =
            "Only a DRAFT configuration can be updated";
}
