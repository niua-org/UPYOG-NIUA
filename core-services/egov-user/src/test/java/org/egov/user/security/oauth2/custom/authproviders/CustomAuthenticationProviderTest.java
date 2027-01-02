package org.egov.user.security.oauth2.custom.authproviders;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.ServiceCallException;
import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.exception.DuplicateUserNameException;
import org.egov.user.domain.exception.MultipleUsersFoundException;
import org.egov.user.domain.exception.UserNotFoundException;
import org.egov.user.domain.model.SecureUser;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserSearchCriteria;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.UserService;
import org.egov.user.domain.service.utils.EncryptionDecryptionUtil;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.security.SecurityTestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomAuthenticationProviderTest {

    @Mock
    private UserService userService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private EncryptionDecryptionUtil encryptionDecryptionUtil;
    @Mock
    private UserRepository userRepository;

    private UserConfiguration userConfiguration;
    private CustomAuthenticationProvider provider;

    @BeforeEach
    void setUp() {
        userConfiguration = new UserConfiguration();
        provider = new CustomAuthenticationProvider(
                userService, passwordEncoder, encryptionDecryptionUtil, userRepository, null, userConfiguration);
    }

    @Test
    void supports_usernamePasswordAuthenticationToken() {
        assertThat(provider.supports(UsernamePasswordAuthenticationToken.class)).isTrue();
    }

    @Test
    void authenticate_missingDetails_throwsBadCredentials() {
        UsernamePasswordAuthenticationToken token =
                new UsernamePasswordAuthenticationToken("user", "pwd");

        assertThatThrownBy(() -> provider.authenticate(token))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void authenticate_missingTenantId_throwsBadCredentials() {
        UsernamePasswordAuthenticationToken token = authToken("user", "pwd",
                detailsWithoutTenant("EMPLOYEE"));

        assertThatThrownBy(() -> provider.authenticate(token))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("TenantId");
    }

    @Test
    void authenticate_employeePassword_success() {
        User user = SecurityTestFixtures.activeEmployee("emp", "pb.amritsar");
        when(userService.getUniqueUser(eq("emp"), eq("pb.amritsar"), eq(UserType.EMPLOYEE), any(RequestInfo.class)))
                .thenReturn(user);
        when(passwordEncoder.matches("secret", user.getPassword())).thenReturn(true);
        lenient().when(encryptionDecryptionUtil.decryptObject(any(), eq("UserSelf"), eq(User.class), any()))
                .thenReturn(List.of(user));

        Authentication result = provider.authenticate(
                authToken("emp", "secret", SecurityTestFixtures.authDetails("pb.amritsar", "EMPLOYEE")));

        assertThat(result.getPrincipal()).isInstanceOf(SecureUser.class);
        assertThat(((SecureUser) result.getPrincipal()).getUsername()).isEqualTo("emp");
    }

    @Test
    void authenticate_userNotFound_throwsBadCredentials() {
        when(userService.getUniqueUser(any(), any(), any(), any()))
                .thenReturn(null);

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "ghost", "pwd", SecurityTestFixtures.authDetails("pb", "EMPLOYEE"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("User not found");
    }

    @Test
    void authenticate_inactiveUser_throwsBadCredentials() {
        User inactive = SecurityTestFixtures.activeEmployee("emp", "pb").toBuilder().active(false).build();
        when(userService.getUniqueUser(any(), any(), any(), any())).thenReturn(inactive);

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "emp", "pwd", SecurityTestFixtures.authDetails("pb", "EMPLOYEE"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("inactive");
    }

    @Test
    void authenticate_lockedAndNotUnlockable_throwsBadCredentials() {
        User locked = SecurityTestFixtures.activeEmployee("emp", "pb").toBuilder().accountLocked(true).build();
        when(userService.getUniqueUser(any(), any(), any(), any())).thenReturn(locked);
        when(userService.isAccountUnlockAble(locked)).thenReturn(false);

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "emp", "pwd", SecurityTestFixtures.authDetails("pb", "EMPLOYEE"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("locked");
    }

    @Test
    void authenticate_lockedButUnlockable_unlocksAndAuthenticates() {
        User locked = SecurityTestFixtures.activeEmployee("emp", "pb").toBuilder()
                .accountLocked(true).password("hash").build();
        User unlocked = locked.toBuilder().accountLocked(false).password("hash").build();
        when(userService.getUniqueUser(any(), any(), any(), any())).thenReturn(locked);
        when(userService.isAccountUnlockAble(locked)).thenReturn(true);
        when(userService.updateWithoutOtpValidation(any(), any(RequestInfo.class))).thenReturn(unlocked);
        when(passwordEncoder.matches("secret", locked.getPassword())).thenReturn(true);
        lenient().when(encryptionDecryptionUtil.decryptObject(any(), any(), eq(User.class), any()))
                .thenReturn(List.of(unlocked));

        Authentication auth = provider.authenticate(
                authToken("emp", "secret", SecurityTestFixtures.authDetails("pb", "EMPLOYEE")));

        verify(userService).resetFailedLoginAttempts(any(org.egov.user.web.contract.auth.AuthUserAccount.class));
        assertThat(auth.getPrincipal()).isInstanceOf(SecureUser.class);
    }

    @Test
    void authenticate_invalidPassword_throwsBadCredentials() {
        User user = SecurityTestFixtures.activeEmployee("emp", "pb");
        when(userService.getUniqueUser(any(), any(), any(), any())).thenReturn(user);
        when(passwordEncoder.matches("wrong", user.getPassword())).thenReturn(false);

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "emp", "wrong", SecurityTestFixtures.authDetails("pb", "EMPLOYEE"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid password");
    }

    @Test
    void authenticate_userNotFoundException_wrapped() {
        when(userService.getUniqueUser(any(), any(), any(), any()))
                .thenThrow(new UserNotFoundException(UserSearchCriteria.builder().build()));

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "emp", "pwd", SecurityTestFixtures.authDetails("pb", "EMPLOYEE"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("User not found");
    }

    @Test
    void authenticate_duplicateUserNameException_wrapped() {
        when(userService.getUniqueUser(any(), any(), any(), any()))
                .thenThrow(new DuplicateUserNameException(UserSearchCriteria.builder().build()));

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "emp", "pwd", SecurityTestFixtures.authDetails("pb", "EMPLOYEE"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Duplicate user");
    }

    @Test
    void authenticate_selectedUserUuid_resolvesUser() {
        User user = SecurityTestFixtures.activeEmployee("emp", "pb");
        Map<String, String> details = new HashMap<>(SecurityTestFixtures.authDetails("pb", "EMPLOYEE"));
        details.put("selectedUserUuid", "uuid-selected");
        when(userService.getUserByUuid("uuid-selected")).thenReturn(user);
        when(passwordEncoder.matches("secret", user.getPassword())).thenReturn(true);

        Authentication auth = provider.authenticate(authToken("emp", "secret", details));

        verify(userService, never()).getUniqueUser(any(), any(), any(), any());
        assertThat(auth.getPrincipal()).isInstanceOf(SecureUser.class);
    }

    @Test
    void authenticate_selectedUserUuidMissing_throwsBadCredentials() {
        Map<String, String> details = new HashMap<>(SecurityTestFixtures.authDetails("pb", "EMPLOYEE"));
        details.put("selectedUserUuid", "missing");
        when(userService.getUserByUuid("missing")).thenReturn(null);

        UsernamePasswordAuthenticationToken authenticationToken = authToken("emp", "pwd", details);
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Selected user account not found");
    }

    @Test
    void authenticate_citizenOtp_success() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        User citizen = SecurityTestFixtures.activeCitizen("9876543210", "pb");
        when(userService.getUniqueUser(eq("9876543210"), eq("pb.amritsar"), eq(UserType.CITIZEN), any()))
                .thenReturn(citizen);
        when(userService.validateOtp(any())).thenReturn(true);
        lenient().when(encryptionDecryptionUtil.decryptObject(any(), any(), eq(User.class), any()))
                .thenReturn(List.of(citizen));

        Authentication auth = provider.authenticate(authToken(
                "9876543210", "123456", SecurityTestFixtures.authDetails("pb.amritsar", "CITIZEN")));

        assertThat(auth.getPrincipal()).isInstanceOf(SecureUser.class);
    }

    @Test
    void authenticate_citizenFixedOtp_skipsOtpService() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        userConfiguration.setCitizenLoginPasswordOtpFixedEnabled(true);
        userConfiguration.setCitizenLoginPasswordOtpFixedValue("999999");
        User citizen = SecurityTestFixtures.activeCitizen("9876543210", "pb");
        when(userService.getUniqueUser(any(), any(), eq(UserType.CITIZEN), any())).thenReturn(citizen);
        lenient().when(encryptionDecryptionUtil.decryptObject(any(), any(), eq(User.class), any()))
                .thenReturn(List.of(citizen));

        provider.authenticate(authToken(
                "9876543210", "999999", SecurityTestFixtures.authDetails("pb", "CITIZEN")));

        verify(userService, never()).validateOtp(any());
    }

    @Test
    void authenticate_fixedOtpEnabledButMissingValue_throwsCustomException() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        userConfiguration.setCitizenLoginPasswordOtpFixedEnabled(true);
        userConfiguration.setCitizenLoginPasswordOtpFixedValue("   ");
        User citizen = SecurityTestFixtures.activeCitizen("9876543210", "pb");
        when(userRepository.findAll(any())).thenReturn(List.of(citizen));
        when(encryptionDecryptionUtil.encryptObject(any(), any(), eq(UserSearchCriteria.class)))
                .thenReturn(UserSearchCriteria.builder().mobileNumber("9876543210").build());

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "9876543210", "123456", SecurityTestFixtures.authDetails("pb", "CITIZEN"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void authenticate_internalOtpCall_skipsValidation() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        User citizen = SecurityTestFixtures.activeCitizen("9876543210", "pb");
        when(userService.getUniqueUser(any(), any(), eq(UserType.CITIZEN), any())).thenReturn(citizen);
        Map<String, String> details = new HashMap<>(SecurityTestFixtures.authDetails("pb", "CITIZEN"));
        details.put("isInternal", "true");

        provider.authenticate(authToken("9876543210", "otp", details));

        verify(userService, never()).validateOtp(any());
    }

    @Test
    void authenticate_citizenOtpServiceFailure_returnsInvalidPassword() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        User citizen = SecurityTestFixtures.activeCitizen("9876543210", "pb");
        when(userService.getUniqueUser(any(), any(), eq(UserType.CITIZEN), any())).thenReturn(citizen);
        when(userService.validateOtp(any())).thenThrow(new ServiceCallException("otp down"));

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "9876543210", "bad", SecurityTestFixtures.authDetails("pb", "CITIZEN"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void authenticate_multiAccountSelection_validOtp_throwsMultipleUsersFound() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        userConfiguration.setCitizenMultiAccountSelectionEnabled(true);
        User first = SecurityTestFixtures.activeCitizen("9876543210", "pb");
        User second = first.toBuilder().uuid("uuid-2").username("user2").build();
        when(encryptionDecryptionUtil.encryptObject(any(), any(), eq(UserSearchCriteria.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findAll(any())).thenReturn(List.of(first, second));
        when(userService.validateOtp(any())).thenReturn(true);
        when(encryptionDecryptionUtil.decryptObject(any(), eq("UserSelf"), eq(User.class), any()))
                .thenReturn(List.of(first, second));

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "9876543210", "123456", SecurityTestFixtures.authDetails("pb", "CITIZEN"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(MultipleUsersFoundException.class)
                .extracting("userAccounts")
                .asList()
                .hasSize(2);
    }

    @Test
    void authenticate_multiAccountSelection_invalidOtp_throwsBadCredentials() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        userConfiguration.setCitizenMultiAccountSelectionEnabled(true);
        User first = SecurityTestFixtures.activeCitizen("9876543210", "pb");
        User second = first.toBuilder().uuid("uuid-2").build();
        when(encryptionDecryptionUtil.encryptObject(any(), any(), eq(UserSearchCriteria.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findAll(any())).thenReturn(List.of(first, second));
        when(userService.validateOtp(any())).thenReturn(false);

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "9876543210", "bad", SecurityTestFixtures.authDetails("pb", "CITIZEN"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void authenticate_multiAccountAllInactive_throwsBadCredentials() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        User inactive = SecurityTestFixtures.activeCitizen("9876543210", "pb").toBuilder().active(false).build();
        when(encryptionDecryptionUtil.encryptObject(any(), any(), eq(UserSearchCriteria.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findAll(any())).thenReturn(List.of(inactive, inactive.toBuilder().uuid("u2").build()));

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "9876543210", "otp", SecurityTestFixtures.authDetails("pb", "CITIZEN"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("inactive");
    }

    @Test
    void authenticate_multiAccountSelectionDisabled_selectsPrimaryByUsername() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        userConfiguration.setCitizenMultiAccountSelectionEnabled(false);
        User primary = SecurityTestFixtures.activeCitizen("9876543210", "pb");
        User alternate = primary.toBuilder().uuid("alt").username("other").build();
        when(encryptionDecryptionUtil.encryptObject(any(), any(), eq(UserSearchCriteria.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findAll(any())).thenReturn(List.of(alternate, primary));
        when(userService.validateOtp(any())).thenReturn(true);
        lenient().when(encryptionDecryptionUtil.decryptObject(any(), any(), eq(User.class), any()))
                .thenReturn(List.of(primary));

        Authentication auth = provider.authenticate(authToken(
                "9876543210", "123456", SecurityTestFixtures.authDetails("pb", "CITIZEN")));

        assertThat(((SecureUser) auth.getPrincipal()).getUsername()).isEqualTo("9876543210");
    }

    @Test
    void authenticate_primaryUsernameInactive_throwsInactive() {
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        userConfiguration.setCitizenMultiAccountSelectionEnabled(false);
        User inactivePrimary = SecurityTestFixtures.activeCitizen("9876543210", "pb")
                .toBuilder().active(false).build();
        User other = inactivePrimary.toBuilder().uuid("other").username("other").active(true).build();
        when(encryptionDecryptionUtil.encryptObject(any(), any(), eq(UserSearchCriteria.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findAll(any())).thenReturn(List.of(other, inactivePrimary));

        UsernamePasswordAuthenticationToken authenticationToken = authToken(
                "9876543210", "otp", SecurityTestFixtures.authDetails("pb", "CITIZEN"));
        assertThatThrownBy(() -> provider.authenticate(authenticationToken))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("inactive");
    }

    @Test
    void authenticate_detailsNotMap_defaultsUserTypeToCitizen() {
        User citizen = SecurityTestFixtures.activeCitizen("9876543210", "pb");
        when(userService.getUniqueUser(any(), any(), eq(UserType.CITIZEN), any())).thenReturn(citizen);
        when(userService.validateOtp(any())).thenReturn(true);
        userConfiguration.setCitizenLoginPasswordOtpEnabled(true);
        UsernamePasswordAuthenticationToken token =
                new UsernamePasswordAuthenticationToken("9876543210", "otp");
        Map<String, String> details = new HashMap<>();
        details.put("tenantId", "pb");
        token.setDetails(details);

        Authentication auth = provider.authenticate(token);

        assertThat(auth.getPrincipal()).isInstanceOf(SecureUser.class);
    }

    @Test
    void authenticate_invalidDetailsType_throwsBadCredentials() {
        UsernamePasswordAuthenticationToken token =
                new UsernamePasswordAuthenticationToken("user", "pwd");
        token.setDetails("not-a-map");

        assertThatThrownBy(() -> provider.authenticate(token))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void authenticate_decryptFailure_continuesWithEncryptedUser() {
        User user = SecurityTestFixtures.activeEmployee("emp", "pb");
        when(userService.getUniqueUser(any(), any(), any(), any())).thenReturn(user);
        when(passwordEncoder.matches("secret", user.getPassword())).thenReturn(true);
        when(encryptionDecryptionUtil.decryptObject(any(), eq("UserSelf"), eq(User.class), any()))
                .thenThrow(new RuntimeException("decrypt failed"));

        Authentication auth = provider.authenticate(
                authToken("emp", "secret", SecurityTestFixtures.authDetails("pb", "EMPLOYEE")));

        assertThat(auth.getPrincipal()).isInstanceOf(SecureUser.class);
    }

    @Test
    void authenticate_userWithPermanentAddress_mapsCity() {
        User user = SecurityTestFixtures.activeEmployee("emp", "pb").toBuilder()
                .permanentAddress(org.egov.user.domain.model.Address.builder().city("Amritsar").build())
                .build();
        when(userService.getUniqueUser(any(), any(), any(), any())).thenReturn(user);
        when(passwordEncoder.matches("secret", user.getPassword())).thenReturn(true);
        lenient().when(encryptionDecryptionUtil.decryptObject(any(), any(), eq(User.class), any()))
                .thenReturn(Collections.emptyList());

        Authentication auth = provider.authenticate(
                authToken("emp", "secret", SecurityTestFixtures.authDetails("pb", "EMPLOYEE")));

        SecureUser secureUser = (SecureUser) auth.getPrincipal();
        assertThat(secureUser.getUser().getPermanentCity()).isEqualTo("Amritsar");
    }

    private static UsernamePasswordAuthenticationToken authToken(
            String username, String password, Map<String, String> details) {
        UsernamePasswordAuthenticationToken token =
                new UsernamePasswordAuthenticationToken(username, password);
        token.setDetails(details);
        return token;
    }

    private static Map<String, String> detailsWithoutTenant(String userType) {
        Map<String, String> details = new HashMap<>();
        details.put("userType", userType);
        return details;
    }
}