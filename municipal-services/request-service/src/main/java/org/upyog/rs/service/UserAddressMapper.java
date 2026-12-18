package org.upyog.rs.service;

import org.springframework.stereotype.Component;
import org.upyog.rs.web.models.Address;
import org.upyog.rs.web.models.user.AddressV2;

/**
 * Mapper between request-service {@link Address} and {@code egov-user} {@link AddressV2}.
 */
@Component
public class UserAddressMapper {

    /**
     * Converts a request-service {@link Address} into an {@code egov-user} {@link AddressV2}.
     *
     * @param address the request-service address
     * @return the mapped {@link AddressV2}, or {@code null} if input is {@code null}
     */
    public AddressV2 toAddressV2(Address address) {
        if (address == null) {
            return null;
        }
        return AddressV2.builder()
                .houseNumber(address.getHouseNo())
                .streetName(address.getStreetName())
                .address(address.getAddressLine1())
                .address2(address.getAddressLine2())
                .landmark(address.getLandmark())
                .city(address.getCity())
                .pinCode(address.getPincode())
                .locality(address.getLocality())
                .type(address.getAddressType())
                .build();
    }

    /**
     * Converts an {@code egov-user} {@link AddressV2} into a request-service {@link Address}.
     *
     * @param addressV2 the {@code egov-user} address
    /**
     * Maps an {@code egov-user} {@link AddressV2} back to a request-service {@link Address}.
     * Note: {@code doorNo}, {@code cityCode}, and {@code localityCode} are not stored in {@link AddressV2}.
     *
     * @param addressV2 the {@link AddressV2} from {@code egov-user}
     * @return the mapped {@link Address}, or {@code null} if input is {@code null}
     */
    public Address toAddress(AddressV2 addressV2) {
        if (addressV2 == null) {
            return null;
        }
        return Address.builder()
                .houseNo(addressV2.getHouseNumber())
                .streetName(addressV2.getStreetName())
                .addressLine1(addressV2.getAddress())
                .addressLine2(addressV2.getAddress2())
                .landmark(addressV2.getLandmark())
                .city(addressV2.getCity())
                .pincode(addressV2.getPinCode())
                .locality(addressV2.getLocality())
                .addressType(addressV2.getType())
                .build();
    }
}
