package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Family member place-of-birth and state residency contract mapped to {@code ug_family_member_pob_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyMemberPobDetail {

    /** Unique internal UUID primary key of the place-of-birth record. */
    @JsonProperty("id")
    private String id;

    /** Owning member business identifier ({@code ug_family_member.member_id}). */
    @JsonProperty("memberId")
    private String memberId;

    /** Locality classification ({@code URBAN} or {@code RURAL}). */
    @NotBlank(message = "Area type (URBAN/RURAL) is mandatory")
    @JsonProperty("areaType")
    private String areaType;

    /** City name of birthplace. */
    @JsonProperty("city")
    private String city;

    /** District name of birthplace. */
    @JsonProperty("district")
    private String district;

    /** Locality or block name of birthplace. */
    @JsonProperty("locality")
    private String locality;

    /** Village name of birthplace (applicable when {@code areaType = RURAL}). */
    @JsonProperty("village")
    private String village;

    /** State residency tenure indicator (e.g. {@code BY_BIRTH} or year). */
    @JsonProperty("residingInStateSince")
    private String residingInStateSince;

    /** Extensible JSON metadata. */
    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    /** Standard UPYOG audit metadata. */
    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
