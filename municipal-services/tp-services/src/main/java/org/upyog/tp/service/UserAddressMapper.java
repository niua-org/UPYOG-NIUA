package org.upyog.tp.service;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.upyog.tp.enums.AddressType;
import org.upyog.tp.web.models.Address;
import org.upyog.tp.web.models.user.AddressV2;

import java.util.Collections;
import java.util.Map;

/**
 * Maps between Tree Pruning {@link Address} and egov-user {@link AddressV2} models.
 */
@Component
public class UserAddressMapper {

    /**
     * Converts a {@link Address} model to an egov-user {@link AddressV2} request model.
     *
     * @param address  the tree pruning address
     * @param tenantId the tenant ID
     * @return the mapped {@link AddressV2}, or {@code null} if {@code address} is null
     */
    public AddressV2 toAddressV2(Address address, String tenantId) {
        if (address == null) {
            return null;
        }
        String localityVal = StringUtils.hasText(address.getLocalityCode()) ? address.getLocalityCode() : address.getLocality();
        AddressType type = address.getAddressType() != null ? address.getAddressType() : AddressType.PERMANENT;
        // Keep houseNo in houseNumber and store doorNo in additionalInfo so egov-user preserves both distinctly
        Object additionalInfo = StringUtils.hasText(address.getDoorNo())
                ? Collections.singletonMap("doorNo", address.getDoorNo())
                : null;

        return AddressV2.builder()
                .tenantId(tenantId)
                .houseNumber(address.getHouseNo())
                .streetName(address.getStreetName())
                .address(address.getAddressLine1())
                .address2(address.getAddressLine2())
                .landmark(address.getLandmark())
                .city(address.getCity())
                .locality(localityVal)
                .pinCode(address.getPincode())
                .type(type)
                .addressType(type.name())
                .additionalInfo(additionalInfo)
                .build();
    }

    /**
     * Converts an egov-user {@link AddressV2} model to a Tree Pruning {@link Address} model.
     *
     * @param addressV2 the egov-user address
     * @return the mapped {@link Address}, or {@code null} if {@code addressV2} is null
     */
    public Address toAddress(AddressV2 addressV2) {
        if (addressV2 == null) {
            return null;
        }
        AddressType type = addressV2.getType();
        if (type == null && StringUtils.hasText(addressV2.getAddressType())) {
            try {
                type = AddressType.valueOf(addressV2.getAddressType());
            } catch (IllegalArgumentException ignored) {
                type = null;
            }
        }
        // Restore doorNo from additionalInfo rather than duplicating houseNumber
        String doorNo = null;
        if (addressV2.getAdditionalInfo() instanceof Map<?, ?> additionalMap) {
            Object rawDoorNo = additionalMap.get("doorNo");
            if (rawDoorNo != null) {
                doorNo = String.valueOf(rawDoorNo);
            }
        }
        return Address.builder()
                .addressId(addressV2.getId() != null ? String.valueOf(addressV2.getId()) : null)
                .doorNo(doorNo)
                .houseNo(addressV2.getHouseNumber())
                .streetName(addressV2.getStreetName())
                .addressLine1(addressV2.getAddress())
                .addressLine2(addressV2.getAddress2())
                .landmark(addressV2.getLandmark())
                .city(addressV2.getCity())
                .locality(addressV2.getLocality())
                .localityCode(addressV2.getLocality())
                .pincode(addressV2.getPinCode())
                .addressType(type)
                .build();
    }
}
