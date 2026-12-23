package org.upyog.tp.web.models.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.upyog.tp.enums.AddressType;

import java.util.Date;

/**
 * AddressV2 is a model class that represents the structure of an address
 * in the system. It includes various fields to capture detailed address
 * information and methods to validate the address data.
 */

@SuppressWarnings({"java:S3437", "java:S2143", "java:S6212", "java:S6213"})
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
    private Double latitude;
    private Double longitude;
    private Long userId;
    private String addressType;
    @JsonProperty("LastModifiedBy")
    private Long lastModifiedBy;
    @JsonProperty("LastModifiedDate")
    @SuppressWarnings({"java:S3437", "java:S2143", "java:S6212", "java:S6213"})
    private Date lastModifiedDate;
    private String address2;
    private String houseNumber;
    private String houseName;
    private String streetName;
    private String landmark;
    private String locality;
    // Extensible metadata (e.g., doorNo) persisted as JSONB in eg_user_address.additional_info
    private Object additionalInfo;


    boolean isInvalid() {
        return isPinCodeInvalid()
                || isCityInvalid()
                || isAddressInvalid();
    }

    boolean isNotEmpty() {
        return StringUtils.isNotEmpty(pinCode)
                || StringUtils.isNotEmpty(city)
                || StringUtils.isNotEmpty(address);
    }

    boolean isPinCodeInvalid() {
        return pinCode != null && pinCode.length() > 10;
    }

    boolean isCityInvalid() {
        return city != null && city.length() > 300;
    }

    boolean isAddressInvalid() {
        return address != null && address.length() > 300;
    }
}
