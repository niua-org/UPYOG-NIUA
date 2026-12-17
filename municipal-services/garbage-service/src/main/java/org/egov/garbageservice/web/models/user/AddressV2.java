package org.egov.garbageservice.web.models.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.egov.garbageservice.enums.AddressType;

import java.util.Date;

/**
 * Postal address stored on a user profile.
 */
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@EqualsAndHashCode(of = {"id"})
public class AddressV2 {
    private String pinCode;
    private String city;
    private String address;
    private AddressType type;
    private Long id;
    private String tenantId;
    private Long userId;
    private String addressType;
    @JsonProperty("LastModifiedBy")
    private Long lastModifiedBy;
    @JsonProperty("LastModifiedDate")
    private Date lastModifiedDate;
    private String address2;
    private String houseNumber;
    private String houseName;
    private String streetName;
    private String landmark;
    private String locality;

    /** Returns true when pin code, city, or address exceeds the allowed length. */
    public boolean isInvalid() {
        return isPinCodeInvalid() || isCityInvalid() || isAddressInvalid();
    }

    /** Returns true when pin code, city, or address has a value. */
    public boolean isNotEmpty() {
        return StringUtils.isNotEmpty(pinCode) || StringUtils.isNotEmpty(city) || StringUtils.isNotEmpty(address);
    }

    /** Returns true when the pin code is longer than 10 characters. */
    public boolean isPinCodeInvalid() {
        return pinCode != null && pinCode.length() > 10;
    }

    /** Returns true when the city is longer than 300 characters. */
    public boolean isCityInvalid() {
        return city != null && city.length() > 300;
    }

    /** Returns true when the address line is longer than 300 characters. */
    public boolean isAddressInvalid() {
        return address != null && address.length() > 300;
    }
}
