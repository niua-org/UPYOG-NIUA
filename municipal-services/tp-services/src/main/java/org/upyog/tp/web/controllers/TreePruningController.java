package org.upyog.tp.web.controllers;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.service.TreePruningService;
import org.upyog.tp.util.TreePruningUtil;
import org.upyog.tp.validator.ValidatorService;
import org.upyog.tp.web.models.ResponseInfo;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.treePruning.TreePruningBookingResponse;
import org.upyog.tp.web.models.treePruning.TreePruningBookingSearchCriteria;
import org.upyog.tp.web.models.treePruning.TreePruningSearchResponse;
import org.upyog.tp.web.models.ResponseInfo.StatusEnum;

import digit.models.coremodels.RequestInfoWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;

@jakarta.annotation.Generated(value = "org.egov.codegen.SpringBootCodegen", date = "2025-01-16T15:46:56.897+05:30")

/**
 * REST controller exposing Tree Pruning booking create, search, detail search, and update endpoints.
 */
@Controller
@Slf4j
@Tag(name = "Tree Pruning", description = "APIs for Tree Pruning")
public class TreePruningController {

    private final TreePruningService treePruningService;
    private final ValidatorService validatorService;

    /**
     * Constructs a {@link TreePruningController} with required service and validator dependencies.
     *
     * @param treePruningService the tree pruning booking service
     * @param validatorService   the request validator service
     */
    public TreePruningController(TreePruningService treePruningService, ValidatorService validatorService) {
        this.treePruningService = treePruningService;
        this.validatorService = validatorService;
    }

    /**
     * Creates a new Tree Pruning booking request.
     *
     * @param treePruningbookingRequest the booking creation request
     * @return response containing the created booking detail
     */
    @PostMapping("/tree-pruning/v1/_create")
    @Operation(summary = "Create application details", description = "Create application details")
    public ResponseEntity<TreePruningBookingResponse> createTreePruningBooking(
            @RequestBody TreePruningBookingRequest treePruningbookingRequest) {
        log.info("Create Tree Pruning booking request received for tenant: {}",
                treePruningbookingRequest != null && treePruningbookingRequest.getTreePruningBookingDetail() != null
                        ? treePruningbookingRequest.getTreePruningBookingDetail().getTenantId()
                        : null);
        validatorService.validateRequest(treePruningbookingRequest);
        TreePruningBookingDetail treePruningDetail = treePruningService.createNewTreePruningBookingRequest(treePruningbookingRequest);
        ResponseInfo info = TreePruningUtil.createReponseInfo(treePruningbookingRequest.getRequestInfo(),
                TreePruningConstants.TP_BOOKING_CREATED, StatusEnum.SUCCESSFUL);
        TreePruningBookingResponse response = TreePruningBookingResponse.builder()
                .treePruningBookingApplication(treePruningDetail)
                .responseInfo(info).build();
        return new ResponseEntity<TreePruningBookingResponse>(response, HttpStatus.OK);
    }

    /**
     * Searches Tree Pruning bookings and returns summary results with total count.
     *
     * @param requestInfoWrapper               the request info wrapper
     * @param treePruningBookingSearchCriteria the search criteria
     * @return response containing matching booking summaries and count
     */
    @PostMapping("/tree-pruning/v1/_search")
    @Operation(summary = "Search application details", description = "Search application details")
    public ResponseEntity<TreePruningSearchResponse> searchTreePruningBookingDetails(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
            @ModelAttribute TreePruningBookingSearchCriteria treePruningBookingSearchCriteria) {

        List<TreePruningBookingDetail> applications = null;
        Integer count = 0;

        applications = treePruningService.getTreePruningBookingDetails(requestInfoWrapper.getRequestInfo(),
                treePruningBookingSearchCriteria);

        count = treePruningService.getApplicationsCount(treePruningBookingSearchCriteria,
                requestInfoWrapper.getRequestInfo());

        /*
         * Create Response Info with success status and used utilize method to generate
         * standardized response
         */
        ResponseInfo responseInfo = TreePruningUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
                TreePruningConstants.TP_BOOKING_DETAIL_FOUND, StatusEnum.SUCCESSFUL);
        /*
         * Build search response using builder and retrieve booking details and response
         * metadata
         */
        TreePruningSearchResponse response = TreePruningSearchResponse.builder()
                .treePruningBookingDetails(applications).responseInfo(responseInfo).count(count).build();
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /**
     * Searches tree pruning booking details with full address enrichment and decryption.
     *
     * @param requestInfoWrapper                 the request info wrapper
     * @param treePruningBookingSearchCriteria   the search criteria
     * @return response containing enriched booking details and count
     */
    @PostMapping("/tree-pruning/v1/_detailsearch")
    @Operation(summary = "Detail search application details", description = "Detail search application details with address and decryption")
    public ResponseEntity<TreePruningSearchResponse> detailSearchTreePruningBookingDetails(
            @Valid @RequestBody RequestInfoWrapper requestInfoWrapper,
            @ModelAttribute TreePruningBookingSearchCriteria treePruningBookingSearchCriteria) {

        List<TreePruningBookingDetail> applications = treePruningService.getTreePruningBookingDetailSearch(
                requestInfoWrapper.getRequestInfo(), treePruningBookingSearchCriteria);
        Integer count = treePruningService.getApplicationsCount(
                treePruningBookingSearchCriteria, requestInfoWrapper.getRequestInfo());

        ResponseInfo responseInfo = TreePruningUtil.createReponseInfo(requestInfoWrapper.getRequestInfo(),
                TreePruningConstants.TP_BOOKING_DETAIL_FOUND, StatusEnum.SUCCESSFUL);
        TreePruningSearchResponse response = TreePruningSearchResponse.builder()
                .treePruningBookingDetails(applications).responseInfo(responseInfo).count(count).build();
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /**
     * Updates an existing Tree Pruning booking's workflow and status.
     *
     * @param treePruningRequest the booking update request
     * @return response containing the updated booking detail
     */
    @PostMapping("/tree-pruning/v1/_update")
    @Operation(summary = "Update application details", description = "Update application details")
    public ResponseEntity<TreePruningBookingResponse> treePruningUpdate(
            @RequestBody TreePruningBookingRequest treePruningRequest) {

        TreePruningBookingDetail treePruningDetail = treePruningService.updateTreePruningBooking(treePruningRequest, null);

        TreePruningBookingResponse response = TreePruningBookingResponse.builder().treePruningBookingApplication(treePruningDetail)
                .responseInfo(TreePruningUtil.createReponseInfo(treePruningRequest.getRequestInfo(),
                        TreePruningConstants.APPLICATION_UPDATED, StatusEnum.SUCCESSFUL))
                .build();
        return new ResponseEntity<TreePruningBookingResponse>(response, HttpStatus.OK);
    }
}
