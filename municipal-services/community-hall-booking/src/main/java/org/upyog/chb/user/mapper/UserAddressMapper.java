package org.upyog.chb.user.mapper;

import org.egov.common.contract.request.User;
import org.springframework.stereotype.Component;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import org.upyog.chb.user.model.AddressV2;
import org.upyog.chb.web.models.Address;
import org.upyog.chb.web.models.ApplicantDetail;

/**
 * Maps community-hall applicant and address models to egov-user payloads and back.
 * {@code doorNo} is never copied onto {@link AddressV2}.
 */
@Component
public class UserAddressMapper {

    /**
     * Builds an egov-user create/search payload from the applicant on the booking request.
     *
     * @param detail applicant submitted with the booking
     * @return user payload, or {@code null} when {@code detail} is null
     */
    public User toUserInput(ApplicantDetail detail) {
        if (detail == null) {
            return null;
        }
        return User.builder()
                .name(detail.getApplicantName())
                .mobileNumber(detail.getApplicantMobileNo())
                .emailId(detail.getApplicantEmailId())
                .build();
    }

    /**
     * Builds an egov-user address payload. Door number is omitted because egov-user does not store it.
     *
     * @param addr     personal address submitted with the booking
     * @param tenantId booking tenant
     * @return address payload, or {@code null} when {@code addr} is null
     */
    public AddressV2 toAddressV2Input(Address addr, String tenantId) {
        if (addr == null) {
            return null;
        }
        return AddressV2.builder()
                .type(CommunityHallBookingConstants.ADDRESS_TYPE_OTHER)
                .addressType(CommunityHallBookingConstants.ADDRESS_TYPE_OTHER)
                .houseNumber(addr.getHouseNo())
                .streetName(addr.getStreetName())
                .address(addr.getAddressLine1())
                .landmark(addr.getLandmark())
                .locality(addr.getLocalityCode())
                .city(addr.getCityCode())
                .pinCode(addr.getPincode())
                .tenantId(tenantId)
                .build();
    }

    /**
     * Maps an egov-user address onto the booking response model.
     * Door number is not filled here; callers may keep a legacy door number separately.
     *
     * @param addr address returned by egov-user
     * @return booking address, or {@code null} when {@code addr} is null
     */
    public Address toBookingAddress(AddressV2 addr) {
        if (addr == null) {
            return null;
        }
        return Address.builder()
                .addressId(addr.getId() != null ? String.valueOf(addr.getId()) : null)
                .houseNo(addr.getHouseNumber())
                .streetName(addr.getStreetName())
                .addressLine1(addr.getAddress())
                .landmark(addr.getLandmark())
                .localityCode(addr.getLocality())
                .cityCode(addr.getCity())
                .pincode(addr.getPinCode())
                .build();
    }
}
