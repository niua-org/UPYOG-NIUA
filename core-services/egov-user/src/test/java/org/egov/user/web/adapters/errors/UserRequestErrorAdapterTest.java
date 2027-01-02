package org.egov.user.web.adapters.errors;

import org.egov.common.contract.response.ErrorField;
import org.egov.common.contract.response.ErrorResponse;
import org.egov.user.domain.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserRequestErrorAdapterTest {

    @Mock
    private User user;

    private UserRequestErrorAdapter errorAdapter;

    @BeforeEach
    void before() {
        errorAdapter = new UserRequestErrorAdapter();
    }

    @Test
    void adapt_setsErrorWhenRolesMissing() {
        when(user.isRolesAbsent()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertNotNull(errorResponse);
        final List<ErrorField> errorFields = errorResponse.getError().getFields();
        assertEquals(1, errorFields.size());
        assertEquals("core-user.ROLES_MANDATORY", errorFields.get(0).getCode());
        assertEquals("roles", errorFields.get(0).getField());
        assertEquals("Role(s) is required", errorFields.get(0).getMessage());
    }

    @Test
    void adapt_setsErrorWhenTenantMissing() {
        when(user.isTenantIdAbsent()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertNotNull(errorResponse);
        final List<ErrorField> errorFields = errorResponse.getError().getFields();
        assertEquals(1, errorFields.size());
        assertEquals("core-user.TENANT_MANDATORY", errorFields.get(0).getCode());
        assertEquals("tenantId", errorFields.get(0).getField());
        assertEquals("Tenant is required", errorFields.get(0).getMessage());
    }

    @Test
    void adapt_setsErrorWhenOtpReferenceMissing() {
        when(user.isOtpReferenceAbsent()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertNotNull(errorResponse);
        final List<ErrorField> errorFields = errorResponse.getError().getFields();
        assertEquals(1, errorFields.size());
        assertEquals("core-user.OTP_REFERENCE_MANDATORY", errorFields.get(0).getCode());
        assertEquals("user.OtpReference", errorFields.get(0).getField());
        assertEquals("OTP Reference is required", errorFields.get(0).getMessage());
    }

    @Test
    void adapt_setsErrorWhenCorrespondenceAddressInvalid() {
        when(user.isCorrespondenceAddressInvalid()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertNotNull(errorResponse);
        final List<ErrorField> errorFields = errorResponse.getError().getFields();
        assertEquals(1, errorFields.size());
        assertEquals("core-user.CORRESPONDENCE_ADDRESS_INVALID", errorFields.get(0).getCode());
        assertEquals("user.correspondenceAddress", errorFields.get(0).getField());
        assertEquals("City max length (300), Address max length (300), PinCode max length(10)", errorFields.get(0).getMessage());
    }

    @Test
    void adapt_setsErrorWhenPermanentAddressInvalid() {
        when(user.isPermanentAddressInvalid()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertNotNull(errorResponse);
        final List<ErrorField> errorFields = errorResponse.getError().getFields();
        assertEquals(1, errorFields.size());
        assertEquals("core-user.PERMANENT_ADDRESS_INVALID", errorFields.get(0).getCode());
        assertEquals("user.permanentAddress", errorFields.get(0).getField());
        assertEquals("City max length (300), Address max length (300), PinCode max length(10)", errorFields.get(0).getMessage());
    }

    @Test
    void adapt_setsErrorWhenTypeMissing() {
        when(user.isTypeAbsent()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertEquals("core-user.002", singleField(errorResponse).getCode());
        assertEquals("User.type", singleField(errorResponse).getField());
    }

    @Test
    void adapt_setsErrorWhenMobileMissing() {
        when(user.isMobileNumberAbsent()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertEquals("core-user.004", singleField(errorResponse).getCode());
        assertEquals("User.mobile", singleField(errorResponse).getField());
    }

    @Test
    void adapt_setsErrorWhenNameMissing() {
        when(user.isNameAbsent()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertEquals("core-user.005", singleField(errorResponse).getCode());
        assertEquals("User.name", singleField(errorResponse).getField());
    }

    @Test
    void adapt_setsErrorWhenUsernameMissing() {
        when(user.isUsernameAbsent()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertEquals("core-user.005", singleField(errorResponse).getCode());
        assertEquals("User.username", singleField(errorResponse).getField());
    }

    @Test
    void adapt_noErrorsWhenModelValid() {
        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertNotNull(errorResponse);
        final List<ErrorField> errorFields = errorResponse.getError().getFields();
        assertEquals(0, errorFields.size());
    }

    private static ErrorField singleField(ErrorResponse errorResponse) {
        final List<ErrorField> errorFields = errorResponse.getError().getFields();
        assertEquals(1, errorFields.size());
        return errorFields.get(0);
    }
}