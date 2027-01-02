package org.upyog.family.web.contract.asset;

import org.junit.jupiter.api.Test;
import org.upyog.family.domain.model.asset.UserVehicle;
import org.upyog.family.util.AssetConstants;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VehicleRequestTest {

    @Test
    void resolveVehicle_overlaysBlankNestedFieldsFromRequest() {
        UserVehicle nested = new UserVehicle();
        nested.setVehicleNumber(" ");
        VehicleRequest request = VehicleRequest.builder()
                .vehicle(nested)
                .vehicleNumber("PB01AB1234")
                .vehicleType("CAR")
                .tenantId("pg.citya")
                .isVerified(true)
                .status("active")
                .build();

        UserVehicle resolved = request.resolveVehicle();
        assertEquals("PB01AB1234", resolved.getVehicleNumber());
        assertEquals("CAR", resolved.getVehicleType());
        assertEquals("pg.citya", resolved.getTenantId());
        assertEquals(Boolean.FALSE, resolved.getIsVerified());
        assertEquals("ACTIVE", resolved.getStatus());
    }

    @Test
    void resolveVehicle_keepsExistingNestedValues() {
        UserVehicle nested = UserVehicle.builder()
                .vehicleNumber("EXISTING")
                .status("INACTIVE")
                .build();
        VehicleRequest request = VehicleRequest.builder()
                .vehicle(nested)
                .vehicleNumber("PB01AB1234")
                .status("ACTIVE")
                .build();

        UserVehicle resolved = request.resolveVehicle();
        assertEquals("EXISTING", resolved.getVehicleNumber());
        assertEquals("ACTIVE", resolved.getStatus());
        assertEquals(AssetConstants.STATUS_ACTIVE_UPPERCASE, resolved.getStatus());
    }
}
