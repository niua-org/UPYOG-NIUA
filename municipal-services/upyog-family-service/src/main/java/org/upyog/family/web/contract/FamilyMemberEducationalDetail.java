package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Family member educational qualification contract mapped to {@code ug_family_member_educational_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyMemberEducationalDetail {

    /** Unique internal UUID primary key of the educational record. */
    @JsonProperty("id")
    private String id;

    /** Owning member business identifier ({@code ug_family_member.member_id}). */
    @JsonProperty("memberId")
    private String memberId;

    /** Highest or declared educational qualification code/label. */
    @NotBlank(message = "Education qualification is mandatory")
    @JsonProperty("educationQualification")
    private String educationQualification;

    /** Name of school, college, university, ITI, or polytechnic institution. */
    @JsonProperty("institutionName")
    private String institutionName;

    /** Passing year or date string. */
    @JsonProperty("passingYear")
    private String passingYear;

    /** Extensible JSON metadata. */
    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    /** Standard UPYOG audit metadata. */
    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
