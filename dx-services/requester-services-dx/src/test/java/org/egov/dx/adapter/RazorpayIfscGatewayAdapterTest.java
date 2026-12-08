package org.egov.dx.adapter;

import org.egov.dx.adapter.vendor.ifsc.impl.RazorpayIfscGatewayAdapter;
import org.egov.dx.util.Configurations;
import org.egov.dx.util.IfscConstants;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for {@link RazorpayIfscGatewayAdapter} configuration validation guards.
 */
class RazorpayIfscGatewayAdapterTest {

    /** Verifies missing connect timeout rejects adapter construction. */
    @Test
    void testConstructor_MissingConnectTimeout_ThrowsCustomException() {
        Configurations config = mock(Configurations.class);
        when(config.getIfscVerificationConnectTimeout()).thenReturn(null);

        CustomException ce = assertThrows(CustomException.class, () -> new RazorpayIfscGatewayAdapter(config));
        assertEquals(IfscConstants.ERR_CODE_INVALID_REQUEST, ce.getCode());
    }

    /** Verifies blank base URL rejects adapter construction. */
    @Test
    void testConstructor_MissingBaseUrl_ThrowsCustomException() {
        Configurations config = mock(Configurations.class);
        when(config.getIfscVerificationConnectTimeout()).thenReturn(5000);
        when(config.getIfscVerificationReadTimeout()).thenReturn(10000);
        when(config.getIfscVerificationBaseUrl()).thenReturn("");

        CustomException ce = assertThrows(CustomException.class, () -> new RazorpayIfscGatewayAdapter(config));
        assertEquals(IfscConstants.ERR_CODE_INVALID_REQUEST, ce.getCode());
    }

    /** Verifies missing URI path rejects live lookup invocation. */
    @Test
    void testLookupIfsc_MissingPath_ThrowsCustomException() {
        Configurations config = mock(Configurations.class);
        when(config.getIfscVerificationConnectTimeout()).thenReturn(5000);
        when(config.getIfscVerificationReadTimeout()).thenReturn(10000);
        when(config.getIfscVerificationBaseUrl()).thenReturn("https://ifsc.razorpay.com/");
        when(config.getIfscVerificationPath()).thenReturn(null);

        RazorpayIfscGatewayAdapter adapter = new RazorpayIfscGatewayAdapter(config);

        CustomException ce = assertThrows(CustomException.class, () -> adapter.lookupIfsc("SBIN0000691"));
        assertEquals(IfscConstants.ERR_CODE_INVALID_REQUEST, ce.getCode());
    }
}
