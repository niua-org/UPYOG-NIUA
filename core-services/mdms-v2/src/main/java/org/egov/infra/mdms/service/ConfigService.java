package org.egov.infra.mdms.service;

import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.model.Config;

public interface ConfigService {

    Config create(Config config, RequestInfo requestInfo);

    Config create(Config config, RequestInfo requestInfo, String action);

    Config update(Config config, RequestInfo requestInfo);

    Config update(Config config, RequestInfo requestInfo, String action);

    Config updateWorkflowStatus(Config config, String action, RequestInfo requestInfo);

    List<Config> search(
            String tenantId,
            String configType,
            String environment,
            String themeType,
            Boolean isActive);
}
