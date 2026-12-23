package org.egov.user.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.egov.user.config.OAuthTokenConstants;
import org.egov.user.domain.exception.MultipleUsersFoundException;
import org.egov.user.domain.model.SecureUser;
import org.egov.user.domain.model.User;
import org.egov.user.domain.service.UserService;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.web.contract.auth.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CustomAuthenticationControllerTest {

    @Mock private AuthenticationManager authenticationManager;
    @Mock private JwtEncoder jwtEncoder;
    @Mock private UserService userService;
    @Mock private UserRepository userRepository;
    @Mock private RedisTemplate<String, Object> redisTemplate;
    @Mock private ValueOperations<String, Object> valueOperations;

    private CustomAuthenticationController controller;

    @BeforeEach
    void setUp() {
        controller = new CustomAuthenticationController(
                authenticationManager, jwtEncoder, userService, userRepository, redisTemplate);
        ReflectionTestUtils.setField(controller, "citizenLoginPasswordOtpEnabled", true);
        ReflectionTestUtils.setField(controller, "accessTokenValidityInMinutes", 60);
        ReflectionTestUtils.setField(controller, "refreshTokenValidityInMinutes", 120);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void oauth_constants_are_defined() {
        assertThat(OAuthTokenConstants.GRANT_TYPE_PASSWORD).isEqualTo("password");
        assertThat(OAuthTokenConstants.DEFAULT_SCOPE).isEqualTo("read write");
    }

    @Test
    void authenticate_unsupportedGrantType_returnsBadRequest() {
        var response = controller.authenticate(
                "device_code", null, null, null, null, null, null, mock(HttpServletRequest.class));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void authenticate_passwordGrant_success_jwtIssuesTokens() {
        ReflectionTestUtils.setField(controller, "tokenFormat", "jwt");
        var contractUser = org.egov.user.web.contract.auth.User.builder()
                .id(1L).userName("9876543210").type("CITIZEN").tenantId("pb").active(true)
                .roles(Set.of(new Role("Citizen", "CITIZEN", "pb"))).build();
        Authentication authentication = mock(Authentication.class);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getPrincipal()).thenReturn(new SecureUser(contractUser));
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(authentication);
        Jwt jwt = mock(Jwt.class);
        when(jwt.getTokenValue()).thenReturn("signed-jwt");
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(jwt);

        var response = controller.authenticate(
                "password", "9876543210", "secret", "pb", "CITIZEN", "read", null, mock(HttpServletRequest.class));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void authenticate_passwordGrant_multipleUsers_returnsSelectionPayload() {
        ReflectionTestUtils.setField(controller, "tokenFormat", "jwt");
        when(authenticationManager.authenticate(any()))
                .thenThrow(new MultipleUsersFoundException("9876543210", List.of()));
        var response = controller.authenticate(
                "password", "9876543210", "otp", "pb", "CITIZEN", null, null, mock(HttpServletRequest.class));
        assertThat(((Map<?, ?>) response.getBody()).get("multipleUsersFound")).isEqualTo(true);
    }

    @Test
    void introspect_jwtFormat_returnsInactiveWithHint() {
        ReflectionTestUtils.setField(controller, "tokenFormat", "jwt");
        var response = controller.introspectToken("jwt-token", null);
        assertThat(((Map<?, ?>) response.getBody()).get("error")).asString().contains("JWT");
    }

    @Test
    void revoke_opaqueAccessToken_deletesRedisKey() {
        ReflectionTestUtils.setField(controller, "tokenFormat", "opaque");
        assertThat(controller.revokeToken("tok-abc", null).getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(redisTemplate).delete("access_token:tok-abc");
    }

    @Test
    void authenticate_badCredentials_inactiveAccountMessage() {
        ReflectionTestUtils.setField(controller, "tokenFormat", "jwt");
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Citizen account is inactive"));
        var response = controller.authenticate(
                "password", "user", "bad", "pb", "CITIZEN", null, null, mock(HttpServletRequest.class));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void authenticate_passwordGrant_opaqueStoresInRedis() {
        ReflectionTestUtils.setField(controller, "tokenFormat", "opaque");
        var contractUser = org.egov.user.web.contract.auth.User.builder()
                .id(2L).userName("emp1").type("EMPLOYEE").tenantId("pb").active(true)
                .roles(Set.of(new Role("Employee", "EMPLOYEE", "pb"))).build();
        Authentication authentication = mock(Authentication.class);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getPrincipal()).thenReturn(new SecureUser(contractUser));
        when(authenticationManager.authenticate(any())).thenReturn(authentication);
        when(userService.decryptUserWithContext(any(), eq(contractUser)))
                .thenReturn(User.builder().id(2L).build());

        assertThat(controller.authenticate(
                "password", "emp1", "secret", "pb", "EMPLOYEE", null, null, mock(HttpServletRequest.class))
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(valueOperations).set(anyString(), any(), eq(60L), any());
    }

    @Test
    void introspect_opaqueRefreshTokenFound_returnsActiveMetadata() {
        ReflectionTestUtils.setField(controller, "tokenFormat", "opaque");
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("userId", 9L);
        when(valueOperations.get("refresh_token:rt-1")).thenReturn(metadata);
        var response = controller.introspectToken("rt-1", "refresh_token");
        assertThat(((Map<?, ?>) response.getBody()).get("active")).isEqualTo(true);
    }
}