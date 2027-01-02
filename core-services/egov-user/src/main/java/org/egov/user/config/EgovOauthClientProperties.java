package org.egov.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * OAuth client material loaded from configuration / environment (no literals in Java).
 */
@Validated
@ConfigurationProperties(prefix = "egov.oauth.client")
public class EgovOauthClientProperties {

    private String id = OAuthTokenConstants.CLIENT_ID;

    /**
     * BCrypt (or other {@link org.springframework.security.crypto.password.PasswordEncoder})
     * output as stored on {@link org.springframework.security.oauth2.server.authorization.client.RegisteredClient}.
     */
    private String registrationEncoded;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRegistrationEncoded() {
        return registrationEncoded;
    }

    public void setRegistrationEncoded(String registrationEncoded) {
        this.registrationEncoded = registrationEncoded;
    }
}