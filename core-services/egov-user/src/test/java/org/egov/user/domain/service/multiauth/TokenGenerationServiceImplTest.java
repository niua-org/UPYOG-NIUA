package org.egov.user.domain.service.multiauth;

import org.egov.tracer.model.CustomException;
import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.model.Role;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.UserService;
import org.egov.user.web.contract.multiauth.AuthType;
import org.egov.user.web.contract.multiauth.LoginV2Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import org.egov.user.testsupport.FixedTestTime;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenGenerationServiceImplTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOperations;
    @Mock
    private JwtEncoder jwtEncoder;
    @Mock
    private UserService userService;

    private UserConfiguration userConfiguration;
    private TokenGenerationServiceImpl tokenGenerationService;

    @BeforeEach
    void setUp() {
        userConfiguration = UserConfiguration.builder()
                .accessTokenValidityInMinutes(30)
                .refreshTokenValidityInMinutes(60)
                .oauth2TokenFormat("opaque")
                .build();
        tokenGenerationService = new TokenGenerationServiceImpl(
                redisTemplate, jwtEncoder, userService, userConfiguration);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void generateTokensAndResponse_inactiveUser_throwsCustomException() {
        User inactive = completeUser().toBuilder().active(false).build();

        assertThatThrownBy(() -> tokenGenerationService.generateTokensAndResponse(
                inactive, "read", AuthType.MOBILE_NUMBER, false))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void generateTokensAndResponse_opaqueFormat_storesRedisAndReturnsTokens() {
        User user = completeUser();

        LoginV2Response response = tokenGenerationService.generateTokensAndResponse(
                user, null, AuthType.MOBILE_NUMBER, true);

        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getRefreshToken()).isNotBlank();
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getScope()).isEqualTo("read write");
        assertThat(response.getIsNewUser()).isTrue();
        assertThat(response.getUserRequest().getUserName()).isEqualTo(user.getUsername());

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(keyCaptor.capture(), any(Map.class), eq(30L), eq(TimeUnit.MINUTES));
        assertThat(keyCaptor.getValue()).startsWith("access_token:");
    }

    @Test
    void generateTokensAndResponse_jwtFormat_usesJwtEncoder() {
        userConfiguration.setOauth2TokenFormat("jwt");
        Jwt jwt = mock(Jwt.class);
        when(jwt.getTokenValue()).thenReturn("signed-jwt-token");
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(jwt);

        LoginV2Response response = tokenGenerationService.generateTokensAndResponse(
                completeUser(), "read write", AuthType.FAMILY_ID, false);

        assertThat(response.getAccessToken()).isEqualTo("signed-jwt-token");
        verify(jwtEncoder).encode(any(JwtEncoderParameters.class));
    }

    @Test
    void generateTokensAndResponse_missingConfiguration_throwsCustomException() {
        TokenGenerationServiceImpl withoutConfig = new TokenGenerationServiceImpl(
                redisTemplate, jwtEncoder, userService);

        assertThatThrownBy(() -> withoutConfig.generateTokensAndResponse(
                completeUser(), "read", AuthType.MOBILE_NUMBER, false))
                .isInstanceOf(CustomException.class);
    }

    private User completeUser() {
        return User.builder()
                .id(10L)
                .uuid("uuid-10")
                .username("9876543210")
                .name("Citizen Name")
                .fatherName("Father")
                .motherName("Mother")
                .mobileNumber("9876543210")
                .emailId("citizen@example.com")
                .dob(FixedTestTime.asDate())
                .gender(Gender.FEMALE)
                .active(true)
                .type(UserType.CITIZEN)
                .tenantId("pb")
                .roles(Set.of(Role.builder().code("CITIZEN").name("Citizen").tenantId("pb").build()))
                .lastLoginMethod("MOBILE")
                .build();
    }
}