package org.egov.user.web.adapters.errors;

import org.egov.common.contract.response.ErrorResponse;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserSearchCriteria;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RemainingErrorHandlersTest {

    @Test
    void otpValidationErrorAdapter_returnsPendingMessage() {
        ErrorResponse response = new OtpValidationErrorAdapter().adapt(null);
        assertThat(response.getError().getFields()).hasSize(1);
        assertThat(response.getError().getFields().get(0).getCode()).isEqualTo("core-user.006");
    }

    @Test
    void duplicateUserNameErrorHandler_returnsDuplicateField() {
        ErrorResponse response = new DuplicateUserNameErrorHandler().adapt(User.builder().build());
        assertThat(response.getError().getMessage()).contains("already exists");
    }

    @Test
    void invalidAccessTokenErrorHandler_returnsTokenField() {
        ErrorResponse response = new InvalidAccessTokenErrorHandler().adapt();
        assertThat(response.getError().getFields().get(0).getField()).isEqualTo("access_token");
    }

    @Test
    void userNotFoundErrorHandler_returnsNotFoundField() {
        ErrorResponse response = new UserNotFoundErrorHandler().adapt(null);
        assertThat(response.getError().getCode()).isEqualTo(400);
    }

    @Test
    void userNameNotValidErrorHandler_returnsValidationField() {
        ErrorResponse response = new UserNameNotValidErrorHandler().adapt(null);
        assertThat(response.getError().getFields()).isNotEmpty();
    }

    @Test
    void invalidOtpErrorHandler_returnsOtpField() {
        ErrorResponse response = new InvalidOtpErrorHandler().adapt("bad-otp");
        assertThat(response.getError().getFields().get(0).getField()).isEqualTo("User.OtpReference");
    }

    @Test
    void invalidUserSearchRequestErrorHandler_returnsError() {
        ErrorResponse response = new InvalidUserSearchRequestErrorHandler()
                .adapt(UserSearchCriteria.builder().build());
        assertThat(response.getError()).isNotNull();
    }

    @Test
    void atleastOneRoleCodeErrorHandler_returnsRoleField() {
        ErrorResponse response = new AtleastOneRoleCodeErrorHandler().adapt();
        assertThat(response.getError().getFields().get(0).getField()).isEqualTo("roles");
    }

    @Test
    void userDetailsErrorHandler_returnsError() {
        ErrorResponse response = new UserDetailsErrorHandler().adapt(null);
        assertThat(response.getError().getMessage()).isNotBlank();
    }

    @Test
    void userInvalidUpdatePasswordRequest_returnsError() {
        ErrorResponse response = new UserInvalidUpdatePasswordRequest().adapt(null);
        assertThat(response.getError().getFields()).isNotEmpty();
    }

    @Test
    void userUpdateErrorAdapter_missingTenant_collectsFieldError() {
        User user = User.builder().username("alice").build();
        ErrorResponse response = new UserUpdateErrorAdapter().adapt(user);
        assertThat(response.getError().getFields())
                .anyMatch(field -> "tenantId".equals(field.getField()));
    }

    @Test
    void userRequestErrorAdapter_missingRoles_collectsFieldError() {
        User user = User.builder()
                .username("alice")
                .name("Alice")
                .mobileNumber("9876543210")
                .tenantId("pb")
                .type(org.egov.user.domain.model.enums.UserType.CITIZEN)
                .build();
        ErrorResponse response = new UserRequestErrorAdapter().adapt(user);
        assertThat(response.getError().getFields())
                .anyMatch(field -> "roles".equals(field.getField()));
    }
}