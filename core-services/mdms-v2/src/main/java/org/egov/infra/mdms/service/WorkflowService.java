package org.egov.infra.mdms.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.model.Config;

public interface WorkflowService {


    /**
     * Creates workflow instance for theme configuration update.
     */
    String createWorkflow(
            Config config,
            RequestInfo requestInfo
    );


    /**
     * Transitions workflow state for approve/reject action.
     */
    String transitionWorkflow(
            Config config,
            RequestInfo requestInfo,
            String action
    );

}
