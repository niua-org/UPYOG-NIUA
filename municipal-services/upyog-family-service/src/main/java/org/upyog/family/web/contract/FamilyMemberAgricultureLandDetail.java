package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Family member agricultural landholding contract mapped to {@code ug_family_member_agriculture_land_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyMemberAgricultureLandDetail {

    /** Unique internal UUID primary key of the agricultural land record. */
    @JsonProperty("id")
    private String id;

    /** Owning member business identifier ({@code ug_family_member.member_id}). */
    @JsonProperty("memberId")
    private String memberId;

    /** Flag indicating whether the member owns agricultural land. */
    @NotNull(message = "ownsAgriculturalLand is mandatory")
    @JsonProperty("ownsAgriculturalLand")
    private Boolean ownsAgriculturalLand;

    /** Flag indicating whether the agricultural land is located in the state. */
    @JsonProperty("locatedInState")
    private Boolean locatedInState;

    /** District name where the land is located. */
    @JsonProperty("district")
    private String district;

    /** Block or town name where the land is located. */
    @JsonProperty("blockTown")
    private String blockTown;

    /** Ward or village name where the land is located. */
    @JsonProperty("wardVillage")
    private String wardVillage;

    /** Measurement unit of land area (e.g. ACRE, BIGHA, BISWA). */
    @JsonProperty("landUnit")
    private String landUnit;

    /** Reported land area or valuation value. */
    @JsonProperty("landValue")
    private String landValue;

    /** Extensible JSON metadata. */
    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    /** Standard UPYOG audit metadata. */
    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
