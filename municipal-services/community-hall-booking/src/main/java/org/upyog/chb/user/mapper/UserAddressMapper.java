package org.upyog.chb.user.mapper;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import org.upyog.chb.user.model.AddressV2;
import org.upyog.chb.user.model.UserV2;
import org.upyog.chb.web.models.Address;
import org.upyog.chb.web.models.ApplicantDetail;

/**
 * Mapper converting between {@code egov-user} v2 DTOs and CHB request/response models.
 */
@Component
public class UserAddressMapper {

    /**
     * Maps an {@code egov-user} {@link UserV2} into a CHB {@link ApplicantDetail}.
     *
     * @param bookingId booking identifier
     * @param user      resolved {@code egov-user} record
     * @return mapped {@link ApplicantDetail}, or {@code null} if {@code user} is {@code null}
     */
    public ApplicantDetail toApplicantDetail(String bookingId, UserV2 user) {
        if (user == null) {
            return null;
        }
        return ApplicantDetail.builder()
                .bookingId(bookingId)
                .applicantName(user.getName())
                .applicantMobileNo(user.getMobileNumber())
                .applicantEmailId(user.getEmailId())
                .build();
    }

    /**
     * Maps a CHB {@link ApplicantDetail} input into an {@code egov-user} {@link UserV2} payload.
     *
     * @param applicant applicant details from the CHB booking request
     * @return {@link UserV2} payload, or {@code null} if {@code applicant} is {@code null}
     */
    public UserV2 toUserInput(ApplicantDetail applicant) {
        if (applicant == null) {
            return null;
        }
        return UserV2.builder()
                .name(applicant.getApplicantName())
                .mobileNumber(applicant.getApplicantMobileNo())
                .emailId(applicant.getApplicantEmailId())
                .build();
    }

    /**
     * Maps a CHB {@link Address} input into an {@code egov-user} {@link AddressV2} payload.
     *
     * @param addr     address details from the CHB booking request
     * @param tenantId tenant identifier
     * @return {@link AddressV2} payload, or {@code null} if {@code addr} is {@code null}
     */
    public AddressV2 toAddressV2Input(Address addr, String tenantId) {
        if (addr == null) {
            return null;
        }
        return AddressV2.builder()
                .type(StringUtils.isNotBlank(addr.getType())
                        ? addr.getType()
                        : CommunityHallBookingConstants.ADDRESS_TYPE_OTHER)
                .addressType(StringUtils.isNotBlank(addr.getAddressType())
                        ? addr.getAddressType()
                        : CommunityHallBookingConstants.ADDRESS_TYPE_OTHER)
                .houseNumber(addr.getHouseNo())
                .houseName(addr.getHouseName())
                .streetName(addr.getStreetName())
                .address(addr.getAddressLine1())
                .address2(addr.getAddressLine2())
                .landmark(addr.getLandmark())
                .locality(addr.getLocality())
                .ward(addr.getWard())
                .city(addr.getCity())
                .pinCode(addr.getPincode())
                .latitude(addr.getLatitude())
                .longitude(addr.getLongitude())
                .tenantId(tenantId)
                .build();
    }

    /**
     * Maps an {@code egov-user} {@link AddressV2} record into a CHB {@link Address}.
     *
     * @param addr {@link AddressV2} record returned by {@code egov-user}
     * @return mapped {@link Address}, or {@code null} if {@code addr} is {@code null}
     */
    public Address toChbAddress(AddressV2 addr) {
        if (addr == null) {
            return null;
        }
        return Address.builder()
                .addressId(addr.getId() != null ? String.valueOf(addr.getId()) : null)
                .houseNo(addr.getHouseNumber())
                .houseName(addr.getHouseName())
                .streetName(addr.getStreetName())
                .addressLine1(addr.getAddress())
                .addressLine2(addr.getAddress2())
                .landmark(addr.getLandmark())
                .ward(addr.getWard())
                .city(addr.getCity())
                .locality(addr.getLocality())
                .pincode(addr.getPinCode())
                .latitude(addr.getLatitude())
                .longitude(addr.getLongitude())
                .type(addr.getType())
                .addressType(addr.getAddressType())
                .tenantId(addr.getTenantId())
                .build();
    }
}
