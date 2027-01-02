package org.egov.infra.mdms.service;

import java.util.List;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.model.Config;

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

    /** Searches configurations using scope, status, active-state and paging filters. */
    List<Config> search(
            String tenantId,
            String configType,
            String environment,
            String themeType,
            String businessService,
            String module,
            String status,
            Boolean isActive,
            int offset,
            int limit,
            RequestInfo requestInfo);
}
