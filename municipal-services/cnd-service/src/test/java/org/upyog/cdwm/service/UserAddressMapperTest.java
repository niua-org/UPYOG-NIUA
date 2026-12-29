package org.upyog.cdwm.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.upyog.cdwm.web.models.CNDAddressDetail;
import org.upyog.cdwm.web.models.CNDApplicantDetail;
import digit.models.coremodels.user.AddressV2;
import org.upyog.cdwm.web.models.user.User;
import org.upyog.cdwm.web.models.user.enums.AddressType;

class UserAddressMapperTest {

    private final UserAddressMapper mapper = new UserAddressMapper();

    @Test
    void toAddressV2_mapsAllFields() {
        CNDAddressDetail detail = CNDAddressDetail.builder()
                .houseNumber("12A")
                .addressLine1("MG Road")
                .addressLine2("Sector 5")
                .landmark("Near Park")
                .locality("LOC1")
                .city("Pune")
                .pinCode("411001")
                .addressType(AddressType.PERMANENT)
                .build();

        AddressV2 result = mapper.toAddressV2(detail, "pb");
        assertNotNull(result);
        assertEquals("12A", result.getHouseNumber());
        assertEquals("MG Road", result.getAddress());
        assertEquals("Sector 5", result.getAddress2());
        assertEquals("LOC1", result.getLocality());
        assertEquals(AddressType.PERMANENT, result.getType());
        assertEquals("pb", result.getTenantId());
    }

    @Test
    void toCNDAddressDetail_mapsAllFields() {
        AddressV2 address = AddressV2.builder()
                .houseNumber("12A")
                .address("MG Road")
                .address2("Sector 5")
                .landmark("Near Park")
                .locality("LOC1")
                .city("Pune")
                .pinCode("411001")
                .type(digit.models.coremodels.user.enums.AddressType.CORRESPONDENCE)
                .build();

        CNDAddressDetail result = mapper.toCNDAddressDetail(address);
        assertNotNull(result);
        assertEquals("12A", result.getHouseNumber());
        assertEquals("MG Road", result.getAddressLine1());
        assertEquals("LOC1", result.getLocality());
        assertEquals(AddressType.CORRESPONDENCE, result.getAddressType());
    }

    @Test
    void toCNDApplicantDetail_mapsUser() {
        User user = User.builder()
                .name("Test User")
                .mobileNumber("9999999999")
                .alternatemobilenumber("8888888888")
                .emailId("test@example.com")
                .build();

        CNDApplicantDetail result = mapper.toCNDApplicantDetail(user);
        assertNotNull(result);
        assertEquals("Test User", result.getNameOfApplicant());
        assertEquals("9999999999", result.getMobileNumber());
        assertEquals("8888888888", result.getAlternateMobileNumber());
    }
}
