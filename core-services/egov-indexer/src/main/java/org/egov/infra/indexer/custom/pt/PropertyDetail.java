package org.egov.infra.indexer.custom.pt;

import java.math.BigDecimal;
import java.util.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.validation.annotation.Validated;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * PropertyDetail
 */
@Validated
@jakarta.annotation.Generated(value = "org.egov.codegen.SpringBootCodegen", date = "2018-05-11T14:12:44.497+05:30")

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PropertyDetail   {
       /* @JsonProperty("id")
        private String id;*/

              /**
   * Source of a assessment data. The properties will be created in a system based on the data avaialble in their manual records or during field survey. There can be more from client to client.
   */

        @JsonProperty("institution")
        private Institution institution;

        @Size(max=256)
        @JsonProperty("tenantId")
        private String tenantId;

        @JsonProperty("citizenInfo")
        private OwnerInfo citizenInfo;


        public enum SourceEnum {
    MUNICIPAL_RECORDS("MUNICIPAL_RECORDS"),
    
    FIELD_SURVEY("FIELD_SURVEY");

    private String value;

    SourceEnum(String value) {
      this.value = value;
    }

    @Override
    @JsonValue
    public String toString() {
      return String.valueOf(value);
    }

    @JsonCreator
    public static SourceEnum fromValue(String text) {
      for (SourceEnum b : SourceEnum.values()) {
        if (String.valueOf(b.value).equals(text)) {
          return b;
        }
      }
      return null;
    }
  }

        @JsonProperty("source")
        private SourceEnum source;

        @Size(max=64)
        @JsonProperty("usage")
        private String usage;

        @JsonProperty("noOfFloors")
        private Long noOfFloors;

        @JsonProperty("landArea")
        private Float landArea;

        @JsonProperty("buildUpArea")
        private Float buildUpArea;

        @JsonProperty("units")
        private List<Unit> units;

        @JsonProperty("documents")
        @Valid
        private Set<Document> documents;

        @JsonProperty("additionalDetails")
        private Object additionalDetails;

        @NotNull
        @Size(max=64)
        @JsonProperty("financialYear")
        private String financialYear;

        @Size(max=64)
        @JsonProperty("propertyType")
        private String propertyType;

        @Size(max=64)
        @JsonProperty("propertySubType")
        private String propertySubType;

        @Size(max=64)
        @JsonProperty("assessmentNumber")
        private String assessmentNumber;

        @JsonProperty("assessmentDate")
        private Long assessmentDate;

        @Size(max=64)
        @JsonProperty("usageCategoryMajor")
        private String usageCategoryMajor;

        @Size(max=64)
        @JsonProperty("usageCategoryMinor")
        private String usageCategoryMinor;

        @Size(max=64)
        @JsonProperty("ownershipCategory")
        private String ownershipCategory;

        @Size(max=64)
        @JsonProperty("subOwnershipCategory")
        private String subOwnershipCategory;

        @JsonProperty("adhocExemption")
        private BigDecimal adhocExemption;

        @JsonProperty("adhocPenalty")
        private BigDecimal adhocPenalty;

        @Size(max=1024)
        @JsonProperty("adhocExemptionReason")
        private String adhocExemptionReason;

        @Size(max=1024)
        @JsonProperty("adhocPenaltyReason")
        private String adhocPenaltyReason;

        @JsonProperty("owners")
        @Valid
        @NotNull
        @Size(min=1)
        private Set<OwnerInfo> owners;


        @JsonProperty("auditDetails")
        private AuditDetails auditDetails;

        @JsonProperty("calculation")
        private Calculation calculation;



    /**
   * Property can be created from different channels Eg. System (properties created by ULB officials), CFC Counter (From citizen faciliation counters) etc. Here we are defining some known channels, there can be more client to client.
   */
  public enum ChannelEnum {
    SYSTEM("SYSTEM"),
    
    CFC_COUNTER("CFC_COUNTER"),
    
    CITIZEN("CITIZEN"),
    
    DATA_ENTRY("DATA_ENTRY"),
    
    MIGRATION("MIGRATION");

    private String value;

    ChannelEnum(String value) {
      this.value = value;
    }

    @Override
    @JsonValue
    public String toString() {
      return String.valueOf(value);
    }

    @JsonCreator
    public static ChannelEnum fromValue(String text) {
      for (ChannelEnum b : ChannelEnum.values()) {
        if (String.valueOf(b.value).equals(text)) {
          return b;
        }
      }
      return null;
    }
  }

        @JsonProperty("channel")
        private ChannelEnum channel;


        public PropertyDetail addUnitsItem(Unit unitsItem) {
            if (this.units == null) {
            this.units = new ArrayList<>();
            }
            if(!this.units.contains(unitsItem))
                this.units.add(unitsItem);
        return this;
        }

        public PropertyDetail addDocumentsItem(Document documentsItem) {
            if (this.documents == null) {
            this.documents = new HashSet<>();
            }
        this.documents.add(documentsItem);
        return this;
        }


    public PropertyDetail addOwnersItem(OwnerInfo ownersItem) {
        if (this.owners == null) {
            this.owners = new HashSet<>();
        }
        this.owners.add(ownersItem);
        return this;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PropertyDetail that)) {
            return false;
        }
        return Objects.equals(noOfFloors, that.noOfFloors)
                && Objects.equals(landArea, that.landArea)
                && Objects.equals(buildUpArea, that.buildUpArea)
                && Objects.equals(assessmentDate, that.assessmentDate)
                && Objects.equals(institution, that.institution)
                && Objects.equals(tenantId, that.tenantId)
                && Objects.equals(citizenInfo, that.citizenInfo)
                && source == that.source
                && Objects.equals(usage, that.usage)
                && Objects.equals(units, that.units)
                && Objects.equals(documents, that.documents)
                && Objects.equals(additionalDetails, that.additionalDetails)
                && Objects.equals(financialYear, that.financialYear)
                && Objects.equals(propertyType, that.propertyType)
                && Objects.equals(propertySubType, that.propertySubType)
                && Objects.equals(assessmentNumber, that.assessmentNumber)
                && Objects.equals(usageCategoryMajor, that.usageCategoryMajor)
                && Objects.equals(usageCategoryMinor, that.usageCategoryMinor)
                && Objects.equals(ownershipCategory, that.ownershipCategory)
                && Objects.equals(subOwnershipCategory, that.subOwnershipCategory)
                && Objects.equals(adhocExemption, that.adhocExemption)
                && Objects.equals(adhocPenalty, that.adhocPenalty)
                && Objects.equals(adhocExemptionReason, that.adhocExemptionReason)
                && Objects.equals(adhocPenaltyReason, that.adhocPenaltyReason)
                && Objects.equals(owners, that.owners)
                && Objects.equals(auditDetails, that.auditDetails)
                && Objects.equals(calculation, that.calculation)
                && channel == that.channel;
    }

    @Override
    public int hashCode() {
        return Objects.hash(noOfFloors, landArea, buildUpArea, assessmentDate, institution, tenantId, citizenInfo,
                source, usage, units, documents, additionalDetails, financialYear, propertyType, propertySubType,
                assessmentNumber, usageCategoryMajor, usageCategoryMinor, ownershipCategory, subOwnershipCategory,
                adhocExemption, adhocPenalty, adhocExemptionReason, adhocPenaltyReason, owners, auditDetails,
                calculation, channel);
    }

}

