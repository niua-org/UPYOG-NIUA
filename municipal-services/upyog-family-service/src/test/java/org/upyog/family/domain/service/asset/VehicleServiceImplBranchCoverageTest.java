package org.upyog.family.domain.service.asset;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.asset.UserVehicle;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.persistence.repository.UserVehicleRepository;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.asset.VehicleRequest;
import org.upyog.family.web.contract.asset.VehicleSearchCriteria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VehicleServiceImplBranchCoverageTest {

    @Mock private UserVehicleRepository vehicleRepository;
    @Mock private UserClient userClient;

    private VehicleServiceImpl service;
    private RequestInfo requestInfo;

    @BeforeEach
    void setUp() {
        FamilyConfiguration cfg = FamilyConfiguration.builder()
                .assetPrivilegedRoles("EMPLOYEE")
                .stateLevelTenantId("pg")
                .build();
        AssetAuthorizationService auth = new AssetAuthorizationService(userClient, null, cfg, null);
        lenient().when(userClient.searchUsersByUuids(any(), any()))
                .thenReturn(java.util.Collections.singletonMap("citizen-1",
                        CitizenProfile.builder().uuid("citizen-1").build()));
        service = new VehicleServiceImpl(vehicleRepository, auth);
        requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        lenient().doNothing().when(vehicleRepository).saveVehicle(any());
    }

    @Test
    void createVehicle_alreadyRegisteredToOtherUser() {
        UserVehicle veh = UserVehicle.builder()
                .vehicleNumber("DL01AB1234")
                .vehicleType("CAR")
                .tenantId("pg.citya")
                .build();
        when(vehicleRepository.findActiveOwnerByVehicleNumber("DL01AB1234")).thenReturn("other-user");
        VehicleRequest req = VehicleRequest.builder().requestInfo(requestInfo).vehicle(veh).build();
        assertThrows(CustomException.class, () -> service.createVehicle(req));
    }

    @Test
    void createVehicle_reusesExistingIdForSameUser() {
        UserVehicle veh = UserVehicle.builder()
                .vehicleNumber("DL01AB1234")
                .vehicleType("CAR")
                .tenantId("pg.citya")
                .build();
        when(vehicleRepository.findActiveOwnerByVehicleNumber(anyString())).thenReturn(null);
        when(vehicleRepository.findVehicleIdByUserAndNumber("citizen-1", "DL01AB1234")).thenReturn("veh-existing");
        VehicleRequest req = VehicleRequest.builder().requestInfo(requestInfo).vehicle(veh).build();
        UserVehicle saved = service.createVehicle(req);
        assertEquals("veh-existing", saved.getId());
        assertEquals(AssetConstants.STATUS_ACTIVE_UPPERCASE, saved.getStatus());
    }

    @Test
    void updateVehicle_numberConflictAndRcDocument() {
        UserVehicle existing = UserVehicle.builder()
                .id("v1")
                .userUuid("citizen-1")
                .tenantId("pg.citya")
                .vehicleNumber("OLD")
                .vehicleType("CAR")
                .build();
        when(vehicleRepository.findVehicleById("v1")).thenReturn(existing);
        when(vehicleRepository.findActiveOwnerByVehicleNumber("TAKEN")).thenReturn("someone");

        VehicleRequest conflictReq = VehicleRequest.builder().requestInfo(requestInfo).vehicleId("v1")
                .vehicle(UserVehicle.builder().vehicleNumber("TAKEN").build())
                .build();
        assertThrows(CustomException.class, () -> service.updateVehicle(conflictReq));

        when(vehicleRepository.findActiveOwnerByVehicleNumber("NEW1")).thenReturn(null);
        VehicleRequest updateReq = VehicleRequest.builder().requestInfo(requestInfo).vehicleId("v1")
                .vehicle(UserVehicle.builder()
                        .vehicleNumber("NEW1")
                        .fuelType("PETROL")
                        .rcDocument(UserDocument.builder().filestoreId("fs-rc").build())
                        .build())
                .build();
        UserVehicle updated = service.updateVehicle(updateReq);
        assertEquals("NEW1", updated.getVehicleNumber());
        verify(vehicleRepository).saveVehicle(existing);
    }

    @Test
    void searchVehicles_nestedCriteriaAndUnscopedCitizen() {
        VehicleSearchCriteria outer = new VehicleSearchCriteria();
        VehicleSearchCriteria inner = VehicleSearchCriteria.builder().tenantId("pg.citya").build();
        outer.setCriteria(inner);
        outer.setLimit(5);
        outer.setOffset(0);
        when(vehicleRepository.searchVehicles(any())).thenReturn(java.util.List.of());
        assertNotNull(service.searchVehicles(outer, requestInfo));
    }

    @Test
    void searchVehicles_nullOuterCriteriaDefaults() {
        when(vehicleRepository.searchVehicles(any())).thenReturn(java.util.List.of());
        assertNotNull(service.searchVehicles(null, requestInfo));
    }

    @Test
    void deleteVehicle_wrongUserUuidThrows() {
        UserVehicle existing = UserVehicle.builder().id("v1").userUuid("citizen-1").tenantId("pg.citya").build();
        when(vehicleRepository.findVehicleById("v1")).thenReturn(existing);
        VehicleRequest req = VehicleRequest.builder()
                .requestInfo(requestInfo)
                .vehicleId("v1")
                .userUuid("other")
                .build();
        assertThrows(CustomException.class, () -> service.deleteVehicle(req));
    }
}