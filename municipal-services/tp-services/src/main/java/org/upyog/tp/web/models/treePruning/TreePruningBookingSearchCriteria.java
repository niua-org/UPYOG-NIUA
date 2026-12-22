package org.upyog.tp.web.models.treePruning; // NOSONAR java:S120

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.util.List;

/**
 * Model/DTO representing TreePruningBookingSearchCriteria in the Tree Pruning Services module.
 */
@AllArgsConstructor
@NoArgsConstructor
@SuppressWarnings("java:S120")
@Getter
@Setter
@Builder
@ToString
public class TreePruningBookingSearchCriteria {
    @JsonProperty("tenantId")
    private String tenantId;

    @JsonProperty("status")
    private String status;

    @JsonProperty("bookingNo")
    private String bookingNo;

    @JsonProperty("mobileNumber")
    private String mobileNumber;

    @JsonProperty("localityCode")
    private String localityCode;

    @JsonProperty("offset")
    private Integer offset;

    @JsonProperty("limit")
    private Integer limit;

    // @ValidDate
    @JsonProperty("fromDate")
    private String fromDate;

    // @ValidDate
    @JsonProperty("toDate")
    private String toDate;

    private boolean isCountCall;

    @JsonProperty("createdBy")
    @JsonIgnore
    private List<String> createdBy;

    @JsonProperty("userUuids")
    @JsonIgnore
    private List<String> userUuids;

    public boolean isEmpty() {
        return (this.tenantId == null && this.status == null && this.bookingNo == null
                && this.mobileNumber == null
                && this.fromDate == null && this.toDate == null && this.createdBy==null
                && this.userUuids == null && localityCode==null);
    }

    public boolean tenantIdOnly() {
        return (this.tenantId != null && this.status == null && this.bookingNo == null
                && this.mobileNumber == null
                && this.fromDate == null && this.toDate == null && this.createdBy==null
                && this.userUuids == null && this.localityCode==null);
    }
}
