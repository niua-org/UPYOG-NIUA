package org.upyog.family.persistence.repository;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.FamilyMember;

import java.util.List;
import java.util.Map;

/**
 * Client interface communicating with UPYOG user services to validate and enrich citizen profiles.
 * Follows Dependency Inversion Principle (DIP).
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
public interface UserClient {

    /**
     * Queries the UPYOG user service to retrieve citizen profiles by a list of citizen UUIDs.
     *
     * @param uuids list of citizen user UUIDs
     * @param requestInfo UPYOG request context envelope
     * @return map of citizen UUID to CitizenProfile object
     */
    Map<String, CitizenProfile> searchUsersByUuids(List<String> uuids, RequestInfo requestInfo);

    /**
     * Searches citizen profiles in the UPYOG user registry by 10-digit mobile number and tenant.
     *
     * @param mobileNumber citizen mobile number
     * @param tenantId tenant identifier
     * @param requestInfo UPYOG request context envelope
     * @return list of matching CitizenProfile objects
     */
    List<CitizenProfile> searchUsersByMobile(String mobileNumber, String tenantId, RequestInfo requestInfo);

    /**
     * Provisions a new citizen profile in the UPYOG user registry for a newly added family member.
     *
     * @param profile citizen profile attributes
     * @param requestInfo UPYOG request context envelope
     * @return created or local CitizenProfile instance with populated UUID
     */
    CitizenProfile createCitizenProfile(CitizenProfile profile, RequestInfo requestInfo);

    /**
     * Validates that the authenticated caller is verified in the user database.
     * Bypasses internal system users (e.g. SYSTEM_USER) and official employees.
     *
     * @param requestInfo UPYOG request context envelope
     * @return CitizenProfile if resolved, or null if system/employee bypass
     * @throws org.egov.tracer.model.CustomException if caller is unauthenticated, not found, or not identity-verified
     */
    CitizenProfile validateCallerIsVerified(RequestInfo requestInfo);

    /**
     * Validates that the specified user UUID is identity-verified in the user database.
     *
     * @param userUuid citizen user UUID
     * @param requestInfo UPYOG request context envelope
     * @return CitizenProfile of the verified user
     * @throws CustomException if user is not found or not identity-verified
     */
    CitizenProfile validateUserIsVerified(String userUuid, RequestInfo requestInfo);

    /**
     * Synchronizes family member demographic profiles and asset declarations (properties, income,
     * vehicles, attached documents) to the core UPYOG registry in {@code egov-user}.
     *
     * @param members list of family members with asset declarations
     * @param tenantId tenant identifier
     * @param requestInfo UPYOG request context envelope
     * @return true if synchronization succeeded, false otherwise
     */
    boolean syncMemberAssets(List<FamilyMember> members, String tenantId, RequestInfo requestInfo);

    /**
     * Validates an urban property consent token against the user service.
     *
     * @param propertyId municipal property identifier
     * @param consentToken OTP-verified consent token
     * @param requestInfo platform request context
     * @return true if valid and unexpired
     */
    boolean validatePropertyConsentToken(String propertyId, String consentToken, RequestInfo requestInfo);

    /**
     * Persists a citizen document attachment via {@code egov-user} document endpoint.
     *
     * @param document    document metadata and filestoreId
     * @param userUuid    owning citizen UUID
     * @param tenantId    tenant identifier
     * @param requestInfo request context envelope
     * @return created document with assigned ID, or null if persistence failed/skipped
     */
    default org.upyog.family.web.contract.UserDocument createDocument(org.upyog.family.web.contract.UserDocument document,
                                                                      String userUuid, String tenantId,
                                                                      RequestInfo requestInfo) {
        return null;
    }

    /**
     * Batch-fetches citizen documents by their IDs from {@code egov-user} document search endpoint.
     *
     * @param documentIds list of document IDs
     * @param tenantId    optional tenant identifier
     * @param requestInfo request context envelope
     * @return map of document ID to UserDocument
     */
    default Map<String, org.upyog.family.web.contract.UserDocument> searchDocumentsByIds(List<String> documentIds,
                                                                                         String tenantId,
                                                                                         RequestInfo requestInfo) {
        return java.util.Collections.emptyMap();
    }

    /**
     * Batch-fetches complete citizen profiles (demographics, postal addresses, and KYC documents)
     * from {@code egov-user} for the specified citizen UUIDs.
     *
     * @param uuids       list of citizen user UUIDs
     * @param tenantId    optional tenant identifier scoping the lookup
     * @param requestInfo request context envelope
     * @return map of citizen UUID to enriched {@link CitizenProfile}
     */
    default Map<String, CitizenProfile> searchFullProfilesByUuids(List<String> uuids,
                                                                  String tenantId,
                                                                  RequestInfo requestInfo) {
        return searchUsersByUuids(uuids, requestInfo);
    }

    /**
     * Resolves an existing citizen profile from {@code egov-user} by 12-digit Aadhaar number.
     *
     * @param aadhaarNumber normalized 12-digit Aadhaar number
     * @param tenantId      state/tenant identifier
     * @param requestInfo   request context envelope
     * @return matched {@link CitizenProfile} or {@code null} if not found
     */
    default CitizenProfile searchUserByAadhaar(String aadhaarNumber, String tenantId, RequestInfo requestInfo) {
        return null;
    }

    /**
     * Authenticates a citizen via {@code egov-user} V2 login endpoint ({@code /users/v2/_login}).
     *
     * @param loginRequest login request payload forwarded to {@code egov-user}
     * @return raw response envelope from {@code egov-user} containing OAuth tokens and citizen details
     */
    default java.util.Map<String, Object> loginV2(java.util.Map<String, Object> loginRequest) {
        return java.util.Collections.emptyMap();
    }
}
