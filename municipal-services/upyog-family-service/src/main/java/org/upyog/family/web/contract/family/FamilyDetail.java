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
import org.upyog.family.web.contract.FamilyAddressDetail;
import org.upyog.family.web.contract.FamilyDocument;

import java.util.ArrayList;
import java.util.List;

/**
 * Detailed family unit aggregate encapsulating household attributes and enriched member details.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FamilyDetail {

    @JsonProperty("id")
    private String id;

    @JsonProperty("familyId")
    private String familyId;

    @JsonProperty("tenantId")
    private String tenantId;

    @JsonProperty("headUserUuid")
    private String headUserUuid;

    @JsonProperty("headName")
    private String headName;

    @JsonProperty("category")
    private String category;

    @JsonProperty("status")
    private String status;

    @JsonProperty("applicationStatus")
    private String applicationStatus;

    @JsonProperty("applicationNo")
    private String applicationNo;

    @JsonProperty("familyAddressPropertyId")
    private String familyAddressPropertyId;

    @JsonProperty("familySource")
    private String familySource;

    @JsonProperty("occupation")
    private String occupation;

    @JsonProperty("addressDetails")
    @Builder.Default
    private List<FamilyAddressDetail> addressDetails = new ArrayList<>();

    @JsonProperty("documents")
    @Builder.Default
    private List<FamilyDocument> documents = new ArrayList<>();

    @JsonProperty("members")
    @Builder.Default
    private List<FamilyMemberDetail> members = new ArrayList<>();

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
