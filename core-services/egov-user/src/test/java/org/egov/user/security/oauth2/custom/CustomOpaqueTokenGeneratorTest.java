package org.egov.user.security.oauth2.custom;

import org.egov.user.domain.model.SecureUser;
import org.egov.user.domain.service.UserService;
import org.egov.user.security.SecurityTestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenContext;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomOpaqueTokenGeneratorTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOperations;
    @Mock
    private UserService userService;
    @Mock
    private OAuth2TokenContext context;

    private CustomOpaqueTokenGenerator generator;

    @BeforeEach
    void setUp() {
        generator = new CustomOpaqueTokenGenerator();
        generator.setRedisTemplate(redisTemplate);
        generator.setUserService(userService);
        org.mockito.Mockito.lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void generate_wrongTokenType_returnsNull() {
        when(context.getTokenType()).thenReturn(OAuth2TokenType.REFRESH_TOKEN);

        assertThat(generator.generate(context)).isNull();
    }

    @Test
    void generate_accessToken_decryptsUserAndStoresSerializedRoles() {
        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("alice", "pb.amritsar", "CITIZEN"));
        when(context.getTokenType()).thenReturn(OAuth2TokenType.ACCESS_TOKEN);
        when(context.getPrincipal()).thenReturn(new UsernamePasswordAuthenticationToken(secureUser, null));

        org.egov.user.domain.model.User decrypted = org.egov.user.domain.model.User.builder()
                .id(1L)
                .uuid("uuid-1")
                .username("alice")
                .mobileNumber("9876543210")
                .tenantId("pb.amritsar")
                .active(true)
                .type(org.egov.user.domain.model.enums.UserType.CITIZEN)
                .roles(java.util.Set.of(org.egov.user.domain.model.Role.builder()
                        .code("CITIZEN").name("Citizen").tenantId("pb").build()))
                .build();
        when(userService.decryptUserWithContext(any(), any())).thenReturn(decrypted);

        OAuth2AccessToken accessToken = generator.generate(context);

        assertThat(accessToken.getTokenType()).isEqualTo(OAuth2AccessToken.TokenType.BEARER);
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object> valueCaptor = ArgumentCaptor.forClass(Object.class);
        verify(valueOperations).set(keyCaptor.capture(), valueCaptor.capture(), eq(604800L), eq(TimeUnit.MINUTES));
        assertThat(keyCaptor.getValue()).startsWith("access_token:");
        @SuppressWarnings("unchecked")
        Map<String, Object> metadata = (Map<String, Object>) valueCaptor.getValue();
        @SuppressWarnings("unchecked")
        Map<String, Object> userRequest = (Map<String, Object>) metadata.get("UserRequest");
        assertThat(userRequest.get("mobileNumber")).isEqualTo("9876543210");
        assertThat(userRequest.get("roles")).isInstanceOf(List.class);
    }

    @Test
    void generate_whenDecryptionFails_storesOriginalUser() {
        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("alice", "pb.amritsar", "CITIZEN"));
        when(context.getTokenType()).thenReturn(OAuth2TokenType.ACCESS_TOKEN);
        when(context.getPrincipal()).thenReturn(new UsernamePasswordAuthenticationToken(secureUser, null));
        when(userService.decryptUserWithContext(any(), any())).thenThrow(new RuntimeException("decrypt failed"));

        assertThat(generator.generate(context)).isNotNull();
    }

    @Test
    void generate_withoutUserService_storesPrincipalAsIs() {
        generator.setUserService(null);
        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("no-service", "pb", "CITIZEN"));
        when(context.getTokenType()).thenReturn(OAuth2TokenType.ACCESS_TOKEN);
        when(context.getPrincipal()).thenReturn(new UsernamePasswordAuthenticationToken(secureUser, null));

        assertThat(generator.generate(context)).isNotNull();
    }

    @Test
    void generate_userWithoutRoles_storesEmptyRoleList() {
        org.egov.user.web.contract.auth.User bare =
                org.egov.user.web.contract.auth.User.builder()
                        .id(3L)
                        .uuid("u3")
                        .userName("bare")
                        .active(true)
                        .type("CITIZEN")
                        .tenantId("pb")
                        .build();
        SecureUser secureUser = new SecureUser(bare);
        when(context.getTokenType()).thenReturn(OAuth2TokenType.ACCESS_TOKEN);
        when(context.getPrincipal()).thenReturn(new UsernamePasswordAuthenticationToken(secureUser, null));

        generator.generate(context);

        ArgumentCaptor<Object> valueCaptor = ArgumentCaptor.forClass(Object.class);
        verify(valueOperations).set(any(), valueCaptor.capture(), eq(604800L), eq(TimeUnit.MINUTES));
        @SuppressWarnings("unchecked")
        Map<String, Object> metadata = (Map<String, Object>) valueCaptor.getValue();
        @SuppressWarnings("unchecked")
        Map<String, Object> userRequest = (Map<String, Object>) metadata.get("UserRequest");
        assertThat(userRequest.get("roles")).isEqualTo(List.of());
    }

    @Test
    void getTokenMetadata_andRevokeToken_useRedisKeys() {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("userId", 1L);
        when(valueOperations.get("access_token:tok")).thenReturn(metadata);

        assertThat(generator.getTokenMetadata("tok")).isEqualTo(metadata);

        generator.revokeToken("tok");
        verify(redisTemplate).delete("access_token:tok");
    }
}