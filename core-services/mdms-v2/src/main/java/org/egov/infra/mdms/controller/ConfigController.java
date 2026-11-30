package org.egov.infra.mdms.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigWorkflowRequest;
import org.egov.infra.mdms.service.ConfigService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@Slf4j
@RequiredArgsConstructor
@RequestMapping("/v1/config")
public class ConfigController {

    private final ConfigService configService;

    @PostMapping("/_create")
    public ResponseEntity<?> create(@Valid @RequestBody ConfigWorkflowRequest request) {
        try {
            Config response = configService.create(
                    request.getConfig(),
                    request.getRequestInfo(),
                    request.getAction());

            return ResponseEntity.ok(Map.of(
                    "Status", "Config created successfully",
                    "id", response.getId()));
        } catch (Exception e) {
            log.error("Failed to create config", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of(
                            "success", false,
                            "error", e.getMessage() == null ? "Unable to create config" : e.getMessage()));
        }
    }

    @PostMapping("/_update")
    public ResponseEntity<?> update(@Valid @RequestBody ConfigWorkflowRequest request) {
        Config response = configService.update(
                request.getConfig(),
                request.getRequestInfo(),
                request.getAction());

        return ResponseEntity.ok(response);
    }

    @PostMapping("/_search")
    public ResponseEntity<?> search(@Valid @RequestBody ConfigWorkflowRequest request) {
        Config criteria = request.getConfig();

        if (criteria == null) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "Config search criteria are mandatory"));
        }

        List<Config> response = configService.search(
                criteria.getTenantId(),
                criteria.getConfigType(),
                criteria.getEnvironment(),
                criteria.getThemeType(),
                criteria.getIsActive());

        return ResponseEntity.ok(response);
    }

    @PostMapping("/_action")
    public ResponseEntity<?> workflowUpdate(@Valid @RequestBody ConfigWorkflowRequest request) {
        Config response = configService.updateWorkflowStatus(
                request.getConfig(),
                request.getAction(),
                request.getRequestInfo());

        return ResponseEntity.ok(response);
    }
}
