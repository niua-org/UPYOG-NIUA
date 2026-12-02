package org.upyog.family.domain.service;

import org.upyog.family.web.contract.AadhaarHofCheckRequest;
import org.upyog.family.web.contract.AadhaarHofCheckResponse;
import org.upyog.family.web.contract.family.FamilyProfileResponse;
import org.upyog.family.web.contract.family.FamilyProfileSearchRequest;

/**
 * Service interface for aggregated family profile search (combining family membership,
 * declared member assets, and {@code egov-user} demographics/documents) and Aadhaar-based
 * Head of Family (HoF) verification.
 */
public interface FamilyProfileService {

    /**
     * Retrieves an aggregated family unit view with enriched citizen demographics,
     * KYC documents, addresses, and declared member assets, subject to strict role,
     * tenant, and data-minimization access controls.
     *
     * @param request search request containing {@code RequestInfo}, {@code familyId}, and optional {@code tenantId}
     * @return aggregated {@link FamilyProfileResponse}
     */
    FamilyProfileResponse searchFamilyProfile(FamilyProfileSearchRequest request);

    /**
     * Verifies whether a citizen identified by a 12-digit Aadhaar number exists in {@code egov-user},
     * is active, and is the designated Head of Family (HoF) in {@code upyog-family-service}.
     *
     * @param request verification request containing Aadhaar number and optional tenant
     * @return {@link AadhaarHofCheckResponse} with masked Aadhaar and self-only PII gating
     */
    AadhaarHofCheckResponse checkAadhaarHof(AadhaarHofCheckRequest request);
}
