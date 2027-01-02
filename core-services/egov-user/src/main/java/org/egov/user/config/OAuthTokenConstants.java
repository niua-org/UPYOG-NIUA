package org.egov.user.config;

/** Shared OAuth token endpoint literals for the custom authentication controller. */
public final class OAuthTokenConstants {

    public static final String GRANT_TYPE_PASSWORD = "password";
    public static final String GRANT_TYPE_CLIENT_CREDENTIALS = "client_credentials";
    public static final String UNSUPPORTED_GRANT_TYPE = "unsupported_grant_type";
    public static final String INVALID_GRANT = "invalid_grant";
    public static final String INVALID_REQUEST = "invalid_request";
    public static final String SERVER_ERROR = "server_error";
    public static final String PARAM_TENANT_ID = "tenantId";
    public static final String PARAM_USER_TYPE = "userType";
    public static final String PARAM_SCOPE = "scope";
    public static final String PARAM_IS_INTERNAL = "isInternal";
    public static final String RESPONSE_INFO = "ResponseInfo";
    public static final String ACCESS_TOKEN = "access_token";
    public static final String TOKEN_TYPE = "token_type";
    public static final String TOKEN_TYPE_BEARER = "Bearer";
    public static final String DEFAULT_SCOPE = "read write";
    public static final String GRANT_TYPE = "grant_type";
    public static final String FORMAT_OPAQUE = "opaque";
    public static final String USER_NAME = "userName";
    public static final String ACTIVE = "active";
    public static final String USER_REQUEST = "UserRequest";
    public static final String USER_ID = "userId";
    public static final String ACCESS_TOKEN_GENERATED_MSG = "Access Token generated successfully";
    public static final String ACCESS_TOKEN_KEY_PREFIX = "access_token:";
    public static final String ISSUER = "http://localhost:8080";
    public static final String CLIENT_ID = "egov-user-client";
    public static final String REFRESH_TOKEN = "refresh_token";
    public static final String REFRESH_TOKEN_KEY_PREFIX = "refresh_token:";
    public static final String ERROR = "error";
    public static final String CLIENT_ACCESS_TOKEN_MSG = "Client Access Token generated successfully";

    private OAuthTokenConstants() {
    }
}