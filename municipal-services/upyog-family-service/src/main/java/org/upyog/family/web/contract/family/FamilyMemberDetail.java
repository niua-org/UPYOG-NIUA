package org.upyog.family.web.contract.family;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyMemberAgricultureLandDetail;
import org.upyog.family.web.contract.FamilyMemberBankDetail;
import org.upyog.family.web.contract.FamilyMemberEducationalDetail;
import org.upyog.family.web.contract.FamilyMemberPobDetail;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.upyog.family.web.contract.UserProperty;
import org.upyog.family.web.contract.UserVehicleDetail;

import java.math.BigDecimal;
import java.util.List;

/**
 * Detailed family member payload encapsulating membership metadata, enriched citizen profile
 * from {@code egov-user}, and member assets declared in {@code upyog-family-service}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FamilyMemberDetail {

    @JsonProperty("id")
    private String id;

    @JsonProperty("memberId")
    private String memberId;

    @JsonProperty("familyId")
    private String familyId;

    @JsonProperty("tenantId")
    private String tenantId;

    @JsonProperty("userUuid")
    private String userUuid;

    @JsonProperty("relationshipWithHead")
    private String relationshipWithHead;

    @JsonProperty("isHead")
    private Boolean isHead;

    @JsonProperty("isVerified")
    private Boolean isVerified;

    @JsonProperty("active")
    private Boolean active;

    @JsonProperty("status")
    private String status;

    @JsonProperty("profile")
    private CitizenProfile profile;

    @JsonProperty("properties")
    private List<UserProperty> properties;

    @JsonProperty("incomes")
    private List<UserIncomeDetail> incomes;

    @JsonProperty("vehicles")
    private List<UserVehicleDetail> vehicles;

    @JsonProperty("residingInIndia")
    private Boolean residingInIndia;

    @JsonProperty("maritalStatus")
    private String maritalStatus;

    @JsonProperty("isVoterInState")
    private Boolean isVoterInState;

    @JsonProperty("voterIdNumber")
    private String voterIdNumber;

    @JsonProperty("voterIdDocFilestoreId")
    private String voterIdDocFilestoreId;

    /** Voter ID certificate issue date ({@code YYYY-MM-DD}). */
    @JsonProperty("voterIdIssueDate")
    private String voterIdIssueDate;

    /** Name or designation of the Electoral Registration Officer of State. */
    @JsonProperty("voterElectoralRegistrationOfficer")
    private String voterElectoralRegistrationOfficer;

    /** Flag indicating whether the member is Divyang (person with disability). */
    @JsonProperty("isDivyang")
    private Boolean isDivyang;

    /** Divyang classification ({@code PERMANENT}, {@code TEMPORARY}, {@code PARTIAL}). */
    @JsonProperty("divyangType")
    private String divyangType;

    /** Certified disability percentage. */
    @JsonProperty("divyangPercentage")
    private BigDecimal divyangPercentage;

    /** Divyang certificate FileStore ID. */
    @JsonProperty("divyangDocFilestoreId")
    private String divyangDocFilestoreId;

    /** Issuing authority name for the Divyang certificate. */
    @JsonProperty("divyangCertificateIssuedBy")
    private String divyangCertificateIssuedBy;

    /** Divyang certificate validity date ({@code YYYY-MM-DD}). */
    @JsonProperty("divyangCertificateValidity")
    private String divyangCertificateValidity;

    /** Bank account details for this family member. */
    @JsonProperty("bankDetails")
    private List<FamilyMemberBankDetail> bankDetails;

    /** Agricultural landholding details for this family member. */
    @JsonProperty("agricultureLandDetails")
    private List<FamilyMemberAgricultureLandDetail> agricultureLandDetails;

    /** Educational qualification details for this family member. */
    @JsonProperty("educationalDetails")
    private List<FamilyMemberEducationalDetail> educationalDetails;

    /** Place-of-birth and state residency details for this family member. */
    @JsonProperty("pobDetails")
    private List<FamilyMemberPobDetail> pobDetails;

    /** Parent and spouse relation details for this family member. */
    @JsonProperty("relationDetails")
    private List<FamilyMemberRelationDetail> relationDetails;

    /** Member-level documents attached from {@code ug_family_document}. */
    @JsonProperty("documents")
    private List<FamilyDocument> documents;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
