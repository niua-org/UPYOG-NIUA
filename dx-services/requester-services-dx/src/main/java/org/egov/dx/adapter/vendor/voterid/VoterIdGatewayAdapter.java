package org.egov.dx.adapter.vendor.voterid;

import org.egov.dx.adapter.vendor.dto.VendorVoterIdVerificationRequest;
import org.egov.dx.adapter.vendor.dto.VendorVoterIdVerificationResponse;

/**
 * Port interface (DIP abstraction) for Voter ID (EPIC) verification gateway providers.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
public interface VoterIdGatewayAdapter {

    /**
     * Verifies the supplied Voter ID (EPIC) number against the ECI gateway or mock provider.
     *
     * @param request vendor Voter ID verification request payload
     * @return vendor verification response
     */
    VendorVoterIdVerificationResponse verifyVoterId(VendorVoterIdVerificationRequest request);
}
