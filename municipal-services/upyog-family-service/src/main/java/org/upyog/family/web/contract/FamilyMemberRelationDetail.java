package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Citizen parental/spouse relation detail contract mapped to {@code ug_family_member_relation_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyMemberRelationDetail {

    @JsonProperty("id")
    private String id;

    @JsonProperty("memberId")
    private String memberId;

    @NotBlank(message = "Relation type (FATHER/MOTHER/SPOUSE) is mandatory")
    @JsonProperty("relationType")
    private String relationType;

    @NotNull(message = "isAlive flag is mandatory")
    @JsonProperty("isAlive")
    private Boolean isAlive;

    @NotBlank(message = "First name is mandatory")
    @JsonProperty("firstName")
    private String firstName;

    @JsonProperty("lastName")
    private String lastName;

    @JsonProperty("aadhaarNumber")
    private String aadhaarNumber;

    /**
     * Date of demise formatted as {@code YYYY-MM-DD} when {@code isAlive = false}.
     */
    @JsonProperty("deathDate")
    private String deathDate;

    @JsonProperty("deathCertificateFilestoreId")
    private String deathCertificateFilestoreId;

    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
