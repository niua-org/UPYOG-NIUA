package org.egov.infra.mdms.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.common.utils.ResponseInfoUtil;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigResponse;
import org.egov.infra.mdms.model.ConfigWorkflowRequest;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.service.ConfigService;
import org.egov.infra.mdms.constants.ConfigConstants;
import org.egov.tracer.model.CustomException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
 * Handles generic configuration endpoints.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/v1/config")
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
    public ResponseEntity<?> create(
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
    public ResponseEntity<?> update(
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
     * @param servletRequest HTTP request containing the browser origin for previews
     * @return paged configuration results
     */
    @PostMapping("/_search")
    public ResponseEntity<?> search(
            @Valid @RequestBody ConfigWorkflowRequest request,
            HttpServletRequest servletRequest) {
        Config criteria = request.getConfig();
        if (criteria == null) {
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
        String origin = servletRequest.getHeader("Origin");
        String referer = origin == null || origin.isBlank() ? servletRequest.getHeader("Referer") : null;
        List<Config> response = configService.search(
                criteria.getId(),
                criteria.getTenantId(),
                criteria.getConfigType(),
                criteria.getEnvironment(),
                criteria.getThemeType(),
                criteria.getBusinessService(),
                criteria.getModule(),
                criteria.getStatus(),
                criteria.getIsActive(),
                offset,
                limit,
                request.getRequestInfo(),
                origin == null || origin.isBlank() ? referer : origin);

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
    public ResponseEntity<?> workflowUpdate(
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
