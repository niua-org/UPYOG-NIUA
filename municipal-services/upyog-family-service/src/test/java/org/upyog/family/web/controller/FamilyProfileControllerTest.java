package org.upyog.family.web.controller;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.upyog.family.domain.service.FamilyProfileService;
import org.upyog.family.web.contract.AadhaarHofCheckRequest;
import org.upyog.family.web.contract.AadhaarHofCheckResponse;
import org.upyog.family.web.contract.family.FamilyDetail;
import org.upyog.family.web.contract.family.FamilyProfileResponse;
import org.upyog.family.web.contract.family.FamilyProfileSearchRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link FamilyProfileController}.
 */
@ExtendWith(MockitoExtension.class)
class FamilyProfileControllerTest {

    @Mock
    private FamilyProfileService familyProfileService;

    private FamilyProfileController controller;

    @BeforeEach
    void setUp() {
        controller = new FamilyProfileController(familyProfileService);
    }

    @Test
    @DisplayName("POST /v1/family/_details delegates to FamilyProfileService and returns 200 OK")
    void getFamilyProfileDetails_ReturnsOk() {
        FamilyProfileSearchRequest request = FamilyProfileSearchRequest.builder()
                .requestInfo(RequestInfo.builder().apiId("rainmaker").build())
                .familyId("FAM-2026-001")
                .tenantId("pg.citya")
                .build();

        FamilyProfileResponse mockResponse = FamilyProfileResponse.builder()
                .responseInfo(ResponseInfo.builder().status("successful").build())
                .family(FamilyDetail.builder().familyId("FAM-2026-001").headName("Ramesh Kumar").build())
                .build();

        when(familyProfileService.searchFamilyProfile(any(FamilyProfileSearchRequest.class)))
                .thenReturn(mockResponse);

        ResponseEntity<FamilyProfileResponse> result = controller.getFamilyProfileDetails(request);

        assertEquals(HttpStatus.OK, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals("FAM-2026-001", result.getBody().getFamily().getFamilyId());
        verify(familyProfileService).searchFamilyProfile(request);
    }

    @Test
    @DisplayName("POST /v1/family/aadhaar/_checkHof delegates to FamilyProfileService and returns 200 OK")
    void checkAadhaarHof_ReturnsOk() {
        AadhaarHofCheckRequest request = AadhaarHofCheckRequest.builder()
                .requestInfo(RequestInfo.builder().apiId("rainmaker").build())
                .aadhaarNumber("123456789012")
                .tenantId("pg.citya")
                .build();

        AadhaarHofCheckResponse mockResponse = AadhaarHofCheckResponse.builder()
                .responseInfo(ResponseInfo.builder().status("successful").build())
                .isHof(true)
                .maskedAadhaar("XXXXXXXX9012")
                .build();

        when(familyProfileService.checkAadhaarHof(any(AadhaarHofCheckRequest.class)))
                .thenReturn(mockResponse);

        ResponseEntity<AadhaarHofCheckResponse> result = controller.checkAadhaarHof(request);

        assertEquals(HttpStatus.OK, result.getStatusCode());
        assertNotNull(result.getBody());
        assertTrue(result.getBody().isHof());
        assertEquals("XXXXXXXX9012", result.getBody().getMaskedAadhaar());
        verify(familyProfileService).checkAadhaarHof(request);
    }
}
