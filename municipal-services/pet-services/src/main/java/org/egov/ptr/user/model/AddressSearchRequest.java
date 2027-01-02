package org.egov.ptr.user.model;

import digit.models.coremodels.user.AddressV2;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.egov.common.contract.request.RequestInfo;

/**
 * Request envelope for {@code egov-user} {@code POST /address/_search}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddressSearchRequest {

    /** Standard UPYOG request metadata. */
    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    /** Numeric address id to look up. */
    private Long id;

    /** Citizen UUID filter. */
    private String uuid;

    /** Tenant identifier filter. */
    private String tenantId;

    /** AddressV2 status filter ({@code active} or {@code inactive}). */
    private String status;
}
