package org.egov.user.domain.exception;

import org.egov.user.domain.model.LoggedInUserUpdatePasswordRequest;
import org.egov.user.domain.model.NonLoggedInUserUpdatePasswordRequest;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserSearchCriteria;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class DomainExceptionTest {

    @Test
    void userNotFoundException_carriesCriteria() {
        UserSearchCriteria criteria = UserSearchCriteria.builder().tenantId("pb").build();
        UserNotFoundException ex = new UserNotFoundException(criteria);

        assertSame(criteria, ex.getUserSearchCriteria());
        assertNotNull(ex.getMessage());
    }

    @Test
    void userCreateAndUpdateExceptions_retainUser() {
        User user = User.builder().tenantId("pb").build();
        assertSame(user, new InvalidUserCreateException(user).getUser());
        assertSame(user, new InvalidUserUpdateException(user).getUser());
    }

    @Test
    void passwordAndOtpExceptions() {
        LoggedInUserUpdatePasswordRequest loggedIn = LoggedInUserUpdatePasswordRequest.builder().userName("u").build();
        assertSame(loggedIn, new InvalidLoggedInUserUpdatePasswordRequestException(loggedIn).getRequest());

        NonLoggedInUserUpdatePasswordRequest nonLoggedIn =
                NonLoggedInUserUpdatePasswordRequest.builder().userName("u").build();
        assertSame(nonLoggedIn, new InvalidNonLoggedInUserUpdatePasswordRequestException(nonLoggedIn).getModel());

        assertEquals("bad", new InvalidOtpException("bad").getErrorMessage());
        assertNotNull(new InvalidUpdatePasswordRequestException());
    }

    @Test
    void miscDomainExceptions() {
        UserSearchCriteria criteria = UserSearchCriteria.builder().userName("dup").build();
        assertEquals("ROLE", new InvalidRoleCodeException("ROLE").getRoleCode());
        assertNotNull(new InvalidUserSearchCriteriaException(criteria).getSearchCriteria());
        assertNotNull(new InvalidAccessTokenException().getMessage());
        assertNotNull(new PasswordMismatchException("mismatch").getMessage());
        assertNotNull(new UserIdMandatoryException());
        assertNotNull(new UserNameNotValidException());
        assertNotNull(new UserProfileUpdateDeniedException());
        assertNotNull(new OtpValidationPendingException());
        assertNotNull(new AtleastOneRoleCodeException());
        assertSame(criteria, new DuplicateUserNameException(criteria).getUserSearchCriteria());
        assertNotNull(new UserDetailsException().getMessage());
        assertNotNull(new TenantIdMandatoryException());
        assertNotNull(new MultipleUsersFoundException("9999999999", Collections.emptyList()).getMobileNumber());
    }
}