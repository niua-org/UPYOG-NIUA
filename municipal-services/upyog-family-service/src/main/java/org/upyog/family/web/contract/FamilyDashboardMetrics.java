package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/**
 * Household summary and full detail metrics model for family dashboard presentation in UPYOG.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyDashboardMetrics {

    @JsonProperty("id")
    private String id;

    @JsonProperty("familyId")
    private String familyId;

    @JsonProperty("tenantId")
    private String tenantId;

    @JsonProperty("familyStatus")
    private String familyStatus;

    @JsonProperty("applicationStatus")
    private String applicationStatus;

    @JsonProperty("applicationNo")
    private String applicationNo;

    @JsonProperty("approvedBy")
    private String approvedBy;

    @JsonProperty("approvalDate")
    private Long approvalDate;

    @JsonProperty("familyCertificateId")
    private String familyCertificateId;

    @JsonProperty("familyAddressPropertyId")
    private String familyAddressPropertyId;

    @JsonProperty("familySource")
    private String familySource;

    @JsonProperty("familyType")
    private String familyType;

    @JsonProperty("category")
    private String category;

    @JsonProperty("headUserUuid")
    private String headUserUuid;

    @JsonProperty("headName")
    private String headName;

    @JsonProperty("totalMembersCount")
    private int totalMembersCount;

    @JsonProperty("activeMembersCount")
    private int activeMembersCount;

    @JsonProperty("verifiedMembersCount")
    private int verifiedMembersCount;

    @JsonProperty("documentsCount")
    private int documentsCount;

    @JsonProperty("lineageEventsCount")
    private int lineageEventsCount;

    @JsonProperty("totalPropertiesCount")
    private int totalPropertiesCount;

    @JsonProperty("totalVehiclesCount")
    private int totalVehiclesCount;

    @JsonProperty("totalAnnualIncome")
    private BigDecimal totalAnnualIncome;

    @JsonProperty("activeMembers")
    private List<FamilyMember> activeMembers;

    @JsonProperty("members")
    private List<FamilyMember> members;

    @JsonProperty("documents")
    private List<FamilyDocument> documents;

    @JsonProperty("recentLineage")
    private List<FamilyLineage> recentLineage;

    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;
}
