package org.upyog.tp.service;

import org.junit.jupiter.api.Test;
import org.upyog.tp.enums.AddressType;
import digit.models.coremodels.user.AddressV2;
import digit.models.coremodels.user.AddressV2;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Unit tests for {@link UserAddressMapper}.
 */
class UserAddressMapperTest {

    private final UserAddressMapper mapper = new UserAddressMapper();

    @Test
    void toAddressV2_mapsDoorNoAndLocality() {
        AddressV2 address = AddressV2.builder()
                .houseNumber("12A")
                .houseNumber("99")
                .streetName("MG Road")
                .address("Line 1")
                .address2("Line 2")
                .landmark("Near Park")
                .city("CityA")
                .locality("LocA")
                .locality("LOC001")
                .pinCode("110001")
                .addressType(AddressType.PERMANENT.name())
                .build();

        AddressV2 result = mapper.toAddressV2(address, "pg.citya");
        assertNotNull(result);
        assertEquals("99", result.getHouseNumber());
        @SuppressWarnings("unchecked")
        Map<String, Object> additionalInfo = (Map<String, Object>) result.getAdditionalInfo();
        assertNotNull(additionalInfo);
        assertEquals("12A", additionalInfo.get("doorNo"));
        assertEquals("LOC001", result.getLocality());
        assertEquals("pg.citya", result.getTenantId());
        assertEquals("110001", result.getPinCode());
        assertEquals(AddressType.PERMANENT, result.getType());
    }

    @Test
    void toAddress_mapsAddressV2BackToAddress() {
        AddressV2 addressV2 = AddressV2.builder()
                .id(42L)
                .houseNumber("99")
                .streetName("MG Road")
                .address("Line 1")
                .city("CityA")
                .locality("LOC001")
                .pinCode("110001")
                .addressType("PERMANENT")
                .additionalInfo(Collections.singletonMap("doorNo", "12A"))
                .build();

        AddressV2 result = mapper.toAddress(addressV2);
        assertNotNull(result);
        assertEquals("42", result.getUuid());
        assertEquals("12A", result.getHouseNumber());
        assertEquals("99", result.getHouseNumber());
        assertEquals("LOC001", result.getLocality());
        assertEquals(AddressType.PERMANENT, result.getAddressType());
    }

    @Test
    void nullInputs_returnNull() {
        assertNull(mapper.toAddressV2(null, "pg.citya"));
        assertNull(mapper.toAddress(null));
    }
}
