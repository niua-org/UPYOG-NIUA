package org.egov.garbageservice.web.models.garbage;

import org.egov.garbageservice.web.models.workflow.WorkflowRequest;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.annotations.CustomSafeHtml;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Primary domain model for Garbage Service applications (persisted in ug_gc_application).
 * Merged dummy tables (ug_grbg_application, ug_grbg_old_details) and supports multi-tenant floors.
 */
@AllArgsConstructor
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
@EqualsAndHashCode(exclude = {"id", "auditDetails", "workflow", "childGarbageApplications", "connectionLogs"})
public class GarbageApplication {

    @JsonProperty("id")
    private String id;

    @CustomSafeHtml
    @JsonProperty("ownerUuid")
    private String ownerUuid;

    @CustomSafeHtml
    @JsonProperty("tenantUuid")
    private String tenantUuid;

    @CustomSafeHtml
    @JsonProperty("applicationNo")
    private String applicationNo;

    @CustomSafeHtml
    @JsonProperty("oldGarbageNo")
    private String oldGarbageNo;

    @CustomSafeHtml
    @JsonProperty("garbageNo")
    private String garbageNo;

    @CustomSafeHtml
    @JsonProperty("propertyId")
    private String propertyId;

    @CustomSafeHtml
    @JsonProperty("floorNo")
    private String floorNo;

    /** Returns the property id from this application, or from the property location when it is blank. */
    public String getPropertyId() {
        if (StringUtils.isNotBlank(propertyId)) {
            return propertyId;
        }
        if (propertyLocation != null && StringUtils.isNotBlank(propertyLocation.getPropertyId())) {
            this.propertyId = propertyLocation.getPropertyId();
            return propertyId;
        }
        return propertyId;
    }

    @CustomSafeHtml
    @JsonProperty("status")
    private String status;

    @CustomSafeHtml
    @JsonProperty("connectionStatus")
    @Builder.Default
    private String connectionStatus = "IN_WORKFLOW";

    @JsonProperty("arrears")
    @Builder.Default
    private BigDecimal arrears = BigDecimal.ZERO;

    @CustomSafeHtml
    @JsonProperty("tenantId")
    private String tenantId;

    @CustomSafeHtml
    @JsonProperty("businessService")
    @Builder.Default
    private String businessService = "garbage-service";

    @CustomSafeHtml
    @JsonProperty("channel")
    private String channel;

    @JsonProperty("dueDate")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "dd-MM-yyyy")
    private LocalDate dueDate;

    @CustomSafeHtml
    @JsonProperty("paymentStatus")
    private String paymentStatus;

    @JsonProperty("paymentAmount")
    @Builder.Default
    private BigDecimal paymentAmount = BigDecimal.ZERO;

    @JsonProperty("approvalDate")
    private Long approvalDate;

    @JsonProperty("additionalDetail")
    private JsonNode additionalDetail;

    @JsonProperty("garbageSpecification")
    private GarbageSpecification garbageSpecification;

    @JsonProperty("documents")
    @Builder.Default
    private List<GarbageDocument> documents = new ArrayList<>();

    @JsonProperty("connectionLogs")
    @Builder.Default
    private List<GarbageConnectionLog> connectionLogs = new ArrayList<>();

    @JsonProperty("connectionLog")
    private GarbageConnectionLog connectionLog;

    @JsonProperty("ownerDetails")
    @Builder.Default
    private List<ApplicantDetail> applicantDetails = new ArrayList<>();

    @JsonProperty("propertyLocation")
    private PropertyLocation propertyLocation;

    @JsonProperty("workflow")
    private WorkflowRequest workflow;

    @JsonProperty("auditDetails")
    private AuditDetails auditDetails;

    // Hierarchy & cross-view support
    @JsonProperty("childGarbageApplications")
    @Builder.Default
    @com.fasterxml.jackson.annotation.JsonAlias({"childGarbageAccounts"})
    private List<GarbageApplication> childGarbageApplications = new ArrayList<>();

    @CustomSafeHtml
    @JsonProperty("parentApplicationNo")
    private String parentApplicationNo;

    /** Returns true when this application is for the property owner. */
    @JsonIgnore
    public Boolean getIsOwner() {
        if (garbageSpecification != null && StringUtils.isNotBlank(garbageSpecification.getPropertyType())) {
            return "OWNER".equalsIgnoreCase(garbageSpecification.getPropertyType());
        }
        return tenantUuid == null;
    }

    /** Sets the specification property type to OWNER or TENANT. */
    public void setIsOwner(Boolean isOwner) {
        if (garbageSpecification != null && isOwner != null) {
            garbageSpecification.setPropertyType(isOwner ? "OWNER" : "TENANT");
        }
    }

    /** Returns the floor from this application, or from the specification when it is blank. */
    public String getFloorNo() {
        if (StringUtils.isNotBlank(floorNo)) {
            return floorNo;
        }
        return garbageSpecification != null ? garbageSpecification.getFloorNo() : null;
    }

    /** Sets the floor on the application and on the specification. */
    public void setFloorNo(String floorNo) {
        this.floorNo = floorNo;
        if (garbageSpecification == null) {
            garbageSpecification = new GarbageSpecification();
        }
        garbageSpecification.setFloorNo(floorNo);
    }

    /** Returns true while the connection is not disconnected. */
    @JsonIgnore
    public Boolean getIsActive() {
        return !"DISCONNECTED".equalsIgnoreCase(connectionStatus) && !"PERMANENTLY_DISCONNECTED".equalsIgnoreCase(connectionStatus);
    }
}
