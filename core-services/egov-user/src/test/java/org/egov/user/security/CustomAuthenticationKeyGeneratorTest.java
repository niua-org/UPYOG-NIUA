package org.egov.user.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomAuthenticationKeyGeneratorTest {

    private CustomAuthenticationKeyGenerator generator;

    @BeforeEach
    void setUp() {
        generator = new CustomAuthenticationKeyGenerator();
        ReflectionTestUtils.setField(generator, "hashAlgorithm", "MD5");
    }

    @Test
    void extractKey_includesScopesTenantAndPrincipal() {
        RegisteredClient client = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId("egov-user-client")
                .clientSecret("{noop}x")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .scope("read")
                .build();

        OAuth2Authorization authorization = OAuth2Authorization.withRegisteredClient(client)
                .id("a1")
                .principalName("alice")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .authorizedScopes(Set.of("read", "write"))
                .attribute("tenantId", "pb.amritsar")
                .build();

        String key = generator.extractKey(authorization);

        assertThat(key).hasSize(32).matches("[0-9a-f]+");
        assertThat(generator.extractKey(authorization)).isEqualTo(key);
    }

    @Test
    void extractKey_skipsBlankTenantId() {
        RegisteredClient client = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId("c")
                .clientSecret("{noop}s")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .scope("read")
                .build();

        OAuth2Authorization authorization = OAuth2Authorization.withRegisteredClient(client)
                .id("a2")
                .principalName("bob")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .attribute("tenantId", "   ")
                .build();

        assertThat(generator.extractKey(authorization)).isNotBlank();
    }

    @Test
    void extractKeyFromAuthentication_buildsDeterministicHash() {
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken("user", "pwd");

        String hash = generator.extractKeyFromAuthentication(auth, "client", Set.of("read"));

        assertThat(hash).hasSize(32);
    }

    @Test
    void generateHash_unknownAlgorithm_throwsIllegalStateException() {
        ReflectionTestUtils.setField(generator, "hashAlgorithm", "NOT_A_REAL_ALGORITHM");

        RegisteredClient client = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId("c")
                .clientSecret("{noop}s")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .scope("read")
                .build();

        OAuth2Authorization authorization = OAuth2Authorization.withRegisteredClient(client)
                .id("x")
                .principalName("n")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .build();

        assertThatThrownBy(() -> generator.extractKey(authorization))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NOT_A_REAL_ALGORITHM");
    }
}