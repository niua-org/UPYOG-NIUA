package org.upyog.family.web.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.upyog.family.domain.service.StateFamilySyncService;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.util.ResponseInfoFactory;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyResponse;
import org.upyog.family.web.contract.state.StateFamilyJitProvisionRequest;
import org.upyog.family.web.contract.state.StateFamilySyncRequest;
import org.upyog.family.web.contract.state.StateFamilySyncResponse;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * REST Controller exposing UC2 State Family Registry Integration (Wrapper Model) endpoints.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@RestController
@RequestMapping("/v1/state")
@Slf4j
@Tag(name = "State Family Integration (UC2)", description = "Endpoints for State Wrapper ingestion, Family Found display, and JIT member provisioning")
public class StateFamilySyncController {

    private static final String JSON_TENANT_ID = "tenantId";

    private final StateFamilySyncService stateFamilySyncService;
    private final ResponseInfoFactory responseInfoFactory;
    private final UserClient userClient;

    /**
     * Constructs a StateFamilySyncController with the required service and response factory dependencies.
     *
     * @param stateFamilySyncService service for state family synchronization and JIT provisioning
     * @param responseInfoFactory    factory for generating standard UPYOG ResponseInfo headers
     */
    public StateFamilySyncController(StateFamilySyncService stateFamilySyncService,
                                     ResponseInfoFactory responseInfoFactory) {
        this(stateFamilySyncService, responseInfoFactory, null);
    }

    /**
     * Constructs a StateFamilySyncController with optional {@link UserClient} for UC2 login orchestration.
     *
     * @param stateFamilySyncService service for state family synchronization and JIT provisioning
     * @param responseInfoFactory    factory for generating standard UPYOG ResponseInfo headers
     * @param userClient             client calling {@code egov-user} login endpoints
     */
    @Autowired
    public StateFamilySyncController(StateFamilySyncService stateFamilySyncService,
                                     ResponseInfoFactory responseInfoFactory,
                                     @Autowired(required = false) UserClient userClient) {
        this.stateFamilySyncService = stateFamilySyncService;
        this.responseInfoFactory = responseInfoFactory;
        this.userClient = userClient;
    }

