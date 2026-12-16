package org.upyog.family.web.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.upyog.family.domain.service.FamilyProfileService;
import org.upyog.family.web.contract.AadhaarHofCheckRequest;
import org.upyog.family.web.contract.AadhaarHofCheckResponse;
import org.upyog.family.web.contract.family.FamilyProfileResponse;
import org.upyog.family.web.contract.family.FamilyProfileSearchRequest;

/**
 * REST controller exposing aggregated family profile search (enriched from {@code egov-user})
 * and Aadhaar Head of Family (HoF) verification endpoints inside {@code upyog-family-service}.
 */
@RestController
@RequestMapping("/v1/family")
@Slf4j
@Tag(name = "Family Profile & Verification", description = "Aggregated family details with user demographics/assets and Aadhaar HoF verification")
public class FamilyProfileController {

    private final FamilyProfileService familyProfileService;

    /**
     * Constructs a {@link FamilyProfileController}.
     *
     * @param familyProfileService domain service handling family profile aggregation and HoF checks
     */
    @Autowired
    public FamilyProfileController(FamilyProfileService familyProfileService) {
        this.familyProfileService = familyProfileService;
    }

    /**
     * Retrieves complete family unit details combining local membership/assets with citizen profiles
     * and documents fetched from {@code egov-user}.
     *
     * @param request search request specifying {@code familyId} and optional {@code tenantId}
     * @return {@link ResponseEntity} wrapping {@link FamilyProfileResponse}
     */
    @PostMapping("/_details")
    @Operation(summary = "Get Complete Family Details",
            description = "Fetches family unit metadata, member list, declared assets, and enriched citizen profiles from egov-user")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Family details retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request or unauthorized access"),
            @ApiResponse(responseCode = "404", description = "Family unit not found")
    })
    public ResponseEntity<FamilyProfileResponse> getFamilyProfileDetails(
            @Valid @RequestBody FamilyProfileSearchRequest request) {
        log.info("[FAMILY-PROFILE-CONTROLLER] POST /v1/family/_details for familyId: {}",
                request != null ? request.getFamilyId() : null);
        FamilyProfileResponse response = familyProfileService.searchFamilyProfile(request);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /**
     * Verifies whether a citizen identified by Aadhaar number exists in {@code egov-user}
     * and is the active Head of Family (HoF) in {@code upyog-family-service}.
     *
     * @param request Aadhaar HoF verification request
     * @return {@link ResponseEntity} wrapping {@link AadhaarHofCheckResponse}
     */
    @PostMapping("/aadhaar/_checkHof")
    @Operation(summary = "Verify Citizen Aadhaar and Head of Family (HoF) Status",
            description = "Validates Aadhaar profile via egov-user and checks active HoF status locally")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Citizen verified as Head of Family"),
            @ApiResponse(responseCode = "400", description = "Invalid Aadhaar or citizen not verified as HoF")
    })
    public ResponseEntity<AadhaarHofCheckResponse> checkAadhaarHof(
            @Valid @RequestBody AadhaarHofCheckRequest request) {
        log.info("[FAMILY-PROFILE-CONTROLLER] POST /v1/family/aadhaar/_checkHof");
        AadhaarHofCheckResponse response = familyProfileService.checkAadhaarHof(request);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }
}
