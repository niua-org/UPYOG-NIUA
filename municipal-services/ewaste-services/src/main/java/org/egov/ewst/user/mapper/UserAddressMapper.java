package org.egov.ewst.user.mapper;

import org.apache.commons.lang3.StringUtils;
import org.egov.ewst.models.Address;
import org.egov.ewst.models.Boundary;
import org.egov.ewst.models.Applicant;
import org.egov.ewst.models.user.User;
import org.egov.ewst.user.model.AddressV2;
import org.egov.ewst.util.EwasteConstants;
import org.springframework.stereotype.Component;

/**
 * Single-responsibility mapper converting between {@code egov-user} DTOs
 * and {@code ewaste-services} response/input models.
 */
@Component
public class UserAddressMapper {

    /**
     * Maps an {@code egov-user} {@link User} into an {@link Applicant} response DTO.
     *
     * @param ewId ewaste request identifier to associate with the applicant
     * @param user resolved {@code egov-user} record
     * @return mapped {@link Applicant}, or {@code null} if {@code user} is {@code null}
     */
    public Applicant toApplicant(String ewId, User user) {
        if (user == null) {
            return null;
        }
        return Applicant.builder()
                .ewId(ewId)
                .applicantName(user.getName())
                .mobileNumber(user.getMobileNumber())
                .emailId(user.getEmailId())
                .build();
    }

    /**
     * Maps an {@link Applicant} input into an {@code egov-user} {@link User} payload.
     *
     * @param applicant applicant details from the ewaste request
     * @return {@link User} payload for {@code egov-user}, or {@code null} if {@code applicant} is {@code null}
     */
    public User toUserInput(Applicant applicant) {
        if (applicant == null) {
            return null;
        }
        User user = new User();
        user.setName(applicant.getApplicantName());
        user.setMobileNumber(applicant.getMobileNumber());
        user.setEmailId(applicant.getEmailId());
        return user;
    }

    /**
     * Maps an ewaste {@link Address} input into an {@code egov-user} {@link AddressV2} payload.
     * Note: {@code doorNo} is intentionally omitted as {@code egov-user} has no {@code doorNo} field.
     *
     * @param addr     address details from the ewaste request
     * @param tenantId tenant identifier for the address
     * @return {@link AddressV2} payload for {@code /address/_create}, or {@code null} if {@code addr} is {@code null}
     */
    public AddressV2 toAddressV2Input(Address addr, String tenantId) {
        if (addr == null) {
            return null;
        }
        String houseNumber = addr.getAddressNumber() != null && !addr.getAddressNumber().isBlank()
                ? addr.getAddressNumber()
                : addr.getDoorNo();
        return AddressV2.builder()
                .type(EwasteConstants.ADDRESS_TYPE_OTHER)
                .addressType(EwasteConstants.ADDRESS_TYPE_OTHER)
                .houseNumber(houseNumber)
                .houseName(addr.getBuildingName())
                .streetName(addr.getStreet())
                .address(addr.getAddressLine1())
                .address2(addr.getAddressLine2())
                .landmark(addr.getLandmark())
                .locality(addr.getLocality() != null ? addr.getLocality().getCode() : null)
                .ward(addr.getWard())
                .city(addr.getCity())
                .pinCode(addr.getPincode())
                .latitude(addr.getLatitude())
                .longitude(addr.getLongitude())
                .tenantId(tenantId)
                .build();
    }

    /**
     * Maps an {@code egov-user} {@link AddressV2} record into an ewaste {@link Address} response DTO.
     *
     * @param addr {@link AddressV2} record returned by {@code egov-user}
     * @return mapped {@link Address}, or {@code null} if {@code addr} is {@code null}
     */
    public Address toEwasteAddress(AddressV2 addr) {
        if (addr == null) {
            return null;
        }
        return Address.builder()
                .addressId(addr.getId() != null ? String.valueOf(addr.getId()) : null)
                .doorNo(addr.getHouseNumber())
                .addressNumber(addr.getHouseNumber())
                .buildingName(addr.getHouseName())
                .street(addr.getStreetName())
                .addressLine1(addr.getAddress())
                .addressLine2(addr.getAddress2())
                .landmark(addr.getLandmark())
                .locality(StringUtils.isNotBlank(addr.getLocality()) ? Boundary.builder().code(addr.getLocality()).build() : null)
                .ward(addr.getWard())
                .city(addr.getCity())
                .pincode(addr.getPinCode())
                .latitude(addr.getLatitude())
                .longitude(addr.getLongitude())
                .tenantId(addr.getTenantId())
                .build();
    }
}
