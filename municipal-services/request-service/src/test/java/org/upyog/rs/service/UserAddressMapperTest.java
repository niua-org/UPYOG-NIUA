package org.upyog.rs.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import digit.models.coremodels.user.AddressV2;
import digit.models.coremodels.user.AddressV2;

class UserAddressMapperTest {

    private final UserAddressMapper mapper = new UserAddressMapper();

    @Test
    void toAddressV2_mapsDoorNoAddressNumberAndLocality() {
        AddressV2 address = AddressV2.builder()
                .houseNumber("12A")
                .houseNumber("H-45")
                .locality("LOC-01")
                .city("CityA")
                .pinCode("110001")
                .build();

        AddressV2 v2 = mapper.toAddressV2(address);
        assertNotNull(v2);
        assertEquals("H-45", v2.getHouseNumber());
        assertEquals("LOC-01", v2.getLocality());
        assertEquals("CityA", v2.getCity());
        assertEquals("110001", v2.getPinCode());
    }

    @Test
    void toAddress_mapsBackFromAddressV2() {
        AddressV2 v2 = AddressV2.builder()
                .houseNumber("B-10")
                .locality("LOC-02")
                .city("CityB")
                .pinCode("400001")
                .build();

        AddressV2 address = mapper.toAddress(v2);
        assertNotNull(address);
        assertEquals("B-10", address.getHouseNumber());
        assertEquals("LOC-02", address.getLocality());
        assertEquals("CityB", address.getCity());
        assertEquals("400001", address.getPinCode());
    }

    @Test
    void nullInputs_returnNull() {
        assertNull(mapper.toAddressV2(null));
        assertNull(mapper.toAddress(null));
    }
}
