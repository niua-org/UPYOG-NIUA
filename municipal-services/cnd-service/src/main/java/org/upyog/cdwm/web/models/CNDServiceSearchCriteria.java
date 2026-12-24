package org.upyog.cdwm.web.models;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
@ToString(of = {"tenantId", "status", "applicationNumber", "locality", "offset", "limit"})
public class CNDServiceSearchCriteria {
    @JsonProperty("tenantId")
    private String tenantId;

    @JsonProperty("status")
    private String status;

    @JsonProperty("applicationNumber")
    private String applicationNumber;

    @JsonProperty("mobileNumber")
    private String mobileNumber;
    
    @JsonProperty("locality")
    private String locality;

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

    @JsonProperty("isUserDetailRequired")
    private Boolean isUserDetailRequired = false; // default value is false

    public boolean isEmpty() {
        return (this.tenantId == null && this.status == null && this.applicationNumber == null
                && this.mobileNumber == null
                && this.fromDate == null && this.toDate == null && this.createdBy == null
                && this.userUuids == null);
    }

    public boolean tenantIdOnly() {
        return (this.tenantId != null && this.status == null && this.applicationNumber == null
                && this.mobileNumber == null
                && this.fromDate == null && this.toDate == null && this.createdBy == null
                && this.userUuids == null);
    }
}
