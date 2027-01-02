package org.upyog.family.persistence.repository;

import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyLineage;
import org.upyog.family.web.contract.FamilySearchCriteria;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises default methods on repository and master-data interfaces for JaCoCo branch coverage.
 */
class RepositoryInterfaceDefaultsTest {

    @Test
    void familyRepository_findByFamilyIdAndTenantId_usesSearch() {
        FamilyRepository repository = new FamilyRepository() {
            @Override
            public Family save(Family family) {
                return family;
            }

            @Override
            public Family update(Family family) {
                return family;
            }

            @Override
            public List<Family> search(FamilySearchCriteria criteria) {
                return List.of(Family.builder().familyId(criteria.getFamilyId()).tenantId(criteria.getTenantId()).build());
            }

            @Override
            public List<String> findActiveFamilyIdsByMemberUuid(String userUuid) {
                return List.of();
            }

            @Override
            public void saveLineage(FamilyLineage lineage) {
                // no-op stub for interface default coverage
            }

            @Override
            public List<FamilyLineage> findLineageByFamilyId(String familyId) {
                return List.of();
            }
        };

        assertTrue(repository.findByFamilyIdAndTenantId("", "t").isEmpty());
        assertTrue(repository.findByFamilyIdAndTenantId("f1", "").isEmpty());
        Optional<Family> found = repository.findByFamilyIdAndTenantId("f1", "t1");
        assertTrue(found.isPresent());
        assertEquals("f1", found.get().getFamilyId());
    }

    @Test
    void userClient_defaultMethods_returnSafeFallbacks() {
        UserClient client = new UserClient() {
            @Override
            public Map<String, CitizenProfile> searchUsersByUuids(List<String> uuids, RequestInfo requestInfo) {
                return Map.of("u1", CitizenProfile.builder().uuid("u1").name("Test").build());
            }

            @Override
            public List<CitizenProfile> searchUsersByMobile(String mobileNumber, String tenantId, RequestInfo requestInfo) {
                return List.of();
            }

            @Override
            public CitizenProfile createCitizenProfile(CitizenProfile profile, RequestInfo requestInfo) {
                return profile;
            }

            @Override
            public CitizenProfile validateCallerIsVerified(RequestInfo requestInfo) {
                return null;
            }

            @Override
            public CitizenProfile validateUserIsVerified(String userUuid, RequestInfo requestInfo) {
                return null;
            }

            @Override
            public boolean validatePropertyConsentToken(String propertyId, String consentToken, RequestInfo requestInfo) {
                return false;
            }
        };

        assertNull(client.updateCitizenProfile(CitizenProfile.builder().build(), "t", RequestInfo.builder().build()));
        assertEquals("u1", client.searchFullProfilesByUuids(List.of("u1"), "t", RequestInfo.builder().build()).get("u1").getUuid());
        assertNull(client.searchUserByAadhaar("955132249459", "t", RequestInfo.builder().build()));
        assertNotNull(client.loginV2(Map.of()));
    }

    @Test
    void requesterDxClient_defaultMethods_delegateOrNoOp() {
        RequesterDxClient client = new RequesterDxClient() {
            @Override
            public boolean verifyConsentToken(String consentToken, String memberUuidOrAadhaar, String familyId,
                                              String tenantId, RequestInfo requestInfo) {
                return "ok".equals(consentToken);
            }
        };

        assertTrue(client.verifyConsentToken("ok", "t", RequestInfo.builder().build()));
        assertFalse(client.verifyConsentToken("bad", "t", RequestInfo.builder().build()));
        client.registerConsentToken("tok", "f1");
        client.registerConsentToken("tok", "f1", "u1");
    }

    @Test
    void familyMasterDataService_defaultValidators_areNoOps() {
        FamilyMasterDataService service = new FamilyMasterDataService() {
            @Override
            public Set<String> getAllowedRelationships(RequestInfo requestInfo, String tenantId) {
                return Set.of();
            }

            @Override
            public void validateRelationship(RequestInfo requestInfo, String tenantId, String relationship) {
                // no-op stub for interface default coverage
            }

            @Override
            public Set<String> getAllowedCategories(RequestInfo requestInfo, String tenantId) {
                return Set.of();
            }

            @Override
            public void validateCategory(RequestInfo requestInfo, String tenantId, String category) {
                // no-op stub for interface default coverage
            }

            @Override
            public Set<String> getAllowedOccupations(RequestInfo requestInfo, String tenantId) {
                return Set.of();
            }

            @Override
            public void validateOccupation(RequestInfo requestInfo, String tenantId, String occupation) {
                // no-op stub for interface default coverage
            }

            @Override
            public Set<String> getAllowedIncomeSources(RequestInfo requestInfo, String tenantId) {
                return Set.of();
            }

            @Override
            public void validateIncomeSource(RequestInfo requestInfo, String tenantId, String sourceOfIncome) {
                // no-op stub for interface default coverage
            }

            @Override
            public Set<String> getAllowedPropertyTypes(RequestInfo requestInfo, String tenantId) {
                return Set.of();
            }

            @Override
            public void validatePropertyType(RequestInfo requestInfo, String tenantId, String propertyType) {
                // no-op stub for interface default coverage
            }

            @Override
            public Set<String> getAllowedPropertyUsages(RequestInfo requestInfo, String tenantId) {
                return Set.of();
            }

            @Override
            public void validatePropertyUsage(RequestInfo requestInfo, String tenantId, String propertyUsage) {
                // no-op stub for interface default coverage
            }

            @Override
            public Set<String> getAllowedOwnershipTypes(RequestInfo requestInfo, String tenantId) {
                return Set.of();
            }

            @Override
            public void validateOwnershipType(RequestInfo requestInfo, String tenantId, String ownershipType) {
                // no-op stub for interface default coverage
            }

            @Override
            public void clearCache() {
                // no-op stub for interface default coverage
            }

            @Override
            public Set<String> refreshCache(RequestInfo requestInfo, String tenantId) {
                return Set.of();
            }
        };

        RequestInfo requestInfo = RequestInfo.builder().apiId("rainmaker").build();
        service.validateMaritalStatus(requestInfo, "t", "MARRIED");
        service.validateEducationQualification(requestInfo, "t", "GRAD");
        service.validateLandUnit(requestInfo, "t", "ACRE");
        service.validateDistrict(requestInfo, "t", "DIST");
        service.validateDisabilityType(requestInfo, "t", "NONE");
        service.validateHouseholdPropertyOwnership(requestInfo, "t", "OWNED");
        service.validateElectricityConsumerSource(requestInfo, "t", "GRID");
        service.validateVehicleType(requestInfo, "t", "CAR");
        service.validateFuelType(requestInfo, "t", "PETROL");
    }
}