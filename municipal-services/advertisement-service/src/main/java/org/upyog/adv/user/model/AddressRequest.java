package org.upyog.adv.user.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.egov.common.contract.request.RequestInfo;

/**
 * Request envelope for {@code egov-user} {@code POST /address/_create}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddressRequest {

    /** Standard UPYOG request metadata. */
    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    /** Citizen UUID for whom the address is being created. */
    private String uuid;
    /** Address payload to persist in {@code egov-user}. */
    private AddressV2 address;
}
