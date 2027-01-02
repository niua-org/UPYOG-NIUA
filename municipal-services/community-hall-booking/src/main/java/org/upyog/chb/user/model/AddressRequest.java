package org.upyog.chb.user.model;

import digit.models.coremodels.user.AddressV2;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.egov.common.contract.request.RequestInfo;

/**
 * Request envelope for {@code egov-user} {@code POST /address/_create}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddressRequest {

    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    private String uuid;
    private AddressV2 address;
}
