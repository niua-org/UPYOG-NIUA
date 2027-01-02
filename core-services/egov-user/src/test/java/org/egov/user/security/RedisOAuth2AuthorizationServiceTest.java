package org.egov.user.security;

import org.egov.user.domain.service.RedisOAuth2AuthorizationService;
import org.egov.user.testsupport.FixedTestTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisOAuth2AuthorizationServiceTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOperations;

    private RedisOAuth2AuthorizationService service;

    @BeforeEach
    void setUp() {
        service = new RedisOAuth2AuthorizationService(redisTemplate);
        org.mockito.Mockito.lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void save_indexesAuthorizationAndTokens() {
        OAuth2Authorization authorization = authorizationWithTokens("auth-1", "access-1", "refresh-1");

        service.save(authorization);

        verify(valueOperations).set(eq("oauth2:authorization:auth-1"), eq(authorization), eq(Duration.ofMinutes(60)));
        verify(valueOperations).set(eq("access_token:access-1"), eq("auth-1"), eq(Duration.ofMinutes(60)));
        verify(valueOperations).set(eq("access_token:refresh-1"), eq("auth-1"), eq(Duration.ofHours(24)));
    }

    @Test
    void save_withoutTokens_storesAuthorizationOnly() {
        OAuth2Authorization authorization = OAuth2Authorization.withRegisteredClient(testClient())
                .id("auth-only")
                .principalName("user")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .build();

        service.save(authorization);

        verify(valueOperations).set(eq("oauth2:authorization:auth-only"), eq(authorization), eq(Duration.ofMinutes(60)));
    }

    @Test
    void remove_deletesAuthorizationAndTokenKeys() {
        OAuth2Authorization authorization = authorizationWithTokens("auth-2", "acc", "ref");

        service.remove(authorization);

        verify(redisTemplate).delete("oauth2:authorization:auth-2");
        verify(redisTemplate).delete("access_token:acc");
        verify(redisTemplate).delete("access_token:ref");
    }

    @Test
    void findById_returnsCachedAuthorization() {
        OAuth2Authorization expected = mock(OAuth2Authorization.class);
        when(valueOperations.get("oauth2:authorization:id-9")).thenReturn(expected);

        assertThat(service.findById("id-9")).isSameAs(expected);
    }

    @Test
    void findByToken_resolvesAuthorizationFromStringIndex() {
        OAuth2Authorization expected = mock(OAuth2Authorization.class);
        when(valueOperations.get("access_token:tok-1")).thenReturn("auth-x");
        when(valueOperations.get("oauth2:authorization:auth-x")).thenReturn(expected);

        assertThat(service.findByToken("tok-1", OAuth2TokenType.ACCESS_TOKEN)).isSameAs(expected);
    }

    @Test
    void findByToken_resolvesAuthorizationFromNonStringIndex() {
        OAuth2Authorization expected = mock(OAuth2Authorization.class);
        when(valueOperations.get("access_token:tok-2")).thenReturn(42L);
        when(valueOperations.get("oauth2:authorization:42")).thenReturn(expected);

        assertThat(service.findByToken("tok-2", OAuth2TokenType.REFRESH_TOKEN)).isSameAs(expected);
    }

    @Test
    void findByToken_missingIndex_returnsNull() {
        when(valueOperations.get(any())).thenReturn(null);

        assertThat(service.findByToken("missing", OAuth2TokenType.ACCESS_TOKEN)).isNull();
    }

    private static RegisteredClient testClient() {
        return RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId("unit-test-client")
                .clientSecret("{noop}secret")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost/callback")
                .scope("read")
                .build();
    }

    private static OAuth2Authorization authorizationWithTokens(String id, String accessValue, String refreshValue) {
        Instant now = Instant.ofEpochMilli(FixedTestTime.EPOCH_MILLIS);
        OAuth2AccessToken accessToken = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, accessValue, now, now.plusSeconds(3600));
        OAuth2RefreshToken refreshToken = new OAuth2RefreshToken(refreshValue, now, now.plusSeconds(7200));
        return OAuth2Authorization.withRegisteredClient(testClient())
                .id(id)
                .principalName("principal")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .build();
    }
}