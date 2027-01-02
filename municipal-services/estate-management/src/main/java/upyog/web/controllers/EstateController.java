package upyog.web.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.response.ResponseInfo;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import upyog.service.EstateService;
import upyog.service.RentScheduler;
import upyog.util.ResponseInfoFactory;
import upyog.web.models.AllotmentRequest;
import upyog.web.models.AllotmentResponse;
import upyog.web.models.AllotmentSearchRequest;
import upyog.web.models.CountResponse;
import upyog.web.models.Asset;
import upyog.web.models.AssetRequest;
import upyog.web.models.AssetResponse;
import upyog.web.models.AssetSearchRequest;
import upyog.web.models.SchedulerRequest;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * REST controller for estate asset and allotment operations.
 */
@RestController
@RequestMapping("/estate")
@Slf4j
@RequiredArgsConstructor
public class EstateController {

    private final EstateService estateService;
    private final ResponseInfoFactory responseInfoFactory;
    private final RentScheduler rentScheduler;

    /**
     * Creates a new allotment in the estate management system.
     *
     * @param request AllotmentRequest containing allotment details and request metadata
     * @return ResponseEntity containing created allotment details with HTTP 201 status
     */
    @PostMapping("/allotment/v1/_create")
    public ResponseEntity<AllotmentResponse> createAllotment(
            @Valid @RequestBody AllotmentRequest request) {
        AllotmentResponse response = estateService.createAllotment(request);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(request.getRequestInfo(), true);
        response.setResponseInfo(responseInfo);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Searches for allotments returning summary fields only.
     *
     * @param request AllotmentSearchRequest containing search parameters and request metadata
     * @return ResponseEntity containing list of matching summary allotments with HTTP 200 status
     */
    @PostMapping("/allotment/v1/_search")
    public ResponseEntity<AllotmentResponse> searchAllotments(
            @Valid @RequestBody AllotmentSearchRequest request) {
        AllotmentResponse response = estateService.searchAllotments(request);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(request.getRequestInfo(), true);
        response.setResponseInfo(responseInfo);
        return ResponseEntity.ok(response);
    }

    /**
     * Searches for allotments with full profile hydration and decrypted PII.
     *
     * @param request AllotmentSearchRequest containing search parameters and request metadata
     * @return ResponseEntity containing list of enriched allotments with HTTP 200 status
     */
    @PostMapping("/allotment/v1/_detailsearch")
    public ResponseEntity<AllotmentResponse> detailSearchAllotments(
            @Valid @RequestBody AllotmentSearchRequest request) {
        AllotmentResponse response = estateService.detailSearchAllotments(request);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(request.getRequestInfo(), true);
        response.setResponseInfo(responseInfo);
        return ResponseEntity.ok(response);
    }

    /**
     * Returns the count of allotments matching the search criteria.
     *
     * @param request AllotmentSearchRequest containing search parameters and request metadata
     * @return ResponseEntity containing {@link CountResponse} with HTTP 200 status
     */
    @PostMapping("/allotment/v1/_count")
    public ResponseEntity<CountResponse> countAllotments(
            @Valid @RequestBody AllotmentSearchRequest request) {
        long count = estateService.countAllotments(request);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(request.getRequestInfo(), true);
        return ResponseEntity.ok(CountResponse.builder()
                .responseInfo(responseInfo)
                .count(count)
                .build());
    }

    /**
     * Updates an existing allotment.
     *
     * @param request AllotmentRequest containing updated allotment details and request metadata
     * @return ResponseEntity containing updated allotment details with HTTP 200 status
     */
    @PostMapping("/allotment/v1/_update")
    public ResponseEntity<AllotmentResponse> updateAllotment(
            @Valid @RequestBody AllotmentRequest request) {
        AllotmentResponse response = estateService.updateAllotment(request);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(request.getRequestInfo(), true);
        response.setResponseInfo(responseInfo);
        return ResponseEntity.ok(response);
    }

    /**
     * Updates an existing asset.
     *
     * @param request AssetRequest containing updated asset details
     * @return ResponseEntity containing updated asset with HTTP 200 status
     */
    @PostMapping("/asset/v1/_update")
    public ResponseEntity<AssetResponse> updateAsset(@Valid @RequestBody AssetRequest request) {
        Asset asset = estateService.updateAsset(request);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(
                request.getRequestInfo(), true);
        AssetResponse assetResponse = AssetResponse.builder()
                .assets(List.of(asset))
                .responseInfo(responseInfo)
                .build();
        return ResponseEntity.ok(assetResponse);
    }

    /**
     * Creates a new asset in the estate management system.
     *
     * @param request AssetRequest containing asset details and request metadata
     * @return ResponseEntity containing created asset details with HTTP 201 status
     */
    @PostMapping("/asset/v1/_create")
    public ResponseEntity<AssetResponse> createAsset(@Valid @RequestBody AssetRequest request) {
        Asset asset = estateService.createAsset(request);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(
                request.getRequestInfo(), true);
        AssetResponse assetResponse = AssetResponse.builder()
                .assets(List.of(asset))
                .responseInfo(responseInfo)
                .build();
        return ResponseEntity.status(HttpStatus.CREATED).body(assetResponse);
    }

    /**
     * Searches for assets based on provided search criteria.
     *
     * @param searchRequest AssetSearchRequest containing search criteria and request metadata
     * @return ResponseEntity containing list of matching assets with HTTP 200 status
     */
    @PostMapping("/asset/v1/_search")
    public ResponseEntity<AssetResponse> searchAssets(@Valid @RequestBody AssetSearchRequest searchRequest) {
        AssetResponse response = estateService.searchAssets(searchRequest);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(
                searchRequest.getRequestInfo(), true);
        response.setResponseInfo(responseInfo);
        return ResponseEntity.ok(response);
    }

    /**
     * Manually triggers the rent billing scheduler.
     *
     * @param request SchedulerRequest containing billing date and request metadata
     * @return scheduler execution summary
     */
    @PostMapping("/scheduler/v1/_trigger")
    public ResponseEntity<String> triggerScheduler(@RequestBody SchedulerRequest request) {
        log.info("Manual scheduler trigger requested for billingDate: {}", request.getBillingDate());
        String result = rentScheduler.triggerManually(request.getRequestInfo(), request.getBillingDate());
        return ResponseEntity.ok(result);
    }
}
