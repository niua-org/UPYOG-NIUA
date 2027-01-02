package org.egov.user.security.oauth2.custom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.CredentialsContainer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomAuthenticationManagerTest {

    @Mock
    private AuthenticationProvider supportingProvider;
    @Mock
    private AuthenticationProvider nonSupportingProvider;

    private CustomAuthenticationManager manager;

    @BeforeEach
    void setUp() {
        manager = new CustomAuthenticationManager(List.of(nonSupportingProvider, supportingProvider));
    }

    @Test
    void authenticate_delegatesToSupportingProviderAndCopiesDetails() {
        UsernamePasswordAuthenticationToken request =
                new UsernamePasswordAuthenticationToken("alice", "secret");
        request.setDetails("detail");

        UsernamePasswordAuthenticationToken result =
                new UsernamePasswordAuthenticationToken("alice", "secret");
        when(nonSupportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(false);
        when(supportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(true);
        when(supportingProvider.authenticate(request)).thenReturn(result);

        Authentication authenticated = manager.authenticate(request);

        assertThat(authenticated).isSameAs(result);
        assertThat(authenticated.getDetails()).isEqualTo("detail");
    }

    @Test
    void authenticate_erasesCredentialsWhenEnabled() {
        UsernamePasswordAuthenticationToken request =
                new UsernamePasswordAuthenticationToken("alice", "secret");
        CredentialsContainer result = mock(CredentialsContainer.class, org.mockito.Mockito.withSettings()
                .extraInterfaces(Authentication.class));
        Authentication authResult = (Authentication) result;
        when(nonSupportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(false);
        when(supportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(true);
        when(supportingProvider.authenticate(request)).thenReturn(authResult);

        manager.authenticate(request);

        org.mockito.Mockito.verify(result).eraseCredentials();
    }

    @Test
    void authenticate_skipsCredentialEraseWhenDisabled() {
        manager.setEraseCredentialsAfterAuthentication(false);
        UsernamePasswordAuthenticationToken request =
                new UsernamePasswordAuthenticationToken("alice", "secret");
        CredentialsContainer result = mock(CredentialsContainer.class, org.mockito.Mockito.withSettings()
                .extraInterfaces(Authentication.class));
        Authentication authResult = (Authentication) result;
        when(nonSupportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(false);
        when(supportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(true);
        when(supportingProvider.authenticate(request)).thenReturn(authResult);

        manager.authenticate(request);

        org.mockito.Mockito.verify(result, org.mockito.Mockito.never()).eraseCredentials();
    }

    @Test
    void authenticate_rethrowsAccountStatusException() {
        UsernamePasswordAuthenticationToken request =
                new UsernamePasswordAuthenticationToken("alice", "secret");
        when(nonSupportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(false);
        when(supportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(true);
        when(supportingProvider.authenticate(request)).thenThrow(new CredentialsExpiredException("expired"));

        assertThatThrownBy(() -> manager.authenticate(request))
                .isInstanceOf(CredentialsExpiredException.class);
    }

    @Test
    void authenticate_propagatesLastProviderFailure() {
        UsernamePasswordAuthenticationToken request =
                new UsernamePasswordAuthenticationToken("alice", "secret");
        when(nonSupportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(false);
        when(supportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(true);
        when(supportingProvider.authenticate(request)).thenThrow(new BadCredentialsException("invalid"));

        assertThatThrownBy(() -> manager.authenticate(request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("invalid");
    }

    @Test
    void authenticate_withoutMatchingProvider_throwsBadCredentials() {
        UsernamePasswordAuthenticationToken request =
                new UsernamePasswordAuthenticationToken("alice", "secret");
        when(nonSupportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(false);
        when(supportingProvider.supports(UsernamePasswordAuthenticationToken.class)).thenReturn(false);

        assertThatThrownBy(() -> manager.authenticate(request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("AUTHENTICATION_FAILURE");
    }

    @Test
    void getAuthenticationProviders_returnsInjectedList() {
        assertThat(manager.getAuthenticationProviders()).containsExactly(nonSupportingProvider, supportingProvider);
    }
}