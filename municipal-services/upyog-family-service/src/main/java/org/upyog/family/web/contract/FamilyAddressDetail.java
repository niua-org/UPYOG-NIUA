package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Household residential address, ownership, and electricity detail contract mapped to
 * {@code ug_family_address_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyAddressDetail {

    @JsonProperty("id")
    private String id;

    @JsonProperty("familyId")
    private String familyId;

    @JsonProperty("addressType")
    private String addressType;

    @NotBlank(message = "House / Door No. is mandatory")
    @JsonProperty("houseNo")
    private String houseNo;

    @NotBlank(message = "Address Line 1 is mandatory")
    @JsonProperty("addressLine1")
    private String addressLine1;

    @JsonProperty("addressLine2")
    private String addressLine2;

    @JsonProperty("streetName")
    private String streetName;

    @JsonProperty("landmark")
    private String landmark;

    @NotBlank(message = "City is mandatory")
    @JsonProperty("city")
    private String city;

    @JsonProperty("cityCode")
    private String cityCode;

    @NotBlank(message = "Locality is mandatory")
    @JsonProperty("locality")
    private String locality;

    @JsonProperty("localityCode")
    private String localityCode;

    @NotBlank(message = "PIN Code is mandatory")
    @JsonProperty("pincode")
    private String pincode;

    @JsonProperty("ownsResidenceProperty")
    private Boolean ownsResidenceProperty;

    @JsonProperty("electricityConsumerNo")
    private String electricityConsumerNo;

    @JsonProperty("electricityProvider")
    private String electricityProvider;

    @JsonProperty("propertyOwnership")
    private String propertyOwnership;

    @JsonProperty("electricityConsumerSource")
    private String electricityConsumerSource;

    /** Non-mandatory FileStore ID for the uploaded electricity bill proof. */
    @JsonProperty("electricityBillFilestoreId")
    private String electricityBillFilestoreId;

    /** Optional FileStore ID for the uploaded household address proof document. */
    @JsonProperty("addressProofFilestoreId")
    private String addressProofFilestoreId;

    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
