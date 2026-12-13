package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Family member bank account detail contract mapped to {@code ug_family_member_bank_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyMemberBankDetail {

    /** Unique internal UUID primary key of the bank account record. */
    @JsonProperty("id")
    private String id;

    /** Owning member business identifier ({@code ug_family_member.member_id}). */
    @JsonProperty("memberId")
    private String memberId;

    /** Encrypted or masked bank account number. */
    @JsonProperty("accountNo")
    private String accountNo;

    /** Bank IFSC branch code. */
    @JsonProperty("ifscCode")
    private String ifscCode;

    /** Bank institution name. */
    @JsonProperty("bankName")
    private String bankName;

    /** Bank branch name. */
    @JsonProperty("bankBranchName")
    private String bankBranchName;

    /** Account holder full name. */
    @JsonProperty("accountHolderName")
    private String accountHolderName;

    /** Extensible JSON metadata. */
    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    /** Standard UPYOG audit metadata. */
    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
