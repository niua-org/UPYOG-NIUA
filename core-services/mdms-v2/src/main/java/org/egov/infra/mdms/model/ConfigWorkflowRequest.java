package org.egov.infra.mdms.model;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import org.egov.common.contract.request.RequestInfo;


/**
 * Request model for configuration create, update, search and workflow actions.
 */
@Data
public class ConfigWorkflowRequest {

    /**
     * Configuration on which the operation is performed.
     */
    @JsonAlias({"configStaging", "config"})
    private Config config;

    /** Operation requested for the configuration. */
    private String action;

    /** Zero-based result offset for searches. */
    private Integer offset;

    /** Maximum number of search results to return. */
    private Integer limit;

    /** Request metadata, including the authenticated user. */
    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;
}