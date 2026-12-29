package org.upyog.chb.user.mapper;

import org.junit.jupiter.api.Test;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import digit.models.coremodels.user.AddressV2;
import org.upyog.chb.user.model.UserV2;
import digit.models.coremodels.user.AddressV2;
import org.upyog.chb.web.models.ApplicantDetail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UserAddressMapperTest {

    private final UserAddressMapper mapper = new UserAddressMapper();

    @Test
    void toApplicantDetail_mapsUserFields() {
        UserV2 user = UserV2.builder()
                .name("Alice")
                .mobileNumber("9876543210")
                .emailId("alice@example.com")
                .build();

        ApplicantDetail result = mapper.toApplicantDetail("booking-1", user);

        assertEquals("booking-1", result.getBookingId());
        assertEquals("Alice", result.getApplicantName());
        assertEquals("9876543210", result.getApplicantMobileNo());
        assertEquals("alice@example.com", result.getApplicantEmailId());
    }

    @Test
    void toApplicantDetail_returnsNullForNullUser() {
        assertNull(mapper.toApplicantDetail("booking-1", null));
    }

    @Test
    void toUserInput_mapsApplicantFields() {
        ApplicantDetail applicant = ApplicantDetail.builder()
                .applicantName("Bob")
                .applicantMobileNo("9123456789")
                .applicantEmailId("bob@example.com")
                .build();

        UserV2 result = mapper.toUserInput(applicant);

        assertEquals("Bob", result.getName());
        assertEquals("9123456789", result.getMobileNumber());
        assertEquals("bob@example.com", result.getEmailId());
    }

    @Test
    void toAddressV2Input_mapsAllFieldsAndDefaultsType() {
        AddressV2 addr = AddressV2.builder()
                .houseNumber("34534")
                .houseName("Shanti Niwas")
                .streetName("Main St")
                .address("Line 1")
                .address2("Line 2")
                .landmark("Near Park")
                .city("1013")
                .locality("Main Road Abadpura")
                .ward("4534")
                .pinCode("143001")
                .latitude(28.5)
                .longitude(77.2)
                .build();

        AddressV2 result = mapper.toAddressV2Input(addr, "pg.citya");

        assertEquals(CommunityHallBookingConstants.ADDRESS_TYPE_OTHER, result.getType());
        assertEquals(CommunityHallBookingConstants.ADDRESS_TYPE_OTHER, result.getAddressType());
        assertEquals("34534", result.getHouseNumber());
        assertEquals("Shanti Niwas", result.getHouseName());
        assertEquals("Main St", result.getStreetName());
        assertEquals("Line 1", result.getAddress());
        assertEquals("Line 2", result.getAddress2());
        assertEquals("Near Park", result.getLandmark());
        assertEquals("Main Road Abadpura", result.getLocality());
        assertEquals("4534", result.getWard());
        assertEquals("1013", result.getCity());
        assertEquals("143001", result.getPinCode());
        assertEquals(28.5, result.getLatitude());
        assertEquals(77.2, result.getLongitude());
        assertEquals("pg.citya", result.getTenantId());
    }

    @Test
    void toChbAddress_mapsAllFields() {
        AddressV2 v2 = AddressV2.builder()
                .id(42L)
                .houseNumber("34534")
                .houseName("Shanti Niwas")
                .streetName("Main St")
                .address("Line 1")
                .address2("Line 2")
                .landmark("Near Park")
                .ward("4534")
                .city("1013")
                .locality("Main Road Abadpura")
                .pinCode("143001")
                .latitude(28.5)
                .longitude(77.2)
                .addressType("PERMANENT")
                .addressType("PERMANENT")
                .tenantId("pg.citya")
                .build();

        AddressV2 result = mapper.toChbAddress(v2);

        assertEquals("42", result.getUuid());
        assertEquals("34534", result.getHouseNumber());
        assertEquals("Shanti Niwas", result.getHouseName());
        assertEquals("Main St", result.getStreetName());
        assertEquals("Line 1", result.getAddress());
        assertEquals("Line 2", result.getAddress2());
        assertEquals("Near Park", result.getLandmark());
        assertEquals("4534", result.getWard());
        assertEquals("1013", result.getCity());
        assertEquals("Main Road Abadpura", result.getLocality());
        assertEquals("143001", result.getPinCode());
        assertEquals(28.5, result.getLatitude());
        assertEquals(77.2, result.getLongitude());
        assertEquals("PERMANENT", result.getType());
        assertEquals("PERMANENT", result.getAddressType());
        assertEquals("pg.citya", result.getTenantId());
    }
}
