package org.egov.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Opaque-token introspection endpoint and client credentials from configuration. */
@Validated
@ConfigurationProperties(prefix = "egov.oauth.introspection")
public class EgovOauthIntrospectionProperties {

    private String uri;
    private String clientId;
    private String credential;

    public String getUri() {
        return uri;
    }

    public void setUri(String uri) {
        this.uri = uri;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getCredential() {
        return credential;
    }

    public void setCredential(String credential) {
        this.credential = credential;
    }
}