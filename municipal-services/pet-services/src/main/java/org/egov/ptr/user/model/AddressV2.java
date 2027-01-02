package org.egov.ptr.user.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Address payload aligned with the egov-user address record used for creation and search.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AddressV2 {

    /** Numeric identifier in {@code eg_user_address}. */
    private Long id;
    /** UUID of the citizen who owns this address. */
    private String uuid;
    /** Address type enum string (for example {@code OTHER}). */
    private String type;
    /** Address type label sent to egov-user. */
    private String addressType;
    /** House or flat number. */
    private String houseNumber;
    /** House or building name. */
    private String houseName;
    /** Street name. */
    private String streetName;
    /** Primary address line. */
    private String address;
    /** Secondary address line. */
    private String address2;
    /** Nearby landmark. */
    private String landmark;
    /** Locality code or name stored by egov-user. */
    private String locality;
    /** Ward. Pet registration does not collect this. */
    private String ward;
    /** City code or name stored by egov-user. */
    private String city;
    /** Postal PIN code. */
    private String pinCode;
    /** Geographic latitude. */
    private Double latitude;
    /** Geographic longitude. */
    private Double longitude;
    /** Optional address metadata, including PET door number. */
    private Map<String, Object> additionalInfo;
    /** Filestore id of an address proof, when egov-user requires one. */
    @JsonProperty("filestoreId")
    private String filestoreId;
    /** Record status ({@code active} or {@code inactive}). */
    private String status;
    /** Soft-versioning revision number. */
    private Long version;
    /** Tenant identifier. */
    private String tenantId;
}
