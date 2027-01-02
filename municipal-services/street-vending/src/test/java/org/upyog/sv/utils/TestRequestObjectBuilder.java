package org.upyog.sv.utils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import digit.models.coremodels.user.AddressV2;
import org.upyog.sv.web.models.StreetVendingDetail;
import org.upyog.sv.web.models.StreetVendingRequest;
import org.upyog.sv.web.models.VendorDetail;

/**
 * Utility class to create test request objects for street-vending service.
 */
public class TestRequestObjectBuilder {

    /**
     * Creates a sample RequestInfo object with predefined values for testing.
     *
     * @return RequestInfo object with test data.
     */
    public static RequestInfo createSampleRequestInfo() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setApiId("api-id");
        requestInfo.setMsgId("msg-id");
        requestInfo.setAuthToken("auth-token");
        requestInfo.setUserInfo(new User());
        return requestInfo;
    }

    /**
     * Creates a minimal valid StreetVendingDetail object for testing purposes.
     *
     * @return StreetVendingDetail object with minimal required fields.
     */
    public static StreetVendingDetail createMinimalValidStreetVendingDetail() {
        return StreetVendingDetail.builder()
                .tenantId("pb.amritsar")
                .vendingActivity("FOOD")
                .vendingZone("ZONE1")
                .vendingArea(BigDecimal.valueOf(100))
                .localAuthorityName("AMRITSAR_MC")
                .addressDetails(createSampleAddressDetails())
                .vendorDetail(createSampleVendorDetails())
                .build();
    }

    private static List<AddressV2> createSampleAddressDetails() {
        List<AddressV2> addresses = new ArrayList<>();
        AddressV2 address = AddressV2.builder()
                .houseNumber("123")
                .address("Test Street")
                .address2("Test Area")
                .city("Amritsar")
                .city("AMR")
                .locality("Test Locality")
                .locality("LOC1")
                .pinCode("143001")
                .addressType("PERMANENT")
                .build();
        addresses.add(address);
        return addresses;
    }

    private static List<VendorDetail> createSampleVendorDetails() {
        List<VendorDetail> vendors = new ArrayList<>();
        VendorDetail vendor = VendorDetail.builder()
                .name("Test Vendor")
                .dob("1990-01-01")
                .gender('M')
                .fatherName("Test Father")
                .mobileNo("9999999999")
                .emailId("test@example.com")
                .userCategory("GENERAL")
                .build();
        vendors.add(vendor);
        return vendors;
    }

    /**
     * Creates a valid StreetVendingRequest object for testing.
     *
     * @return StreetVendingRequest object with valid data.
     */
    public static StreetVendingRequest createValidStreetVendingRequest() {
        return StreetVendingRequest.builder()
                .requestInfo(createSampleRequestInfo())
                .streetVendingDetail(createMinimalValidStreetVendingDetail())
                .isDraftApplication(false)
                .build();
    }

    /**
     * Creates an invalid StreetVendingRequest object for testing validation errors.
     *
     * @return StreetVendingRequest object with invalid data (missing required fields).
     */
    public static StreetVendingRequest createInvalidStreetVendingRequest() {
        StreetVendingDetail detail = createMinimalValidStreetVendingDetail();
        detail.setVendorDetail(null); // This will trigger validation error

        return StreetVendingRequest.builder()
                .requestInfo(createSampleRequestInfo())
                .streetVendingDetail(detail)
                .isDraftApplication(false)
                .build();
    }
} 