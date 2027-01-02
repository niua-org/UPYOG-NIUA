package org.egov.user.security.oauth2.custom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenContext;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomOpaqueRefreshTokenGeneratorTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOperations;
    @Mock
    private OAuth2TokenContext context;

    private CustomOpaqueRefreshTokenGenerator generator;

    @BeforeEach
    void setUp() {
        generator = new CustomOpaqueRefreshTokenGenerator();
        generator.setRedisTemplate(redisTemplate);
        org.mockito.Mockito.lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void generate_nonRefreshTokenType_returnsNull() {
        when(context.getTokenType()).thenReturn(OAuth2TokenType.ACCESS_TOKEN);

        assertThat(generator.generate(context)).isNull();
    }

    @Test
    void generate_refreshToken_storesMetadataInRedis() {
        RegisteredClient client = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId("client")
                .clientSecret("{noop}s")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .scope("read")
                .build();
        when(context.getTokenType()).thenReturn(OAuth2TokenType.REFRESH_TOKEN);
        when(context.getPrincipal()).thenReturn(new UsernamePasswordAuthenticationToken("user", "n/a"));
        when(context.getRegisteredClient()).thenReturn(client);

        OAuth2RefreshToken refreshToken = generator.generate(context);

        assertThat(refreshToken).isNotNull();
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(keyCaptor.capture(), org.mockito.ArgumentMatchers.any(), eq(1209600L), eq(TimeUnit.MINUTES));
        assertThat(keyCaptor.getValue()).startsWith("refresh_token:");
    }

    @Test
    void getRefreshTokenMetadata_andRevokeRefreshToken_delegateToRedis() {
        String token = "refresh-uuid";
        Map<String, Object> metadata = Map.of("tokenType", "refresh_token");
        when(valueOperations.get("refresh_token:" + token)).thenReturn(metadata);

        assertThat(generator.getRefreshTokenMetadata(token)).isEqualTo(metadata);

        generator.revokeRefreshToken(token);

        verify(redisTemplate).delete("refresh_token:" + token);
    }
}