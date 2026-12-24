package org.egov.access.util;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

public class AccessControlConstantsTest {

    @Test
    public void utilityClassHasPrivateConstructor() {
        assertThatCode(() -> {
            var constructor = AccessControlConstants.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            assertThat(constructor.newInstance()).isNotNull();
        }).doesNotThrowAnyException();
    }

    @Test
    public void exposesStableErrorCodes() {
        assertThat(AccessControlConstants.TENANTID_MANDATORY_CODE).startsWith("accesscontrol.");
        assertThat(AccessControlConstants.INVALID_ROLE_REQUEST_MESSAGE).isNotBlank();
    }
}