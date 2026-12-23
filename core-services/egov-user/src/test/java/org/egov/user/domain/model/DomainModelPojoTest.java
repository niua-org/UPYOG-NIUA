package org.egov.user.domain.model;

import org.egov.user.domain.model.enums.AddressType;
import org.egov.user.web.contract.auth.Role;
import org.egov.user.web.contract.auth.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DomainModelPojoTest {

    @Test
    void updateResponse_getters() {
        UpdateRequest updateRequest = UpdateRequest.builder().userName("u").build();
        UpdateResponse response = new UpdateResponse(null, List.of(updateRequest));
        assertThat(response.getUser()).hasSize(1);
    }

    @Test
    void email_builderAndDataMethods() {
        Email email = Email.builder()
                .emailTo(Set.of("a@b.com"))
                .subject("Hi")
                .body("Body")
                .isHTML(true)
                .build();

        assertEquals("Hi", email.getSubject());
        assertTrue(email.isHTML());
        assertTrue(email.isHTML());
    }

    @Test
    void tokenModels_builderRoundTrip() {
        TokenReq tokenReq = TokenReq.builder().code("c").module("m").build();
        assertEquals("c", tokenReq.getCode());

        TokenRequest tokenRequest = TokenRequest.builder().tokenReq(tokenReq).build();
        assertEquals("m", tokenRequest.getTokenReq().getModule());

        TokenWrapper wrapper = new TokenWrapper();
        wrapper.setAccessToken("at");
        assertEquals("at", wrapper.getAccessToken());
    }

    @Test
    void smsAndEmailRequest_pojoMethods() {
        SMSRequest sms = new SMSRequest("9999999999", "msg");
        assertEquals("msg", sms.getMessage());

        Email email = Email.builder().subject("sub").build();
        EmailRequest emailRequest = EmailRequest.builder().email(email).build();
        assertEquals("sub", emailRequest.getEmail().getSubject());
    }

    @Test
    void addressSearchCriteria_builderAliases() {
        AddressSearchCriteria criteria = AddressSearchCriteria.builder()
                .userUuid("uuid-1")
                .status(" ACTIVE ")
                .tenantId("pb")
                .addressType(AddressType.PERMANENT)
                .build();

        assertEquals("uuid-1", criteria.getUserUuid());
        assertEquals("active", criteria.getStatus());
        criteria.setUserUuid("uuid-2");
        assertEquals("uuid-2", criteria.getUuid());
    }

    @Test
    void userDetail_holdsSecureUserAndActions() {
        User authUser = User.builder().userName("user").active(true).build();
        SecureUser secureUser = new SecureUser(authUser);
        Action action = Action.builder().name("SEARCH").url("/search").build();
        UserDetail detail = new UserDetail(secureUser, List.of(action));

        assertEquals("user", detail.getSecureUser().getUsername());
        assertEquals(1, detail.getActions().size());
    }

    @Test
    void secureUser_wrapsAuthUser() {
        User authUser = User.builder().userName("alice").tenantId("pb").active(true).build();
        Role role = new Role();
        role.setCode("CITIZEN");
        authUser.setRoles(Set.of(role));

        SecureUser secureUser = new SecureUser(authUser);

        assertEquals("alice", secureUser.getUsername());
        assertEquals("pb", secureUser.getTenantId());
        assertTrue(secureUser.isEnabled());
        assertThat(secureUser.getAuthorities()).hasSize(1);
        assertEquals(List.of("CITIZEN"), secureUser.getRoleCodes());
    }

    @Test
    void secureUser_nullUser_throws() {
        assertThrows(UsernameNotFoundException.class, () -> new SecureUser(null));
    }

    @Test
    void secureUser_nullRoles_yieldsEmptyAuthorities() {
        User authUser = User.builder().userName("bob").active(false).build();

        SecureUser secureUser = new SecureUser(authUser);

        assertThat(secureUser.getAuthorities()).isEmpty();
        assertFalse(secureUser.isAccountNonLocked());
        assertThat(secureUser.getRoleCodes()).isEmpty();
    }
}