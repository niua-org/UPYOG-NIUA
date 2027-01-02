package org.egov.infra.mdms.service;

import java.util.List;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigCriteria;

/**
 * Business operations for generic configuration management.
 */
public interface ConfigService {

    /** Creates and publishes a configuration using the default publish action. */
    Config create(Config config, RequestInfo requestInfo);

    /** Creates a configuration as a draft or publishes it for approval. */
    Config create(Config config, RequestInfo requestInfo, String action);

    /** Updates a draft using the default publish action. */
    Config update(Config config, RequestInfo requestInfo);

    /** Updates or publishes an existing draft. */
    Config update(Config config, RequestInfo requestInfo, String action);

    /** Applies a workflow or privileged deployment action to a stored configuration. */
    Config updateWorkflowStatus(Config config, String action, RequestInfo requestInfo);

    /**
     * Searches configurations using scope, optional ID, status, active state and paging filters.
     *
     * @param criteria search filters assembled by the controller
     * @param requestInfo request metadata and caller identity
     * @return matching configurations
     */
    List<Config> search(ConfigCriteria criteria, RequestInfo requestInfo);

    /**
     * Searches configurations with the caller's browser origin for unpublished theme previews.
     *
     * @param criteria search filters assembled by the controller
     * @param requestInfo request metadata and caller identity
     * @param origin browser Origin or Referer header, when supplied
     * @return matching configurations visible to the caller
     */
    List<Config> search(ConfigCriteria criteria, RequestInfo requestInfo, String origin);
}