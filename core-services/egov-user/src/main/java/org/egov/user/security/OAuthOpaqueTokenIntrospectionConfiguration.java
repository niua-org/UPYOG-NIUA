package org.egov.user.security;

import org.egov.user.config.EgovOauthIntrospectionProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.server.resource.introspection.NimbusOpaqueTokenIntrospector;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;

@Configuration
public class OAuthOpaqueTokenIntrospectionConfiguration {

    @Bean
    OpaqueTokenIntrospector oauthOpaqueTokenIntrospector(EgovOauthIntrospectionProperties introspection) {
        return new NimbusOpaqueTokenIntrospector(
                introspection.getUri(),
                introspection.getClientId(),
                introspection.getCredential());
    }
}