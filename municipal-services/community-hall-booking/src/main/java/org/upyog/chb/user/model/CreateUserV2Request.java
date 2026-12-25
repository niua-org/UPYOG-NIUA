package org.upyog.chb.user.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.egov.common.contract.request.RequestInfo;

/**
 * Request envelope for creating a citizen user in {@code egov-user}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateUserV2Request {

    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    private UserV2 user;
}