    /**
     * Endpoint for State Wrapper microservice to ingest external State Family Registry data into UPYOG.
     * Generates a referenceId and stages the family unit for the UPYOG "Family Found" UI screen.
     *
     * @param request state family sync request payload
     * @return StateFamilySyncResponse containing referenceId and masked member profiles
     */
    @PostMapping("/_sync")
    @Operation(summary = "Ingest State Family & Members payload from State Wrapper (UC2)")
    public ResponseEntity<StateFamilySyncResponse> syncStateFamily(@Valid @RequestBody StateFamilySyncRequest request) {
        log.info("[STATE-SYNC-CONTROLLER] Received POST /v1/state/_sync for stateFamilyId: {}",
                request.getStateFamily() != null ? request.getStateFamily().getStateFamilyId() : "null");

        StateFamilySyncResponse response = stateFamilySyncService.syncStateFamily(request);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /**
     * Endpoint for UPYOG "Family Found" UI screen to retrieve staged family details using referenceId or stateFamilyId.
     *
     * @param referenceId unique reference identifier generated during sync
     * @param stateFamilyId state household identifier
     * @param requestInfo UPYOG request context envelope
     * @return StateFamilySyncResponse with masked demographics
     */
    @PostMapping("/_search")
    @Operation(summary = "Search staged State Family details for 'Family Found' UI screen (UC2)")
    public ResponseEntity<StateFamilySyncResponse> searchStateFamily(
            @RequestParam(value = "referenceId", required = false) String referenceId,
            @RequestParam(value = "stateFamilyId", required = false) String stateFamilyId,
            @RequestBody(required = false) RequestInfo requestInfo) {
        log.info("[STATE-SYNC-CONTROLLER] Received /v1/state/_search: refId={}, stateFamilyId={}",
                MaskUtils.maskIdentifier(referenceId), stateFamilyId);

        StateFamilySyncResponse response = stateFamilySyncService.getStateFamily(referenceId, stateFamilyId, requestInfo);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /**
     * GET alias for UI convenience when rendering the "Family Found" screen.
     */
    @GetMapping("/_details")
    @Operation(summary = "GET alias to fetch staged State Family details for UI screen (UC2)")
    public ResponseEntity<StateFamilySyncResponse> getStateFamilyDetails(
            @RequestParam(value = "referenceId", required = false) String referenceId,
            @RequestParam(value = "stateFamilyId", required = false) String stateFamilyId) {
        log.info("[STATE-SYNC-CONTROLLER] Received GET /v1/state/_details: refId={}, stateFamilyId={}",
                MaskUtils.maskIdentifier(referenceId), stateFamilyId);

        StateFamilySyncResponse response = stateFamilySyncService.getStateFamily(referenceId, stateFamilyId, null);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /**
     * Internal JIT Provisioning endpoint invoked by egov-user upon Member OTP verification:
     * Checks if family exists (creates if absent), checks if member is mapped (maps if absent), and returns active Family.
     *
     * @param request JIT provisioning request with userUuid and stateFamilyId
     * @return standard FamilyResponse wrapping the active Family aggregate
     */
    @PostMapping("/_jitProvision")
    @Operation(summary = "JIT check and provisioning of Family and Member mapping (UC2)")
    public ResponseEntity<FamilyResponse> jitProvision(@Valid @RequestBody StateFamilyJitProvisionRequest request) {
        log.info("[STATE-SYNC-CONTROLLER] Received POST /v1/state/_jitProvision for stateFamilyId: {}, userUuid: {}",
                request.getStateFamilyId(), request.getUserUuid());

        Family family = stateFamilySyncService.jitProvisionFamilyAndMember(request);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(request.getRequestInfo(), true);

        FamilyResponse response = FamilyResponse.builder()
                .responseInfo(responseInfo)
                .families(Collections.singletonList(family))
                .totalCount(1)
                .build();

        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /**
     * Orchestrates UC2 citizen login from {@code upyog-family-service} by authenticating credentials
     * against {@code egov-user} ({@code /users/v2/_login}), running local JIT family provisioning when
     * {@code stateFamilyId} is supplied, and returning the login response enriched with {@code familyId}.
     *
     * @param loginRequest request payload forwarded to {@code egov-user} plus optional {@code referenceId}/{@code stateFamilyId}
     * @return login response enriched with provisioned {@code familyId}
     */
    @PostMapping("/_login")
    @Operation(summary = "Authenticate via egov-user and execute local JIT Family provisioning (UC2)")
    @SuppressWarnings("unchecked")
    public ResponseEntity<Map<String, Object>> loginAndProvision(
            @RequestBody Map<String, Object> loginRequest) {
        Map<String, Object> authResponse = userClient != null
                ? new LinkedHashMap<>(userClient.loginV2(loginRequest))
                : new LinkedHashMap<>();
        String stateFamilyId = extractString(loginRequest, "stateFamilyId");
        Object userObj = authResponse.get("user");
        if (StringUtils.isNotBlank(stateFamilyId) && userObj instanceof Map<?, ?> rawUser) {
            Map<String, Object> userMap = new LinkedHashMap<>((Map<String, Object>) rawUser);
            String userUuid = extractString(userMap, "uuid");
            String tenantId = StringUtils.isNotBlank(extractString(loginRequest, JSON_TENANT_ID))
                    ? extractString(loginRequest, JSON_TENANT_ID)
                    : extractString(userMap, JSON_TENANT_ID);
            if (StringUtils.isNotBlank(userUuid) && StringUtils.isNotBlank(tenantId)) {
                Family family = stateFamilySyncService.jitProvisionFamilyAndMember(
                        StateFamilyJitProvisionRequest.builder()
                                .referenceId(extractString(loginRequest, "referenceId"))
                                .stateFamilyId(stateFamilyId)
                                .tenantId(tenantId)
                                .userUuid(userUuid)
                                .selectedMemberId(extractString(loginRequest, "selectedMemberId"))
                                .mobileNumber(extractString(loginRequest, "mobileNumber"))
                                .aadhaarNumber(extractString(loginRequest, "aadhaarNumber"))
                                .build());
                if (family != null && StringUtils.isNotBlank(family.getFamilyId())) {
                    userMap.put("familyId", family.getFamilyId());
                    authResponse.put("user", userMap);
                    authResponse.put("familyId", family.getFamilyId());
                }
            }
        }
        return new ResponseEntity<>(authResponse, HttpStatus.OK);
    }

    private String extractString(Map<?, ?> map, String key) {
        if (map == null) {
            return null;
        }
        Object val = map.get(key);
        return val != null ? String.valueOf(val) : null;
    }
}
