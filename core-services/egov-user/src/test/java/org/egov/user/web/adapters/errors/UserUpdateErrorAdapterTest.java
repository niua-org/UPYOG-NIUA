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
class UserUpdateErrorAdapterTest {

    @Mock
    private User user;

    private UserUpdateErrorAdapter errorAdapter;

    @BeforeEach
    void before() {
        errorAdapter = new UserUpdateErrorAdapter();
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
    void adapt_setsErrorWhenPermanentAddressInvalid() {
        when(user.isPermanentAddressInvalid()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertEquals(1, errorResponse.getError().getFields().size());
        assertEquals("core-user.PERMANENT_ADDRESS_INVALID", errorResponse.getError().getFields().get(0).getCode());
    }

    @Test
    void adapt_setsErrorWhenCorrespondenceAddressInvalid() {
        when(user.isCorrespondenceAddressInvalid()).thenReturn(true);

        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertEquals(1, errorResponse.getError().getFields().size());
        assertEquals("core-user.CORRESPONDENCE_ADDRESS_INVALID", errorResponse.getError().getFields().get(0).getCode());
    }

    @Test
    void adapt_noErrorsWhenModelValid() {
        final ErrorResponse errorResponse = errorAdapter.adapt(user);

        assertNotNull(errorResponse);
        final List<ErrorField> errorFields = errorResponse.getError().getFields();
        assertEquals(0, errorFields.size());
    }
}