package org.egov.ewst.user.mapper;

import org.apache.commons.lang3.StringUtils;
import digit.models.coremodels.user.AddressV2;
import org.egov.ewst.models.Boundary;
import org.egov.ewst.models.Applicant;
import org.egov.ewst.models.user.User;
import digit.models.coremodels.user.AddressV2;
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
     * Maps an ewaste {@link AddressV2} input into an {@code egov-user} {@link AddressV2} payload.
     * Note: {@code doorNo} is intentionally omitted as {@code egov-user} has no {@code doorNo} field.
     *
     * @param addr     address details from the ewaste request
     * @param tenantId tenant identifier for the address
     * @return {@link AddressV2} payload for {@code /address/_create}, or {@code null} if {@code addr} is {@code null}
     */
    public AddressV2 toAddressV2Input(AddressV2 addr, String tenantId) {
        if (addr == null) {
            return null;
        }
        String houseNumber = addr.getHouseNumber() != null && !addr.getHouseNumber().isBlank()
                ? addr.getHouseNumber()
                : addr.getHouseNumber();
        return AddressV2.builder()
                .addressType(EwasteConstants.ADDRESS_TYPE_OTHER)
                .addressType(EwasteConstants.ADDRESS_TYPE_OTHER)
                .houseNumber(houseNumber)
                .houseName(addr.getHouseName())
                .streetName(addr.getStreetName())
                .address(addr.getAddress())
                .address2(addr.getAddress2())
                .landmark(addr.getLandmark())
                .locality(addr.getLocality() != null ? addr.getLocality() : null)
                .ward(addr.getWard())
                .city(addr.getCity())
                .pinCode(addr.getPinCode())
                .latitude(addr.getLatitude())
                .longitude(addr.getLongitude())
                .tenantId(tenantId)
                .build();
    }

    /**
     * Maps an {@code egov-user} {@link AddressV2} record into an ewaste {@link AddressV2} response DTO.
     *
     * @param addr {@link AddressV2} record returned by {@code egov-user}
     * @return mapped {@link AddressV2}, or {@code null} if {@code addr} is {@code null}
     */
    public AddressV2 toEwasteAddress(AddressV2 addr) {
        if (addr == null) {
            return null;
        }
        return AddressV2.builder()
                .uuid(addr.getId() != null ? String.valueOf(addr.getId()) : null)
                .houseNumber(addr.getHouseNumber())
                .houseNumber(addr.getHouseNumber())
                .houseName(addr.getHouseName())
                .streetName(addr.getStreetName())
                .address(addr.getAddress())
                .address2(addr.getAddress2())
                .landmark(addr.getLandmark())
                .locality(addr.getLocality())
                .ward(addr.getWard())
                .city(addr.getCity())
                .pinCode(addr.getPinCode())
                .latitude(addr.getLatitude())
                .longitude(addr.getLongitude())
                .tenantId(addr.getTenantId())
                .build();
    }
}
