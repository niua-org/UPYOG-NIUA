package org.egov.infra.mdms.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.egov.common.contract.response.ResponseInfo;

import java.util.List;

/**
 * Response model for generic configuration APIs.
 *
 * The unwrapped configuration preserves the existing single-config response
 * fields while the Configs list provides the standard MDMS response shape.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfigResponse {

    /** Request processing result metadata. */
    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    /** Configurations returned by the operation. */
    @JsonProperty("Configs")
    private List<Config> configs;

    /** Legacy success message returned by the create endpoint. */
    @JsonProperty("Status")
    private String statusMessage;

    /** Single configuration, flattened for compatibility with existing clients. */
    @JsonUnwrapped
    private Config config;
}
