package org.egov.user.security;

import org.egov.user.domain.service.RedisOAuth2AuthorizationService;
import org.egov.user.security.oauth2.custom.CustomTokenEnhancer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.egov.user.config.UserServiceConstants.USER_CLIENT_ID;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthorizationServerConfigurationTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtEncoder jwtEncoder;
    @Mock
    private CustomTokenEnhancer customTokenEnhancer;

    private AuthorizationServerConfiguration configuration;

    @BeforeEach
    void setUp() {
        configuration = new AuthorizationServerConfiguration();
        ReflectionTestUtils.setField(configuration, "accessTokenValidityInMinutes", 20);
        ReflectionTestUtils.setField(configuration, "refreshTokenValidityInMinutes", 40);
        ReflectionTestUtils.setField(configuration, "userHost", "http://localhost:8081");
        ReflectionTestUtils.setField(configuration, "oauthClientSecret", "test-oauth-client-secret");
    }

    @Test
    void authorizationService_returnsRedisBackedImplementation() {
        OAuth2AuthorizationService service = configuration.authorizationService(redisTemplate);

        assertThat(service).isInstanceOf(RedisOAuth2AuthorizationService.class);
    }

    @Test
    void registeredClientRepository_registersUserClient() {
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-secret");

        RegisteredClientRepository repository = configuration.registeredClientRepository(passwordEncoder);

        assertThat(repository.findByClientId(USER_CLIENT_ID)).isNotNull();
        assertThat(repository.findByClientId(USER_CLIENT_ID).getScopes()).contains("read", "openid");
    }

    @Test
    void jwkSourceAndJwtBeans_areCreated() {
        var jwkSource = configuration.jwkSource();
        JwtDecoder decoder = configuration.jwtDecoder(jwkSource);
        JwtEncoder encoder = configuration.jwtEncoder(jwkSource);

        assertThat(jwkSource).isNotNull();
        assertThat(decoder).isNotNull();
        assertThat(encoder).isNotNull();
    }

    @Test
    void tokenGenerator_opaqueFormat_usesOpaqueGenerators() {
        ReflectionTestUtils.setField(configuration, "tokenFormat", "opaque");

        OAuth2TokenGenerator<?> generator =
                configuration.tokenGenerator(jwtEncoder, customTokenEnhancer, redisTemplate);

        assertThat(generator).isNotNull();
        assertThat(generator.getClass().getSimpleName()).contains("Delegating");
    }

    @Test
    void tokenGenerator_jwtFormat_usesJwtGeneratorChain() {
        ReflectionTestUtils.setField(configuration, "tokenFormat", "jwt");

        OAuth2TokenGenerator<?> generator =
                configuration.tokenGenerator(jwtEncoder, customTokenEnhancer, redisTemplate);

        assertThat(generator).isNotNull();
        assertThat(generator.getClass().getSimpleName()).contains("Delegating");
    }

    @Test
    void authorizationServerSettings_exposesDefaults() {
        AuthorizationServerSettings settings = configuration.authorizationServerSettings();

        assertThat(settings).isNotNull();
        assertThat(settings.getTokenEndpoint()).contains("/oauth2/token");
    }
}