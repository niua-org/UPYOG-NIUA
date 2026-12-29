package org.upyog.cdwm.service;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.upyog.cdwm.web.models.CNDAddressDetail;
import org.upyog.cdwm.web.models.CNDApplicantDetail;
import digit.models.coremodels.user.AddressV2;
import org.upyog.cdwm.web.models.user.User;
import org.upyog.cdwm.web.models.user.enums.AddressType;

/**
 * Mapper for converting between CND domain models and {@code egov-user} V2 models.
 */
@Component
public class UserAddressMapper {

    /**
     * Converts a {@link CNDAddressDetail} to an {@link AddressV2} for {@code egov-user}.
     *
     * @param detail   The CND address detail.
     * @param tenantId The tenant ID.
     * @return The mapped {@link AddressV2}, or {@code null} if {@code detail} is null.
     */
    public AddressV2 toAddressV2(CNDAddressDetail detail, String tenantId) {
        if (detail == null) {
            return null;
        }
        AddressType type = detail.getAddressType() != null ? detail.getAddressType() : AddressType.CORRESPONDENCE;
        String doorNo = StringUtils.hasText(detail.getHouseNumber()) ? detail.getHouseNumber() : null;
        String addressLine1 = StringUtils.hasText(detail.getAddressLine1()) ? detail.getAddressLine1() : null;
        String streetName = StringUtils.hasText(detail.getStreetName()) ? detail.getStreetName() : addressLine1;
        return AddressV2.builder()
                .tenantId(tenantId)
                .houseNumber(doorNo)
                .address(addressLine1)
                .address2(detail.getAddressLine2())
                .streetName(streetName)
                .landmark(detail.getLandmark())
                .locality(detail.getLocality())
                .city(detail.getCity())
                .pinCode(detail.getPinCode())
                .type(type != null ? digit.models.coremodels.user.enums.AddressType.fromValue(type.name()) : null)
                .addressType(type.name())
                .build();
    }

    /**
     * Converts an {@link AddressV2} from {@code egov-user} to a {@link CNDAddressDetail}.
     *
     * @param address The {@code egov-user} address.
     * @return The mapped {@link CNDAddressDetail}, or {@code null} if {@code address} is null.
     */
    public CNDAddressDetail toCNDAddressDetail(AddressV2 address) {
        if (address == null) {
            return null;
        }
        AddressType type = address.getType() != null ? AddressType.fromValue(address.getType().name()) : null;
        if (type == null && StringUtils.hasText(address.getAddressType())) {
            try {
                type = AddressType.valueOf(address.getAddressType());
            } catch (IllegalArgumentException ignored) {
                type = AddressType.CORRESPONDENCE;
            }
        }
        return CNDAddressDetail.builder()
                .houseNumber(address.getHouseNumber())
                .addressLine1(address.getAddress())
                .addressLine2(address.getAddress2())
                .landmark(address.getLandmark())
                .locality(address.getLocality())
                .city(address.getCity())
                .pinCode(address.getPinCode())
                .streetName(address.getStreetName())
                .addressType(type)
                .build();
    }

    /**
     * Converts an {@link User} from {@code egov-user} to a {@link CNDApplicantDetail}.
     *
     * @param user The {@code egov-user} user object.
     * @return The mapped {@link CNDApplicantDetail}, or {@code null} if {@code user} is null.
     */
    public CNDApplicantDetail toCNDApplicantDetail(User user) {
        if (user == null) {
            return null;
        }
        return CNDApplicantDetail.builder()
                .nameOfApplicant(user.getName())
                .mobileNumber(user.getMobileNumber())
                .alternateMobileNumber(user.getAlternatemobilenumber())
                .emailId(user.getEmailId())
                .build();
    }
}
