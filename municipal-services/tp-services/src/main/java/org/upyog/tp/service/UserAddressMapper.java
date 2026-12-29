package org.upyog.tp.service;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.upyog.tp.enums.AddressType;
import digit.models.coremodels.user.AddressV2;
import digit.models.coremodels.user.AddressV2;

import java.util.Collections;
import java.util.Map;

/**
 * Maps between Tree Pruning {@link AddressV2} and egov-user {@link AddressV2} models.
 */
@Component
public class UserAddressMapper {

    /**
     * Converts a {@link AddressV2} model to an egov-user {@link AddressV2} request model.
     *
     * @param address  the tree pruning address
     * @param tenantId the tenant ID
     * @return the mapped {@link AddressV2}, or {@code null} if {@code address} is null
     */
    public AddressV2 toAddressV2(AddressV2 address, String tenantId) {
        if (address == null) {
            return null;
        }
        String localityVal = StringUtils.hasText(address.getLocality()) ? address.getLocality() : address.getLocality();
        digit.models.coremodels.user.enums.AddressType type = address.getType() != null ? address.getType() : digit.models.coremodels.user.enums.AddressType.PERMANENT;
        // Keep houseNo in houseNumber and store doorNo in additionalInfo so egov-user preserves both distinctly
        Object additionalInfo = StringUtils.hasText(address.getHouseNumber())
                ? Collections.singletonMap("doorNo", address.getHouseNumber())
                : null;

        return AddressV2.builder()
                .tenantId(tenantId)
                .houseNumber(address.getHouseNumber())
                .streetName(address.getStreetName())
                .address(address.getAddress())
                .address2(address.getAddress2())
                .landmark(address.getLandmark())
                .city(address.getCity())
                .locality(localityVal)
                .pinCode(address.getPinCode())
                .type(type)
                .addressType(type.name())
                .additionalInfo(additionalInfo)
                .build();
    }

    /**
     * Converts an egov-user {@link AddressV2} model to a Tree Pruning {@link AddressV2} model.
     *
     * @param addressV2 the egov-user address
     * @return the mapped {@link AddressV2}, or {@code null} if {@code addressV2} is null
     */
    public AddressV2 toAddress(AddressV2 addressV2) {
        if (addressV2 == null) {
            return null;
        }
        digit.models.coremodels.user.enums.AddressType type = addressV2.getType();
        if (type == null && StringUtils.hasText(addressV2.getAddressType())) {
            type = digit.models.coremodels.user.enums.AddressType.fromValue(addressV2.getAddressType());
        }
        // Restore doorNo from additionalInfo rather than duplicating houseNumber
        String doorNo = null;
        if (addressV2.getAdditionalInfo() instanceof Map<?, ?> additionalMap) {
            Object rawDoorNo = additionalMap.get("doorNo");
            if (rawDoorNo != null) {
                doorNo = String.valueOf(rawDoorNo);
            }
        }
        return AddressV2.builder()
                .uuid(addressV2.getId() != null ? String.valueOf(addressV2.getId()) : null)
                .houseNumber(doorNo)
                .houseNumber(addressV2.getHouseNumber())
                .streetName(addressV2.getStreetName())
                .address(addressV2.getAddress())
                .address2(addressV2.getAddress2())
                .landmark(addressV2.getLandmark())
                .city(addressV2.getCity())
                .locality(addressV2.getLocality())
                .locality(addressV2.getLocality())
                .pinCode(addressV2.getPinCode())
                .type(type)
                .addressType(type != null ? type.name() : null)
                .build();
    }
}
