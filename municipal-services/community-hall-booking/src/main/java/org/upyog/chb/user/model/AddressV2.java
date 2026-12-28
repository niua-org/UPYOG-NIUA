package org.upyog.chb.user.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Standalone V2 address DTO aligned with {@code egov-user} {@code eg_user_address}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AddressV2 {

    private Long id;
    private String uuid;
    private String type;
    private String addressType;
    private String houseNumber;
    private String houseName;
    private String streetName;
    private String address;
    private String address2;
    private String landmark;
    private String locality;
    private String ward;
    private String city;
    private String pinCode;
    private Double latitude;
    private Double longitude;
    private String filestoreId;
    private String status;
    private Long version;
    private String tenantId;
}
