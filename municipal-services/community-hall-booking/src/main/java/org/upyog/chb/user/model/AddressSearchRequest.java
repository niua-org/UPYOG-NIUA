package org.upyog.chb.user.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.egov.common.contract.request.RequestInfo;

/**
 * Request envelope for {@code egov-user} {@code POST /address/_search}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddressSearchRequest {

    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    private Long id;
    private String uuid;
    private String tenantId;
    private String status;
}
