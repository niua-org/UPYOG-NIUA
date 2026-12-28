package org.upyog.rs.service.impl;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.rs.config.RequestServiceConfiguration;
import org.upyog.rs.repository.RequestServiceRepository;
import org.upyog.rs.service.DemandService;
import org.upyog.rs.service.EnrichmentService;
import org.upyog.rs.service.UserIdentityResolutionService;
import org.upyog.rs.service.UserService;
import org.upyog.rs.service.WorkflowService;
import org.upyog.rs.util.RequestServiceUtil;
import org.upyog.rs.web.models.Workflow;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingDetail;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingRequest;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingSearchCriteria;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link WaterTankerServiceImpl}.
 */
@ExtendWith(MockitoExtension.class)
class WaterTankerServiceImplTest {

    @Mock private EnrichmentService enrichmentService;
    @Mock private RequestServiceRepository requestServiceRepository;
    @Mock private WorkflowService workflowService;
    @Mock private DemandService demandService;
    @Mock private UserIdentityResolutionService userIdentityResolutionService;
    @Mock private RequestServiceConfiguration config;
    @Mock private UserService userService;

    @InjectMocks
    private WaterTankerServiceImpl waterTankerService;

    @Test
    void getWaterTankerBookingDetails_whenRepositoryEmpty_returnsEmptyList() {
        WaterTankerBookingSearchCriteria criteria = WaterTankerBookingSearchCriteria.builder().tenantId("pb.amritsar").build();
        when(requestServiceRepository.getWaterTankerBookingDetails(criteria)).thenReturn(Collections.emptyList());

        RequestInfo info = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN").build())
                .build();
        assertThat(waterTankerService.getWaterTankerBookingDetails(info, criteria)).isEmpty();
    }

    @Test
    void getWaterTankerBookingDetails_whenCallerMissing_throwsCustomException() {
        WaterTankerBookingSearchCriteria criteria = WaterTankerBookingSearchCriteria.builder().tenantId("pb.amritsar").build();
        assertThrows(CustomException.class,
                () -> waterTankerService.getWaterTankerBookingDetails(RequestInfo.builder().build(), criteria));
    }

    @Test
    void searchAndCount_whenEmployeeUnknownMobile_returnsEmptyAndZero() {
        WaterTankerBookingSearchCriteria criteria = WaterTankerBookingSearchCriteria.builder()
                .tenantId("pg.citya").mobileNumber("9999900000").build();
        RequestInfo info = RequestInfo.builder().userInfo(User.builder()
                .uuid("emp-1").type("EMPLOYEE").build()).build();
        when(userIdentityResolutionService.searchUserUuidsByMobile(info, "pg.citya", "9999900000"))
                .thenReturn(Collections.emptyList());

        assertThat(waterTankerService.getWaterTankerBookingDetails(info, criteria)).isEmpty();
        assertThat(criteria.getMobileNumber()).isNull();

        WaterTankerBookingSearchCriteria countCriteria = WaterTankerBookingSearchCriteria.builder()
                .tenantId("pg.citya").mobileNumber("9999900000").build();
        assertThat(waterTankerService.getApplicationsCount(countCriteria, info)).isZero();
        assertThat(countCriteria.getMobileNumber()).isNull();
    }

    @Test
    void getApplicationsCount_whenCallerMissing_throwsCustomException() {
        WaterTankerBookingSearchCriteria criteria = WaterTankerBookingSearchCriteria.builder().tenantId("pb.amritsar").build();
        assertThrows(CustomException.class,
                () -> waterTankerService.getApplicationsCount(criteria, RequestInfo.builder().build()));
    }

    @Test
    void validateBookingCreateInput_whenMissingAddressOrApplicant_throwsCustomException() {
        RequestInfo citizenInfo = RequestInfo.builder().userInfo(User.builder()
                .uuid("cit-1").type("CITIZEN").build()).build();
        assertThrows(CustomException.class,
                () -> RequestServiceUtil.validateBookingCreateInput(
                        citizenInfo, null, null, null, null, null));

        RequestInfo empInfo = RequestInfo.builder().userInfo(User.builder()
                .uuid("emp-1").type("EMPLOYEE").build()).build();
        assertThrows(CustomException.class,
                () -> RequestServiceUtil.validateBookingCreateInput(
                        empInfo, 1L, null, null, null, null));
    }

    @Test
    void createNewWaterTankerBookingRequest_withAddressId_resolvesIdentityAndStripsPii() {
        User citizen = User.builder().uuid("cit-1").type("CITIZEN").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(citizen).build();
        WaterTankerBookingDetail detail = WaterTankerBookingDetail.builder()
                .tenantId("pg.citya")
                .userUuid("cit-1")
                .addressId(42L)
                .build();
        WaterTankerBookingRequest request = WaterTankerBookingRequest.builder()
                .requestInfo(requestInfo)
                .waterTankerBookingDetail(detail)
                .build();

        when(userIdentityResolutionService.resolveUserUuid(requestInfo, "pg.citya", "cit-1", null))
                .thenReturn("cit-1");
        when(userIdentityResolutionService.resolveAddressId(requestInfo, "pg.citya", "cit-1", 42L, null))
                .thenReturn(42L);

        WaterTankerBookingDetail result = waterTankerService.createNewWaterTankerBookingRequest(request);

        assertEquals("cit-1", result.getUserUuid());
        assertEquals(42L, result.getAddressId());
        assertNull(result.getApplicantDetail());
        assertNull(result.getAddress());
    }

    @Test
    void updateWaterTankerBooking_citizenWithEmployeeAction_throwsUnauthorized() {
        User citizen = User.builder().uuid("cit-1").type("CITIZEN").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(citizen).build();
        WaterTankerBookingDetail detail = WaterTankerBookingDetail.builder()
                .bookingNo("WT-1")
                .workflow(Workflow.builder().action("APPROVE").build())
                .build();
        WaterTankerBookingRequest request = WaterTankerBookingRequest.builder()
                .requestInfo(requestInfo)
                .waterTankerBookingDetail(detail)
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> waterTankerService.updateWaterTankerBooking(request, null));
        assertEquals("UNAUTHORIZED_UPDATE", ex.getCode());
    }
}
