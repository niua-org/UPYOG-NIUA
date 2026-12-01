package org.egov.infra.mdms.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.common.utils.ResponseInfoUtil;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigResponse;
import org.egov.infra.mdms.model.ConfigWorkflowRequest;
import org.egov.infra.mdms.service.ConfigService;
import org.egov.tracer.model.CustomException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;

/**
 * Handles generic configuration endpoints and preserves the legacy theme URL
 * for existing clients during the compatibility period.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping({"/v1/config", "/v1/theme-config"})
public class ConfigController {

    private static final String LEGACY_PATH = "/v1/theme-config/";
    private static final int DEFAULT_OFFSET = 0;
    private static final int DEFAULT_LIMIT = 100;

    private final ConfigService configService;

    /**
     * Creates a configuration draft or starts its approval workflow.
     *
     * @param request configuration request
     * @param servletRequest HTTP request used to preserve legacy response shape
     * @return configuration response
     */
    @PostMapping("/_create")
    public ResponseEntity<?> create(
            @Valid @RequestBody ConfigWorkflowRequest request,
            HttpServletRequest servletRequest) {
        Config response = configService.create(
                request.getConfig(),
                request.getRequestInfo(),
                request.getAction());

        if (isLegacyRequest(servletRequest)) {
            return ResponseEntity.ok(Map.of(
                    "Status", "Config created successfully",
                    "id", response.getId()));
        }

        return ResponseEntity.ok(configResponse(
                request.getRequestInfo(),
                response,
                "Config created successfully"));
    }

    /**
     * Updates a saved configuration draft.
     *
     * @param request configuration request
     * @param servletRequest HTTP request used to preserve legacy response shape
     * @return configuration response
     */
    @PostMapping("/_update")
    public ResponseEntity<?> update(
            @Valid @RequestBody ConfigWorkflowRequest request,
            HttpServletRequest servletRequest) {
        Config response = configService.update(
                request.getConfig(),
                request.getRequestInfo(),
                request.getAction());

        if (isLegacyRequest(servletRequest)) {
            return ResponseEntity.ok(response);
        }

        return ResponseEntity.ok(configResponse(request.getRequestInfo(), response, null));
    }

    /**
     * Searches configurations using scope, status and paging filters.
     *
     * @param request search criteria and request metadata
     * @param servletRequest HTTP request used to preserve legacy response shape
     * @return paged configuration results
     */
    @PostMapping("/_search")
    public ResponseEntity<?> search(
            @Valid @RequestBody ConfigWorkflowRequest request,
            HttpServletRequest servletRequest) {
        Config criteria = request.getConfig();
        if (criteria == null) {
            throw new CustomException("CONFIG_SEARCH_CRITERIA_REQUIRED", "Config search criteria are mandatory");
        }

        int offset = request.getOffset() == null ? DEFAULT_OFFSET : request.getOffset();
        int limit = request.getLimit() == null ? DEFAULT_LIMIT : request.getLimit();
        List<Config> response = configService.search(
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
                request.getRequestInfo());

        if (isLegacyRequest(servletRequest)) {
            return ResponseEntity.ok(response);
        }

        return ResponseEntity.ok(ConfigResponse.builder()
                .responseInfo(responseInfo(request.getRequestInfo()))
                .configs(response)
                .build());
    }

    /**
     * Applies an approval, rejection or privileged deployment action.
     *
     * @param request action request
     * @param servletRequest HTTP request used to preserve legacy response shape
     * @return updated configuration
     */
    @PostMapping("/_action")
    public ResponseEntity<?> workflowUpdate(
            @Valid @RequestBody ConfigWorkflowRequest request,
            HttpServletRequest servletRequest) {
        Config response = configService.updateWorkflowStatus(
                request.getConfig(),
                request.getAction(),
                request.getRequestInfo());

        if (isLegacyRequest(servletRequest)) {
            return ResponseEntity.ok(response);
        }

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

    private boolean isLegacyRequest(HttpServletRequest request) {
        return request != null && request.getRequestURI() != null
                && request.getRequestURI().contains(LEGACY_PATH);
    }
}
