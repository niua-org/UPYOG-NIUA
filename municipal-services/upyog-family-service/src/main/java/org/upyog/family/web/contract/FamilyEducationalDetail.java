package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Citizen educational qualification contract mapped to {@code ug_family_educational_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyEducationalDetail {

    @JsonProperty("id")
    private String id;

    @JsonProperty("memberId")
    private String memberId;

    @NotBlank(message = "Education qualification is mandatory")
    @JsonProperty("educationQualification")
    private String educationQualification;

    @JsonProperty("institutionName")
    private String institutionName;

    @JsonProperty("passingYear")
    private String passingYear;

    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
