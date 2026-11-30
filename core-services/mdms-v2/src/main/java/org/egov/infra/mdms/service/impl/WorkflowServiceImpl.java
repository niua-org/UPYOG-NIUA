package org.egov.infra.mdms.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.WorkflowProcessInstance;
import org.egov.infra.mdms.model.WorkflowRequest;
import org.egov.infra.mdms.service.WorkflowService;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class WorkflowServiceImpl implements WorkflowService {

    private static final String THEME_CONFIG_TYPE = "THEME";
    private static final String DEFAULT_MODULE = "MDMS";

    private final ApplicationConfig applicationConfig;
    private final RestTemplate restTemplate;

    public WorkflowServiceImpl(ApplicationConfig applicationConfig) {
        this.applicationConfig = applicationConfig;
        this.restTemplate = new RestTemplate();
    }

    @Override
    public String createWorkflow(Config config, RequestInfo requestInfo) {
        WorkflowProcessInstance process = buildProcess(config, "INITIATE");
        process.setComment("Config update");

        return executeWorkflow(process, requestInfo, config.getId());
    }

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
        process.setModuleName(
                config.getModule() == null || config.getModule().isBlank()
                        ? DEFAULT_MODULE
                        : config.getModule());
        process.setAction(action);

        return process;
    }

    private String resolveBusinessService(Config config) {
        // FORM reuses the existing generic configuration approval workflow.
        if ("FORM".equalsIgnoreCase(config.getConfigType())) {
            return applicationConfig.getConfigBusinessService();
        }

        // Preserve the original THEME and other configuration behavior.
        if (config.getBusinessService() != null
                && !config.getBusinessService().isBlank()) {
            return config.getBusinessService();
        }

        if (THEME_CONFIG_TYPE.equalsIgnoreCase(config.getConfigType())) {
            return applicationConfig.getConfigBusinessService();
        }

        throw new IllegalArgumentException(
                "businessService is mandatory for configType: " + config.getConfigType());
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

        log.info("Config workflow request for configId {}: {}", configId, request);

        Map<String, Object> response = restTemplate.postForObject(
                url,
                request,
                Map.class);

        log.info("Config workflow response for configId {}: {}", configId, response);

        if (response != null && response.get("ProcessInstances") instanceof List) {
            List<Map<String, Object>> instances =
                    (List<Map<String, Object>>) response.get("ProcessInstances");

            if (!instances.isEmpty() && instances.get(0).get("id") != null) {
                return String.valueOf(instances.get(0).get("id"));
            }
        }

        throw new IllegalStateException(
                "Workflow service did not return a workflow id for config: " + configId);
    }
}
