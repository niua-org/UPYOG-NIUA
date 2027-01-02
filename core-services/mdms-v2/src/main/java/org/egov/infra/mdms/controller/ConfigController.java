package org.egov.infra.mdms.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.common.utils.ResponseInfoUtil;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.constants.ConfigConstants;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigCriteria;
import org.egov.infra.mdms.model.ConfigResponse;
import org.egov.infra.mdms.model.ConfigWorkflowRequest;
import org.egov.infra.mdms.service.ConfigService;
import org.egov.tracer.model.CustomException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Handles generic configuration endpoints.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("${mdms.config.api.path:/v1/config}")
public class ConfigController {

    private final ConfigService configService;
    private final ApplicationConfig applicationConfig;

    /**
     * Creates a configuration draft or starts its approval workflow.
     *
     * @param request configuration request
     * @return configuration response
     */
    @PostMapping("/_create")
    public ResponseEntity<ConfigResponse> create(
            @Valid @RequestBody ConfigWorkflowRequest request) {
        Config response = configService.create(
                request.getConfig(),
                request.getRequestInfo(),
                request.getAction());

        return ResponseEntity.ok(configResponse(
                request.getRequestInfo(),
                response,
                "Config created successfully"));
    }

    /**
     * Updates a saved configuration draft.
     *
     * @param request configuration request
     * @return configuration response
     */
    @PostMapping("/_update")
    public ResponseEntity<ConfigResponse> update(
            @Valid @RequestBody ConfigWorkflowRequest request) {
        Config response = configService.update(
                request.getConfig(),
                request.getRequestInfo(),
                request.getAction());

        return ResponseEntity.ok(configResponse(request.getRequestInfo(), response, null));
    }

    /**
     * Searches configurations using scope, id, status and paging filters.
     * The Origin header takes precedence over Referer for preview access checks.
     *
     * @param request search criteria and request metadata
     * @param origin optional browser Origin header
     * @param referer optional browser Referer header
     * @return paged configuration results
     */
    @PostMapping("/_search")
    public ResponseEntity<ConfigResponse> search(
            @Valid @RequestBody ConfigWorkflowRequest request,
            @RequestHeader(value = "Origin", required = false) String origin,
            @RequestHeader(value = "Referer", required = false) String referer) {
        Config configCriteria = request.getConfig();
        if (configCriteria == null) {
            throw new CustomException(
                    ConfigConstants.CONFIG_SEARCH_CRITERIA_REQUIRED,
                    ConfigConstants.CONFIG_SEARCH_CRITERIA_REQUIRED_MESSAGE);
        }

        int offset = request.getOffset() == null
                ? applicationConfig.getConfigSearchDefaultOffset()
                : request.getOffset();
        int limit = request.getLimit() == null
                ? applicationConfig.getConfigSearchDefaultLimit()
                : request.getLimit();

        ConfigCriteria criteria = ConfigCriteria.builder()
                .id(configCriteria.getId())
                .tenantId(configCriteria.getTenantId())
                .configType(configCriteria.getConfigType())
                .environment(configCriteria.getEnvironment())
                .themeType(configCriteria.getThemeType())
                .businessService(configCriteria.getBusinessService())
                .module(configCriteria.getModule())
                .status(configCriteria.getStatus())
                .isActive(configCriteria.getIsActive())
                .offset(offset)
                .limit(limit)
                .build();

        String browserOrigin = origin == null || origin.isBlank() ? referer : origin;
        List<Config> response = configService.search(criteria, request.getRequestInfo(), browserOrigin);

        return ResponseEntity.ok(ConfigResponse.builder()
                .responseInfo(responseInfo(request.getRequestInfo()))
                .configs(response)
                .build());
    }

    /**
     * Applies an approval, rejection or privileged deployment action.
     *
     * @param request action request
     * @return updated configuration
     */
    @PostMapping("/_action")
    public ResponseEntity<ConfigResponse> workflowUpdate(
            @Valid @RequestBody ConfigWorkflowRequest request) {
        Config response = configService.updateWorkflowStatus(
                request.getConfig(),
                request.getAction(),
                request.getRequestInfo());

        return ResponseEntity.ok(configResponse(request.getRequestInfo(), response, null));
    }

    private ConfigResponse configResponse(RequestInfo requestInfo, Config config, String status) {
        return ConfigResponse.builder()
                .responseInfo(responseInfo(requestInfo))
                .configs(List.of(config))
                .statusMessage(status)
                .config(config)
                .build();
    }

    private ResponseInfo responseInfo(RequestInfo requestInfo) {
        RequestInfo safeRequestInfo = requestInfo == null ? RequestInfo.builder().build() : requestInfo;
        return ResponseInfoUtil.createResponseInfoFromRequestInfo(safeRequestInfo, Boolean.TRUE);
    }
}