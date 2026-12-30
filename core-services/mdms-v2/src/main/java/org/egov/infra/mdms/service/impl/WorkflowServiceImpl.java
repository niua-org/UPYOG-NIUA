package org.egov.infra.mdms.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.WorkflowProcessInstance;
import org.egov.infra.mdms.model.WorkflowRequest;
import org.egov.infra.mdms.service.WorkflowService;
import org.egov.infra.mdms.constants.ConfigConstants;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class WorkflowServiceImpl implements WorkflowService {
    private final ApplicationConfig applicationConfig;
    private final RestTemplate restTemplate;

    /**
     * Creates the workflow service with the shared REST client.
     *
     * @param applicationConfig workflow endpoint and routing configuration
     * @param restTemplate shared, timeout-configured REST client
     */
    public WorkflowServiceImpl(ApplicationConfig applicationConfig, RestTemplate restTemplate) {
        this.applicationConfig = applicationConfig;
        this.restTemplate = restTemplate;
    }

    /**
     * Starts the approval workflow for a configuration.
     *
     * @param config configuration being submitted
     * @param requestInfo authenticated request information
     * @return workflow instance identifier
     */
    @Override
    public String createWorkflow(Config config, RequestInfo requestInfo) {
        WorkflowProcessInstance process = buildProcess(config, "INITIATE");
        process.setComment("Config update");

        return executeWorkflow(process, requestInfo, config.getId());
    }

    /**
     * Applies an approval or rejection action to an existing workflow.
     *
     * @param config persisted configuration
     * @param requestInfo authenticated request information
     * @param action workflow action
     * @return workflow instance identifier
     */
    @Override
    public String transitionWorkflow(
            Config config,
            RequestInfo requestInfo,
            String action) {

        WorkflowProcessInstance process = buildProcess(config, action);
        process.setComment("Config " + action);

        return executeWorkflow(process, requestInfo, config.getId());
    }

    private WorkflowProcessInstance buildProcess(Config config, String action) {
        WorkflowProcessInstance process = new WorkflowProcessInstance();

        process.setBusinessId(config.getId());
        process.setTenantId(config.getTenantId());
        process.setBusinessService(resolveBusinessService(config));
        process.setModuleName(applicationConfig.getConfigWorkflowModule());
        process.setAction(action);

        return process;
    }

    private String resolveBusinessService(Config config) {
        String businessService = config.getBusinessService();
        if (businessService == null || businessService.isBlank()) {
            return applicationConfig.getConfigBusinessService();
        }

        if (applicationConfig.getConfigBusinessService().equalsIgnoreCase(businessService)
                || (ConfigConstants.THEME_CONFIG_TYPE.equalsIgnoreCase(config.getConfigType())
                && applicationConfig.getLegacyThemeBusinessService().equalsIgnoreCase(businessService))) {
            return businessService;
        }

        throw new CustomException(
                ConfigConstants.CONFIG_WORKFLOW_SERVICE_INVALID,
                ConfigConstants.CONFIG_WORKFLOW_SERVICE_INVALID_MESSAGE);
    }

    @SuppressWarnings("unchecked")
    private String executeWorkflow(
            WorkflowProcessInstance process,
            RequestInfo requestInfo,
            String configId) {

        String url = applicationConfig.getWorkflowHost()
                + applicationConfig.getWorkflowTransitionEndpoint();

        List<WorkflowProcessInstance> processInstances = new ArrayList<>();
        processInstances.add(process);

        WorkflowRequest request = new WorkflowRequest();
        request.setRequestInfo(requestInfo);
        request.setProcessInstances(processInstances);

        log.info("Submitting config workflow action {} for configId {}", process.getAction(), configId);

        Map<String, Object> response;
        try {
            response = restTemplate.postForObject(url, request, Map.class);
        } catch (RestClientException exception) {
            log.error("Workflow request failed for configId {}", configId, exception);
            throw new CustomException(
                    ConfigConstants.CONFIG_WORKFLOW_ERROR,
                    ConfigConstants.CONFIG_WORKFLOW_ERROR_MESSAGE);
        }

        if (response != null && response.get("ProcessInstances") instanceof List) {
            List<Map<String, Object>> instances =
                    (List<Map<String, Object>>) response.get("ProcessInstances");

            if (!instances.isEmpty() && instances.get(0).get("id") != null) {
                return String.valueOf(instances.get(0).get("id"));
            }
        }

        throw new CustomException(
                ConfigConstants.CONFIG_WORKFLOW_RESPONSE_INVALID,
                ConfigConstants.CONFIG_WORKFLOW_RESPONSE_INVALID_MESSAGE);
    }
}
