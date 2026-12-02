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
import org.upyog.family.web.contract.FamilyAgricultureLandDetail;
import org.upyog.family.web.contract.FamilyBankDetail;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyEducationalDetail;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.FamilyPobDetail;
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

    @JsonProperty("voterIdIssueDate")
    private String voterIdIssueDate;

    @JsonProperty("voterEroState")
    private String voterEroState;

    @JsonProperty("isDivyang")
    private Boolean isDivyang;

    @JsonProperty("divyangType")
    private String divyangType;

    @JsonProperty("divyangPercentage")
    private BigDecimal divyangPercentage;

    @JsonProperty("divyangDocFilestoreId")
    private String divyangDocFilestoreId;

    @JsonProperty("divyangCertificateIssuedBy")
    private String divyangCertificateIssuedBy;

    @JsonProperty("divyangCertificateValidity")
    private String divyangCertificateValidity;

    @JsonProperty("bankDetails")
    private List<FamilyBankDetail> bankDetails;

    @JsonProperty("agricultureLandDetails")
    private List<FamilyAgricultureLandDetail> agricultureLandDetails;

    @JsonProperty("educationalDetails")
    private List<FamilyEducationalDetail> educationalDetails;

    @JsonProperty("pobDetails")
    private List<FamilyPobDetail> pobDetails;

    @JsonProperty("relationDetails")
    private List<FamilyMemberRelationDetail> relationDetails;

    @JsonProperty("documents")
    private List<FamilyDocument> documents;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
