package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Citizen place-of-birth and state residency contract mapped to {@code ug_family_pob_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyPobDetail {

    @JsonProperty("id")
    private String id;

    @JsonProperty("memberId")
    private String memberId;

    @NotBlank(message = "Area type (URBAN/RURAL) is mandatory")
    @JsonProperty("areaType")
    private String areaType;

    @JsonProperty("city")
    private String city;

    @JsonProperty("district")
    private String district;

    @JsonProperty("locality")
    private String locality;

    @JsonProperty("village")
    private String village;

    @JsonProperty("residingInStateSince")
    private String residingInStateSince;

    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
