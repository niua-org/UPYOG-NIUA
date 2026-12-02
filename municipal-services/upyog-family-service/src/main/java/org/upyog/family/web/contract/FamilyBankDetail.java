package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Citizen bank account detail contract mapped to {@code ug_family_bank_details}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyBankDetail {

    @JsonProperty("id")
    private String id;

    @JsonProperty("memberId")
    private String memberId;

    @JsonProperty("accountNo")
    private String accountNo;

    @JsonProperty("ifscCode")
    private String ifscCode;

    @JsonProperty("bankName")
    private String bankName;

    @JsonProperty("bankBranchName")
    private String bankBranchName;

    @JsonProperty("accountHolderName")
    private String accountHolderName;

    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
