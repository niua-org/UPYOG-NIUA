package org.egov.dx.adapter;

import org.egov.dx.adapter.vendor.dto.VendorVoterIdVerificationRequest;
import org.egov.dx.adapter.vendor.voterid.impl.EciVoterIdGatewayAdapter;
import org.egov.dx.util.Configurations;
import org.egov.dx.util.VoterIdConstants;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for {@link EciVoterIdGatewayAdapter} configuration validation guards.
 */
class EciVoterIdGatewayAdapterTest {

    /** Verifies missing connect timeout rejects adapter construction. */
    @Test
    void testConstructor_MissingConnectTimeout_ThrowsCustomException() {
        Configurations config = mock(Configurations.class);
        when(config.getVoterIdVerificationConnectTimeout()).thenReturn(null);

        CustomException ce = assertThrows(CustomException.class, () -> new EciVoterIdGatewayAdapter(config));
        assertEquals(VoterIdConstants.ERR_CODE_INVALID_REQUEST, ce.getCode());
    }

    /** Verifies blank base URL rejects adapter construction. */
    @Test
    void testConstructor_MissingBaseUrl_ThrowsCustomException() {
        Configurations config = mock(Configurations.class);
        when(config.getVoterIdVerificationConnectTimeout()).thenReturn(5000);
        when(config.getVoterIdVerificationReadTimeout()).thenReturn(10000);
        when(config.getVoterIdVerificationBaseUrl()).thenReturn("");

        CustomException ce = assertThrows(CustomException.class, () -> new EciVoterIdGatewayAdapter(config));
        assertEquals(VoterIdConstants.ERR_CODE_INVALID_REQUEST, ce.getCode());
    }

    /** Verifies missing API key rejects live gateway calls. */
    @Test
    void testVerifyVoterId_MissingApiKey_ThrowsCustomException() {
        Configurations config = mock(Configurations.class);
        when(config.getVoterIdVerificationConnectTimeout()).thenReturn(5000);
        when(config.getVoterIdVerificationReadTimeout()).thenReturn(10000);
        when(config.getVoterIdVerificationBaseUrl()).thenReturn("https://api.sandbox.co.in/");
        when(config.getVoterIdVerificationPath()).thenReturn("kyc/voter-id/verify");
        when(config.getVoterIdVerificationApiKey()).thenReturn("");

        EciVoterIdGatewayAdapter adapter = new EciVoterIdGatewayAdapter(config);

        CustomException ce = assertThrows(CustomException.class,
                () -> adapter.verifyVoterId(VendorVoterIdVerificationRequest.builder().epicNumber("ABC1234567").build()));
        assertEquals(VoterIdConstants.ERR_CODE_INVALID_REQUEST, ce.getCode());
    }
}
