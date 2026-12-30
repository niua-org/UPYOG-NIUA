package org.egov.infra.mdms.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import org.egov.common.contract.request.RequestInfo;

/**
 * Request model for persisting a staged configuration.
 */
@Data
public class ConfigStagingRequest {

    /** Request metadata, including the authenticated user. */
    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    /** Staged configuration to persist. */
    @JsonProperty("configStaging")
    private ConfigStaging configStaging;
}