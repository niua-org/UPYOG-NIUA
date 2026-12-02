package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Citizen agricultural landholding contract mapped to {@code ug_family_agriculture_land_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyAgricultureLandDetail {

    @JsonProperty("id")
    private String id;

    @JsonProperty("memberId")
    private String memberId;

    @NotNull(message = "ownsAgriculturalLand is mandatory")
    @JsonProperty("ownsAgriculturalLand")
    private Boolean ownsAgriculturalLand;

    @JsonProperty("locatedInState")
    private Boolean locatedInState;

    @JsonProperty("district")
    private String district;

    @JsonProperty("blockTown")
    private String blockTown;

    @JsonProperty("wardVillage")
    private String wardVillage;

    @JsonProperty("landUnit")
    private String landUnit;

    @JsonProperty("landValue")
    private String landValue;

    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
