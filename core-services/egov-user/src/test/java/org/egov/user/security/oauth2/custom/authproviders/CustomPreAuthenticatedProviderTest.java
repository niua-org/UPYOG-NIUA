package org.egov.user.security.oauth2.custom.authproviders;

import org.egov.user.domain.exception.DuplicateUserNameException;
import org.egov.user.domain.exception.UserNotFoundException;
import org.egov.user.domain.model.SecureUser;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserSearchCriteria;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.UserService;
import org.egov.user.domain.service.utils.EncryptionDecryptionUtil;
import org.egov.user.security.SecurityTestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomPreAuthenticatedProviderTest {

    @Mock
    private UserService userService;
    @Mock
    private EncryptionDecryptionUtil encryptionDecryptionUtil;

    private CustomPreAuthenticatedProvider provider;

    @BeforeEach
    void setUp() {
        provider = new CustomPreAuthenticatedProvider(userService, encryptionDecryptionUtil);
    }

    @Test
    void supports_preAuthenticatedToken() {
        assertThat(provider.supports(PreAuthenticatedAuthenticationToken.class)).isTrue();
        assertThat(provider.supports(UsernamePasswordAuthenticationToken.class)).isFalse();
    }

    @Test
    void authenticate_success_returnsPreAuthenticatedToken() {
        User user = SecurityTestFixtures.activeEmployee("emp", "pb.amritsar");
        when(userService.getUniqueUser(eq("emp"), eq("pb.amritsar"), eq(UserType.EMPLOYEE), any()))
                .thenReturn(user);

        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("emp", "pb.amritsar", "EMPLOYEE"));
        UsernamePasswordAuthenticationToken inner =
                new UsernamePasswordAuthenticationToken(secureUser, null);
        inner.setDetails(SecurityTestFixtures.linkedDetails("pb.amritsar", "EMPLOYEE"));

        Authentication authenticated = provider.authenticate(
                new PreAuthenticatedAuthenticationToken(inner, null));

        assertThat(authenticated).isInstanceOf(PreAuthenticatedAuthenticationToken.class);
        assertThat(authenticated.getPrincipal()).isInstanceOf(SecureUser.class);
    }

    @Test
    void authenticate_missingTenant_throwsBadCredentials() {
        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("emp", "pb", "EMPLOYEE"));
        UsernamePasswordAuthenticationToken inner =
                new UsernamePasswordAuthenticationToken(secureUser, null);
        inner.setDetails(SecurityTestFixtures.linkedDetails("", "EMPLOYEE"));

        PreAuthenticatedAuthenticationToken token = new PreAuthenticatedAuthenticationToken(inner, null);
        assertThatThrownBy(() -> provider.authenticate(token))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("TenantId");
    }

    @Test
    void authenticate_invalidUserType_throwsBadCredentials() {
        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("emp", "pb", "EMPLOYEE"));
        UsernamePasswordAuthenticationToken inner =
                new UsernamePasswordAuthenticationToken(secureUser, null);
        inner.setDetails(SecurityTestFixtures.linkedDetails("pb", "NOT_A_TYPE"));

        PreAuthenticatedAuthenticationToken token = new PreAuthenticatedAuthenticationToken(inner, null);
        assertThatThrownBy(() -> provider.authenticate(token))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("User Type");
    }

    @Test
    void authenticate_userNotFound_wrappedAsBadCredentials() {
        when(userService.getUniqueUser(any(), any(), any(), any()))
                .thenThrow(new UserNotFoundException(UserSearchCriteria.builder().build()));

        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("ghost", "pb", "EMPLOYEE"));
        UsernamePasswordAuthenticationToken inner =
                new UsernamePasswordAuthenticationToken(secureUser, null);
        inner.setDetails(SecurityTestFixtures.linkedDetails("pb", "EMPLOYEE"));

        PreAuthenticatedAuthenticationToken token = new PreAuthenticatedAuthenticationToken(inner, null);
        assertThatThrownBy(() -> provider.authenticate(token))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid login credentials");
    }

    @Test
    void authenticate_duplicateUser_wrappedAsBadCredentials() {
        when(userService.getUniqueUser(any(), any(), any(), any()))
                .thenThrow(new DuplicateUserNameException(UserSearchCriteria.builder().build()));

        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("dup", "pb", "EMPLOYEE"));
        UsernamePasswordAuthenticationToken inner =
                new UsernamePasswordAuthenticationToken(secureUser, null);
        inner.setDetails(SecurityTestFixtures.linkedDetails("pb", "EMPLOYEE"));

        PreAuthenticatedAuthenticationToken token = new PreAuthenticatedAuthenticationToken(inner, null);
        assertThatThrownBy(() -> provider.authenticate(token))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void authenticate_inactiveAccount_throwsBadCredentials() {
        User inactive = SecurityTestFixtures.activeEmployee("emp", "pb").toBuilder().active(false).build();
        when(userService.getUniqueUser(any(), any(), any(), any())).thenReturn(inactive);

        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("emp", "pb", "EMPLOYEE"));
        UsernamePasswordAuthenticationToken inner =
                new UsernamePasswordAuthenticationToken(secureUser, null);
        inner.setDetails(SecurityTestFixtures.linkedDetails("pb", "EMPLOYEE"));

        PreAuthenticatedAuthenticationToken token = new PreAuthenticatedAuthenticationToken(inner, null);
        assertThatThrownBy(() -> provider.authenticate(token))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("inactive");
    }

    @Test
    void authenticate_lockedAccount_throwsBadCredentials() {
        User locked = SecurityTestFixtures.activeEmployee("emp", "pb").toBuilder().accountLocked(true).build();
        when(userService.getUniqueUser(any(), any(), any(), any())).thenReturn(locked);

        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("emp", "pb", "EMPLOYEE"));
        UsernamePasswordAuthenticationToken inner =
                new UsernamePasswordAuthenticationToken(secureUser, null);
        inner.setDetails(SecurityTestFixtures.linkedDetails("pb", "EMPLOYEE"));

        PreAuthenticatedAuthenticationToken token = new PreAuthenticatedAuthenticationToken(inner, null);
        assertThatThrownBy(() -> provider.authenticate(token))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("locked");
    }
}