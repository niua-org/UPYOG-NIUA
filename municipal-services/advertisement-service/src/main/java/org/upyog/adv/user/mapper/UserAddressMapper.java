package org.upyog.adv.user.mapper;

import org.egov.common.contract.request.User;
import org.springframework.stereotype.Component;
import org.upyog.adv.constants.BookingConstants;
import org.upyog.adv.user.model.AddressV2;
import org.upyog.adv.web.models.Address;
import org.upyog.adv.web.models.ApplicantDetail;

/**
 * Single-responsibility mapper converting between {@code egov-user} DTOs
 * and {@code advertisement-service} response/input models.
 */
@Component
public class UserAddressMapper {

    /**
     * Maps an {@code egov-user} {@link User} into an {@link ApplicantDetail} response DTO.
     *
     * @param bookingId booking identifier to associate with the applicant detail
     * @param user      resolved {@code egov-user} record
     * @return mapped {@link ApplicantDetail}, or {@code null} if {@code user} is {@code null}
     */
    public ApplicantDetail toApplicantDetail(String bookingId, User user) {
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
     * Maps an {@link ApplicantDetail} input into an {@code egov-user} {@link User} payload.
     *
     * @param detail applicant details from the booking request
     * @return {@link User} payload for {@code egov-user}, or {@code null} if {@code detail} is {@code null}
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
     * Maps an advertisement {@link Address} input into an {@code egov-user} {@link AddressV2} payload.
     *
     * @param addr     address details from the booking request
     * @param tenantId tenant identifier for the address
     * @return {@link AddressV2} payload for {@code /address/_create}, or {@code null} if {@code addr} is {@code null}
     */
    public AddressV2 toAddressV2Input(Address addr, String tenantId) {
        if (addr == null) {
            return null;
        }
        return AddressV2.builder()
                .type(BookingConstants.ADDRESS_TYPE_OTHER)
                .addressType(BookingConstants.ADDRESS_TYPE_OTHER)
                .houseNumber(addr.getHouseNo())
                .houseName(addr.getHouseName())
                .streetName(addr.getStreetName())
                .address(addr.getAddressLine1())
                .address2(addr.getAddressLine2())
                .landmark(addr.getLandmark())
                .locality(addr.getLocalityCode())
                .ward(addr.getWard())
                .city(addr.getCityCode())
                .pinCode(addr.getPincode())
                .tenantId(tenantId)
                .build();
    }

    /**
     * Maps an {@code egov-user} {@link AddressV2} record into an advertisement {@link Address} response DTO.
     *
     * @param addr {@link AddressV2} record returned by {@code egov-user}
     * @return mapped {@link Address}, or {@code null} if {@code addr} is {@code null}
     */
    public Address toAdvAddress(AddressV2 addr) {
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
                .localityCode(addr.getLocality())
                .ward(addr.getWard())
                .cityCode(addr.getCity())
                .pincode(addr.getPinCode())
                .build();
    }
}
