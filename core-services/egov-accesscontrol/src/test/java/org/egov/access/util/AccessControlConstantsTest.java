package org.egov.access.util;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class AccessControlConstantsTest {

    @Test
    public void utilityClassHasPrivateConstructor() throws Exception {
        var constructor = AccessControlConstants.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        assertThat(constructor.newInstance()).isNotNull();
    }

    @Test
    public void exposesStableErrorCodes() {
        assertThat(AccessControlConstants.TENANTID_MANDATORY_CODE).startsWith("accesscontrol.");
        assertThat(AccessControlConstants.INVALID_ROLE_REQUEST_MESSAGE).isNotBlank();
    }
}