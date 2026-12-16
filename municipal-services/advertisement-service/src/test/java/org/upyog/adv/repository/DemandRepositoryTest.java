// generated-by: generate_per_class_unit_tests.py
package org.upyog.adv.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.upyog.adv.config.BookingConfiguration;
import org.upyog.adv.repository.ServiceRequestRepository;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class DemandRepositoryTest {
    @Mock
    private ServiceRequestRepository serviceRequestRepository;
    @Mock
    private BookingConfiguration config;
    @Mock
    private ObjectMapper mapper;
    @Mock
    private org.upyog.adv.util.UserUtil userUtil;

    private DemandRepository subject;

    @BeforeEach
    void setUp() {
        subject = new DemandRepository(serviceRequestRepository, config, mapper, userUtil);
    }


    @Test
    void saveDemand_whenSubjectReady_subjectIsNotNull() {
        assertThat(subject).isNotNull();
    }

    @Test
    void cancelDemand_sendsSystemUserInfoInUpdatePayload() {
        org.mockito.Mockito.when(config.getBillingHost()).thenReturn("http://billing");
        org.mockito.Mockito.when(config.getDemandSearchEndpoint()).thenReturn("/demand/_search");
        org.mockito.Mockito.when(config.getDemandUpdateEndpoint()).thenReturn("/demand/_update");
        org.mockito.Mockito.when(config.getBusinessServiceName()).thenReturn("ADV");
        org.mockito.Mockito.when(config.getUserHost()).thenReturn("http://user");
        org.mockito.Mockito.when(config.getUserSearchEndpoint()).thenReturn("/user/_search");
        org.mockito.Mockito.when(config.getInternalMicroserviceUserName()).thenReturn("INTERNAL_MICROSERVICE_USER");
        org.mockito.Mockito.when(config.getInternalMicroserviceUserType()).thenReturn("SYSTEM");
        org.mockito.Mockito.when(userUtil.getStateLevelTenant("pg.citya")).thenReturn("pg");

        org.egov.common.contract.request.User systemUser = org.egov.common.contract.request.User.builder()
                .uuid("sys-user-uuid")
                .type("CITIZEN")
                .roles(java.util.List.of(org.egov.common.contract.request.Role.builder()
                        .code("CITIZEN").name("Citizen").build()))
                .build();
        digit.models.coremodels.UserDetailResponse userDetailResponse =
                new digit.models.coremodels.UserDetailResponse(null, java.util.List.of(systemUser));
        org.mockito.Mockito.when(userUtil.userCall(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any())).thenReturn(userDetailResponse);

        org.upyog.adv.web.models.billing.Demand activeDemand = org.upyog.adv.web.models.billing.Demand.builder()
                .id("d-1")
                .status(org.upyog.adv.web.models.billing.Demand.StatusEnum.ACTIVE)
                .build();
        org.upyog.adv.web.models.billing.DemandResponse searchResponse = org.upyog.adv.web.models.billing.DemandResponse.builder()
                .demands(java.util.List.of(activeDemand))
                .build();
        org.upyog.adv.web.models.billing.DemandResponse updateResponse = org.upyog.adv.web.models.billing.DemandResponse.builder()
                .demands(java.util.List.of(activeDemand))
                .build();

        java.util.Map<String, Object> rawSearch = new java.util.HashMap<>();
        java.util.Map<String, Object> rawUpdate = new java.util.HashMap<>();
        org.mockito.Mockito.when(serviceRequestRepository.fetchResult(
                org.mockito.ArgumentMatchers.argThat(sb -> sb != null && sb.toString().contains("/demand/_search")),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(rawSearch);
        org.mockito.Mockito.when(serviceRequestRepository.fetchResult(
                org.mockito.ArgumentMatchers.argThat(sb -> sb != null && sb.toString().contains("/demand/_update")),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(rawUpdate);
        org.mockito.Mockito.when(mapper.convertValue(rawSearch, org.upyog.adv.web.models.billing.DemandResponse.class))
                .thenReturn(searchResponse);
        org.mockito.Mockito.when(mapper.convertValue(rawUpdate, org.upyog.adv.web.models.billing.DemandResponse.class))
                .thenReturn(updateResponse);

        subject.cancelDemand("pg.citya", "ADV-001");

        org.mockito.ArgumentCaptor<org.upyog.adv.web.models.billing.DemandRequest> captor =
                org.mockito.ArgumentCaptor.forClass(org.upyog.adv.web.models.billing.DemandRequest.class);
        org.mockito.Mockito.verify(serviceRequestRepository).fetchResult(
                org.mockito.ArgumentMatchers.argThat(sb -> sb != null && sb.toString().contains("/demand/_update")),
                captor.capture());

        org.upyog.adv.web.models.billing.DemandRequest updatePayload = captor.getValue();
        assertThat(updatePayload.getRequestInfo()).isNotNull();
        assertThat(updatePayload.getRequestInfo().getUserInfo()).isNotNull();
        assertThat(updatePayload.getRequestInfo().getUserInfo().getUuid()).isNotBlank();
        assertThat(updatePayload.getRequestInfo().getUserInfo().getRoles()).isNotEmpty();
        assertThat(updatePayload.getDemands()).hasSize(1);
        assertThat(updatePayload.getDemands().get(0).getStatus())
                .isEqualTo(org.upyog.adv.web.models.billing.Demand.StatusEnum.CANCELLED);
    }

}
