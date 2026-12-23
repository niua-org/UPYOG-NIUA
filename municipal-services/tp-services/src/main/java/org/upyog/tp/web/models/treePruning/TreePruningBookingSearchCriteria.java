package org.upyog.tp.web.models.treePruning; // NOSONAR java:S120

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.util.List;

/**
 * Query criteria for filtering, scoping, and paginating Tree Pruning booking searches and counts.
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

    @JsonProperty("localityCodes")
    private List<String> localityCodes;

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

    /**
     * Returns {@code true} if no search filter fields are set.
     *
     * @return {@code true} when all filter fields are {@code null}
     */
    public boolean isEmpty() {
        return (this.tenantId == null && this.status == null && this.bookingNo == null
                && this.mobileNumber == null
                && this.fromDate == null && this.toDate == null && this.createdBy==null
                && this.userUuids == null && this.localityCode == null && this.localityCodes == null);
    }

    /**
     * Returns {@code true} if only {@code tenantId} is set and all other filter fields are {@code null}.
     *
     * @return {@code true} when only {@code tenantId} is present
     */
    public boolean tenantIdOnly() {
        return (this.tenantId != null && this.status == null && this.bookingNo == null
                && this.mobileNumber == null
                && this.fromDate == null && this.toDate == null && this.createdBy==null
                && this.userUuids == null && this.localityCode == null && this.localityCodes == null);
    }
}
