package org.upyog.rs.service;

import org.springframework.stereotype.Component;
import digit.models.coremodels.user.AddressV2;
import digit.models.coremodels.user.AddressV2;

/**
 * Mapper between request-service {@link AddressV2} and {@code egov-user} {@link AddressV2}.
 */
@Component
public class UserAddressMapper {

    /**
     * Converts a request-service {@link AddressV2} into an {@code egov-user} {@link AddressV2}.
     *
     * @param address the request-service address
     * @return the mapped {@link AddressV2}, or {@code null} if input is {@code null}
     */
    public AddressV2 toAddressV2(AddressV2 address) {
        if (address == null) {
            return null;
        }
        return AddressV2.builder()
                .houseNumber(address.getHouseNumber())
                .streetName(address.getStreetName())
                .address(address.getAddress())
                .address2(address.getAddress2())
                .landmark(address.getLandmark())
                .city(address.getCity())
                .pinCode(address.getPinCode())
                .locality(address.getLocality())
                .addressType(address.getAddressType())
                .build();
    }

    /**
     * Maps an {@code egov-user} {@link AddressV2} back to a request-service {@link AddressV2}.
     * Note: {@code doorNo}, {@code cityCode}, and {@code localityCode} are not stored in {@link AddressV2}.
     *
     * @param addressV2 the {@link AddressV2} from {@code egov-user}
     * @return the mapped {@link AddressV2}, or {@code null} if input is {@code null}
     */
    public AddressV2 toAddress(AddressV2 addressV2) {
        if (addressV2 == null) {
            return null;
        }
        return AddressV2.builder()
                .houseNumber(addressV2.getHouseNumber())
                .streetName(addressV2.getStreetName())
                .address(addressV2.getAddress())
                .address2(addressV2.getAddress2())
                .landmark(addressV2.getLandmark())
                .city(addressV2.getCity())
                .pinCode(addressV2.getPinCode())
                .locality(addressV2.getLocality())
                .addressType(addressV2.getAddressType())
                .build();
    }
}
