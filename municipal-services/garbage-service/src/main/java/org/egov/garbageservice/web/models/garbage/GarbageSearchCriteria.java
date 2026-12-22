package org.egov.garbageservice.web.models.garbage;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.annotations.CustomSafeHtml;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Filter criteria for searching garbage applications.
 */
@AllArgsConstructor
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class GarbageSearchCriteria {

    @CustomSafeHtml
    @JsonProperty("tenantId")
    private String tenantId;

    @JsonProperty("applicationNumber")
    private List<String> applicationNumber;

    @CustomSafeHtml
    @JsonProperty("applicationNo")
    private String applicationNo;

    @JsonProperty("garbageNumber")
    private List<String> garbageNumber;

    @CustomSafeHtml
    @JsonProperty("garbageNo")
    private String garbageNo;

    @JsonProperty("propertyId")
    private List<String> propertyId;

    @CustomSafeHtml
    @JsonProperty("propertyIdString")
    private String propertyIdString;

    @CustomSafeHtml
    @JsonProperty("ownerUuid")
    private String ownerUuid;

    @JsonProperty("ownerUuids")
    private List<String> ownerUuids;

    @CustomSafeHtml
    @JsonProperty("tenantUuid")
    private String tenantUuid;

    @JsonProperty("tenantUuids")
    private List<String> tenantUuids;

    @CustomSafeHtml
    @JsonProperty("mobileNumber")
    private String mobileNumber;

    /**
     * Filters on ug_gc_application.status (workflow / application status).
     */
    @JsonProperty("status")
    private List<String> status;

    /**
     * Filters on ug_gc_application.connection_status.
     */
    @CustomSafeHtml
    @JsonProperty("connectionStatus")
    private String connectionStatus;

    @JsonProperty("connectionStatuses")
    private List<String> connectionStatuses;

    /**
     * Filters on ug_gc_application.payment_status.
     */
    @CustomSafeHtml
    @JsonProperty("paymentStatus")
    private String paymentStatus;

    @JsonProperty("paymentStatuses")
    private List<String> paymentStatuses;

    @CustomSafeHtml
    @JsonProperty("channel")
    private String channel;

    @CustomSafeHtml
    @JsonProperty("businessService")
    private String businessService;

    @JsonProperty("offset")
    private Long offset;

    @JsonProperty("limit")
    private Long limit;

    @JsonProperty("fromDate")
    private Long fromDate;

    @JsonProperty("toDate")
    private Long toDate;

    @JsonProperty("ids")
    private List<Long> ids;

    @JsonProperty("isOwner")
    private Boolean isOwner;

    @CustomSafeHtml
    @JsonProperty("ownerType")
    private String ownerType;

    @CustomSafeHtml
    @JsonProperty("propertyType")
    private String propertyType;

    @CustomSafeHtml
    @JsonProperty("requestType")
    private String requestType;

    @Builder.Default
    @JsonProperty("isCountCall")
    private Boolean isCountCall = false;

    @Builder.Default
    @JsonProperty("isSchedulerCall")
    private Boolean isSchedulerCall = false;

    @CustomSafeHtml
    @JsonProperty("orderBy")
    @Builder.Default
    private String orderBy = "DESC";

    @JsonProperty("createdBy")
    private List<String> createdBy;

    /** Returns application numbers from the list, or from the single application number. */
    public List<String> getResolvedApplicationNumbers() {
        if (applicationNumber != null && !applicationNumber.isEmpty()) {
            return applicationNumber;
        }
        if (StringUtils.isNotBlank(applicationNo)) {
            return Collections.singletonList(applicationNo);
        }
        return Collections.emptyList();
    }

    /** Returns property ids from the list, or from the single property id. */
    public List<String> getResolvedPropertyIds() {
        if (propertyId != null && !propertyId.isEmpty()) {
            return propertyId;
        }
        if (StringUtils.isNotBlank(propertyIdString)) {
            return Collections.singletonList(propertyIdString);
        }
        return Collections.emptyList();
    }

    /** Returns garbage numbers from the list, or from the single garbage number. */
    public List<String> getResolvedGarbageNumbers() {
        if (garbageNumber != null && !garbageNumber.isEmpty()) {
            return garbageNumber;
        }
        if (StringUtils.isNotBlank(garbageNo)) {
            return Collections.singletonList(garbageNo);
        }
        return Collections.emptyList();
    }

    /** Returns owner uuids from the list, or from the single owner uuid. */
    public List<String> getResolvedOwnerUuids() {
        if (ownerUuids != null && !ownerUuids.isEmpty()) {
            return ownerUuids;
        }
        if (StringUtils.isNotBlank(ownerUuid)) {
            return Collections.singletonList(ownerUuid);
        }
        return Collections.emptyList();
    }

    /** Returns tenant uuids from the list, or from the single tenant uuid. */
    public List<String> getResolvedTenantUuids() {
        if (tenantUuids != null && !tenantUuids.isEmpty()) {
            return tenantUuids;
        }
        if (StringUtils.isNotBlank(tenantUuid)) {
            return Collections.singletonList(tenantUuid);
        }
        return Collections.emptyList();
    }

    /** Returns OWNER or TENANT from owner type, property type, or the owner flag. */
    public String getResolvedOwnerType() {
        if (StringUtils.isNotBlank(ownerType)) {
            return ownerType.toUpperCase();
        }
        if (StringUtils.isNotBlank(propertyType)) {
            return propertyType.toUpperCase();
        }
        if (isOwner != null) {
            return isOwner ? "OWNER" : "TENANT";
        }
        return null;
    }

    /** Returns connection statuses from the list, or from the single status. */
    public List<String> getResolvedConnectionStatuses() {
        if (connectionStatuses != null && !connectionStatuses.isEmpty()) {
            return connectionStatuses;
        }
        if (StringUtils.isNotBlank(connectionStatus)) {
            return Collections.singletonList(connectionStatus);
        }
        return Collections.emptyList();
    }

    /** Returns payment statuses from the list, or from the single status. */
    public List<String> getResolvedPaymentStatuses() {
        if (paymentStatuses != null && !paymentStatuses.isEmpty()) {
            return paymentStatuses;
        }
        if (StringUtils.isNotBlank(paymentStatus)) {
            return Collections.singletonList(paymentStatus);
        }
        return Collections.emptyList();
    }
}
