// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.service.impl;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.DemandRepository;
import org.egov.garbageservice.repository.GarbageRepository;
import org.egov.garbageservice.service.DemandService;
import org.egov.garbageservice.service.GarbageCalculationService;
import org.egov.garbageservice.service.NotificationService;
import org.egov.garbageservice.service.PropertyService;
import org.egov.garbageservice.service.UserService;
import org.egov.garbageservice.service.WorkflowService;
import org.egov.garbageservice.util.IdgenUtil;
import org.egov.garbageservice.util.ResponseInfoFactory;
import org.egov.garbageservice.util.ServiceConstants;
import org.egov.garbageservice.web.models.billing.Demand;
import org.egov.garbageservice.web.models.billing.DemandDetail;
import org.egov.garbageservice.web.models.garbage.FeeEstimateItem;
import org.egov.garbageservice.web.models.garbage.FeeEstimateResponse;
import org.egov.garbageservice.web.models.garbage.ApplicantDetail;
import org.egov.garbageservice.web.models.garbage.GarbageApplication;
import org.egov.garbageservice.web.models.garbage.GarbageMonthlyRentPayment;
import org.egov.garbageservice.web.models.garbage.GarbageRequest;
import org.egov.garbageservice.web.models.garbage.GarbageSpecification;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GarbageServiceImplTest {

    @Mock
    private GarbageRepository garbageRepository;

    @Mock
    private UserService userService;

    @Mock
    private PropertyService propertyService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private WorkflowService workflowService;

    @Mock
    private DemandRepository demandRepository;

    @Mock
    private DemandService demandService;

    @Mock
    private IdgenUtil idgenUtil;

    @Mock
    private ResponseInfoFactory responseInfoFactory;

    @Mock
    private GarbageServiceConfig config;

    @Mock
    private GarbageCalculationService calculationService;

    @InjectMocks
    private GarbageServiceImpl subject;

    @Test
    void subject_whenConstructed_isNotNull() {
        assertThat(subject).isNotNull();
    }

    @Test
    void getFeeEstimate_whenPaid_returnsEstimateRows() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(User.builder().uuid("owner-1").build());

        GarbageApplication app = GarbageApplication.builder()
                .applicationNo("GC-1")
                .tenantId("pg.citya")
                .ownerUuid("owner-1")
                .status("PENDING_FOR_APPROVAL")
                .paymentAmount(BigDecimal.ZERO)
                .garbageSpecification(GarbageSpecification.builder().no_of_units(1).build())
                .build();

        when(garbageRepository.getGarbageApplications(any())).thenReturn(Collections.singletonList(app));
        when(config.getBusinessService()).thenReturn("GC");
        when(garbageRepository.getMonthlyPayments("GC-1", "pg.citya")).thenReturn(Collections.singletonList(
                GarbageMonthlyRentPayment.builder()
                        .billNo("BILL-1")
                        .demandId("DEMAND-1")
                        .billAmount(new BigDecimal("100"))
                        .paidAmount(new BigDecimal("100"))
                        .penaltyAmount(BigDecimal.ZERO)
                        .build()
        ));
        when(demandRepository.searchAllDemands(requestInfo, "pg.citya", "GC-1", "GC", false)).thenReturn(Collections.singletonList(
                Demand.builder()
                        .id("DEMAND-1")
                        .demandDetails(Collections.singletonList(
                                DemandDetail.builder()
                                        .taxHeadMasterCode(ServiceConstants.GRBG_TAX_HEAD_CODE)
                                        .taxAmount(new BigDecimal("100"))
                                        .build()
                        ))
                        .build()
        ));
        when(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true)).thenReturn(new ResponseInfo());

        FeeEstimateResponse response = subject.getFeeEstimate("GC-1", "pg.citya", "BILL-1", requestInfo);

        assertThat(response.getEstimate()).extracting(FeeEstimateItem::getLabel)
                .contains("GC_UNIT_RATE", "GC_NO_OF_UNITS", "GC_MONTHLY_FEE", "GC_BILL_AMOUNT", "GC_AMOUNT_PAID", "GC_AMOUNT_DUE");
    }

    @Test
    void create_whenVacantFloorRemains_allowsTenantOnVacantFloor() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(User.builder().uuid("owner-1").build());

        GarbageApplication existingOwner = GarbageApplication.builder()
                .applicationNo("GC-OWNER")
                .tenantId("pg.citya")
                .propertyId("PG-PT-1013-037501")
                .ownerUuid("owner-1")
                .floorNo("0")
                .status("PENDING_FOR_VERIFICATION")
                .connectionStatus("IN_WORKFLOW")
                .garbageSpecification(GarbageSpecification.builder().propertyType("OWNER").floorNo("0").build())
                .build();
        GarbageApplication tenantApp = GarbageApplication.builder()
                .tenantId("pg.citya")
                .propertyId("PG-PT-1013-037501")
                .floorNo("2")
                .garbageSpecification(GarbageSpecification.builder().propertyType("TENANT").floorNo("2").no_of_units(1).build())
                .applicantDetails(Collections.singletonList(ApplicantDetail.builder().mobileNumber("9999999999").build()))
                .build();

        when(propertyService.fetchPropertyFloors("pg.citya", "PG-PT-1013-037501", requestInfo))
                .thenReturn(Arrays.asList("0", "1", "2"));
        when(garbageRepository.getGarbageApplications(any())).thenReturn(Collections.singletonList(existingOwner));
        when(idgenUtil.generateApplicationNumber(requestInfo, "pg.citya")).thenReturn("GC-TENANT");
        when(idgenUtil.generateGarbageNumber(requestInfo, "pg.citya")).thenReturn("GB-TENANT");
        when(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true)).thenReturn(new ResponseInfo());

        GarbageRequest request = GarbageRequest.builder()
                .requestInfo(requestInfo)
                .garbageApplications(Collections.singletonList(tenantApp))
                .build();

        assertThat(subject.create(request).getGarbageApplications()).hasSize(1);
        assertThat(tenantApp.getParentApplicationNo()).isEqualTo("GC-OWNER");
        assertThat(tenantApp.getFloorNo()).isEqualTo("2");
    }

    @Test
    void create_whenEveryFloorOccupied_rejectsNewApplication() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(User.builder().uuid("owner-1").build());

        GarbageApplication existingOwner = GarbageApplication.builder()
                .applicationNo("GC-OWNER")
                .propertyId("PG-PT-1013-037501")
                .floorNo("0")
                .status("APPROVED")
                .connectionStatus("ACTIVE")
                .garbageSpecification(GarbageSpecification.builder().propertyType("OWNER").floorNo("0").build())
                .build();
        GarbageApplication existingTenant = GarbageApplication.builder()
                .applicationNo("GC-TENANT")
                .propertyId("PG-PT-1013-037501")
                .floorNo("1")
                .status("APPROVED")
                .connectionStatus("ACTIVE")
                .garbageSpecification(GarbageSpecification.builder().propertyType("TENANT").floorNo("1").build())
                .build();
        GarbageApplication tenantApp = GarbageApplication.builder()
                .tenantId("pg.citya")
                .propertyId("PG-PT-1013-037501")
                .floorNo("1")
                .garbageSpecification(GarbageSpecification.builder().propertyType("TENANT").floorNo("1").build())
                .build();

        when(propertyService.fetchPropertyFloors("pg.citya", "PG-PT-1013-037501", requestInfo))
                .thenReturn(Arrays.asList("0", "1"));
        when(garbageRepository.getGarbageApplications(any())).thenReturn(Arrays.asList(existingOwner, existingTenant));

        GarbageRequest request = GarbageRequest.builder()
                .requestInfo(requestInfo)
                .garbageApplications(Collections.singletonList(tenantApp))
                .build();

        assertThatThrownBy(() -> subject.create(request))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("No vacant unit is available");
    }
}
