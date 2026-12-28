package org.egov.ewst.user.model;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Standalone V2 address DTO aligned with {@code egov-user} {@code eg_user_address}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AddressV2 {

    /** Unique numeric address identifier in {@code eg_user_address}. */
    private Long id;
    /** UUID of the citizen owning this address. */
    private String uuid;
    /** Address type enum string (e.g. {@code PERMANENT}, {@code CORRESPONDENCE}, {@code OTHER}). */
    private String type;
    /** Address type label validated against MDMS. */
    private String addressType;
    /** House or flat number. */
    private String houseNumber;
    /** House or building name. */
    @JsonAlias("housename")
    private String houseName;
    /** Street name. */
    private String streetName;
    /** Primary address line. */
    private String address;
    /** Secondary address line. */
    private String address2;
    /** Nearby landmark. */
    private String landmark;
    /** Locality or ward name. */
    private String locality;
    /** Optional ward name/code. */
    private String ward;
    /** City or municipality name. */
    private String city;
    /** Postal PIN code. */
    private String pinCode;
    /** Geographic latitude. */
    private Double latitude;
    /** Geographic longitude. */
    private Double longitude;
    /** Filestore ID of the mandatory address proof document. */
    @JsonProperty("filestoreId")
    private String filestoreId;
    /** Record status ({@code active} or {@code inactive} for SCD Type 2 history). */
    private String status;
    /** Soft-versioning revision number. */
    private Long version;
    /** Tenant identifier. */
    private String tenantId;
}
