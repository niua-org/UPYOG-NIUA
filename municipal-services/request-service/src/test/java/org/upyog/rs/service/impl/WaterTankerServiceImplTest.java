package org.upyog.rs.service.impl;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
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
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingSearchCriteria;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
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
                .userInfo(org.egov.common.contract.request.User.builder().uuid("cit-1").type("CITIZEN").build())
                .build();
        assertThat(waterTankerService.getWaterTankerBookingDetails(info, criteria)).isEmpty();
    }

    @Test
    void getWaterTankerBookingDetails_whenCallerMissing_throwsCustomException() {
        WaterTankerBookingSearchCriteria criteria = WaterTankerBookingSearchCriteria.builder().tenantId("pb.amritsar").build();
        org.junit.jupiter.api.Assertions.assertThrows(org.egov.tracer.model.CustomException.class,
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
        org.junit.jupiter.api.Assertions.assertThrows(org.egov.tracer.model.CustomException.class,
                () -> waterTankerService.getApplicationsCount(criteria, RequestInfo.builder().build()));
    }

    @Test
    void validateBookingCreateInput_whenMissingAddressOrApplicant_throwsCustomException() {
        RequestInfo citizenInfo = RequestInfo.builder().userInfo(User.builder()
                .uuid("cit-1").type("CITIZEN").build()).build();
        org.junit.jupiter.api.Assertions.assertThrows(org.egov.tracer.model.CustomException.class,
                () -> org.upyog.rs.util.RequestServiceUtil.validateBookingCreateInput(
                        citizenInfo, null, null, null, null, null));

        RequestInfo empInfo = RequestInfo.builder().userInfo(User.builder()
                .uuid("emp-1").type("EMPLOYEE").build()).build();
        org.junit.jupiter.api.Assertions.assertThrows(org.egov.tracer.model.CustomException.class,
                () -> org.upyog.rs.util.RequestServiceUtil.validateBookingCreateInput(
                        empInfo, 1L, null, null, null, null));
    }
}
