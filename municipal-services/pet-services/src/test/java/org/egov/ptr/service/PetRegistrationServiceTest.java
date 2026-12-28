package org.egov.ptr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.PetApplicationSearchCriteria;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.models.PetRegistrationRequest;
import org.egov.ptr.models.Workflow;
import org.egov.ptr.models.workflow.State;
import org.egov.ptr.producer.Producer;
import org.egov.ptr.repository.PetRegistrationRepository;
import org.egov.ptr.user.service.PetIdentityService;
import org.egov.ptr.util.PTRConstants;
import org.egov.ptr.validator.PetApplicationValidator;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PetRegistrationServiceTest {

    @Mock private PetRegistrationRepository petRegistrationRepository;
    @Mock private PetIdentityService identityService;
    @Mock private PetConfiguration config;
    @Mock private PetApplicationValidator validator;
    @Mock private WorkflowService workflowService;
    @Mock private EnrichmentService enrichmentService;
    @Mock private Producer producer;

    @InjectMocks
    private PetRegistrationService petRegistrationService;

    @BeforeEach
    void setUpPagination() {
        lenient().when(config.getDefaultSearchLimit()).thenReturn(50);
        lenient().when(config.getDefaultSearchOffset()).thenReturn(0);
        lenient().when(config.getMaxSearchLimit()).thenReturn(5000);
    }

    @Test
    void searchPtrApplications_whenRepositoryEmpty_returnsEmptyList() {
        PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().tenantId("pb.amritsar").build();
        when(petRegistrationRepository.getApplications(criteria)).thenReturn(Collections.emptyList());

        assertThat(petRegistrationService.searchPtrApplications(RequestInfo.builder().build(), criteria)).isEmpty();
    }

    /** List search enriches names only and returns the summary objects. */
    @Test
    void searchPtrApplications_returnsSummaryAfterSummaryEnrichment() {
        PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().tenantId("pb.amritsar").build();
        PetRegistrationApplication full = PetRegistrationApplication.builder().applicationNumber("PT-1")
                .mobileNumber("9876543210").build();
        PetRegistrationApplication summary = PetRegistrationApplication.builder().applicationNumber("PT-1").build();
        when(petRegistrationRepository.getApplications(criteria)).thenReturn(List.of(full));
        when(identityService.toSummary(full)).thenReturn(summary);

        List<PetRegistrationApplication> result = petRegistrationService
                .searchPtrApplications(RequestInfo.builder().build(), criteria);

        assertThat(result).containsExactly(summary);
        verify(identityService).enrich(anyList(), any(), eq(true));
    }

    /** Detail search without an application number or ids is rejected before any query runs. */
    @Test
    void detailSearchPtrApplications_withoutKey_throws() {
        PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().tenantId("pb.amritsar").build();

        assertThatThrownBy(() -> petRegistrationService.detailSearchPtrApplications(RequestInfo.builder().build(), criteria))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode())
                .isEqualTo(PTRConstants.PET_DETAIL_SEARCH_KEY_REQUIRED);
        verify(petRegistrationRepository, never()).getApplications(any());
    }

    /** Detail search with an application number returns the full, enriched record. */
    @Test
    void detailSearchPtrApplications_withApplicationNumber_returnsFullRecord() {
        PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().tenantId("pb.amritsar")
                .applicationNumber("PT-1").build();
        PetRegistrationApplication full = PetRegistrationApplication.builder().applicationNumber("PT-1")
                .mobileNumber("9876543210").build();
        when(petRegistrationRepository.getApplications(criteria)).thenReturn(List.of(full));

        List<PetRegistrationApplication> result = petRegistrationService
                .detailSearchPtrApplications(RequestInfo.builder().build(), criteria);

        assertThat(result).containsExactly(full);
        verify(identityService).enrich(anyList(), any(), eq(false));
    }

    @Test
    void citizenSearchScopesLegacyMobileFromAuthenticatedCallerForListAndCount() {
        RequestInfo request = citizen("citizen", "9876543210");
        PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().tenantId("pg.amritsar")
                .mobileNumber("1111111111").build();
        when(petRegistrationRepository.getApplications(criteria)).thenReturn(Collections.emptyList());
        when(petRegistrationRepository.getApplicationCount(criteria)).thenReturn(3);

        assertThat(petRegistrationService.searchPtrApplications(request, criteria)).isEmpty();
        assertThat(petRegistrationService.countPtrApplications(request, criteria)).isEqualTo(3);

        assertThat(criteria.getCitizenOwnerUuid()).isEqualTo("citizen");
        assertThat(criteria.getCitizenOwnerMobile()).isEqualTo("9876543210");
        assertThat(criteria.getMobileNumber()).isNull();
    }

    @Test
    void detailSearchDoesNotTruncateRequestedKeysAndUsesAuthenticatedLegacyMobile() {
        RequestInfo request = citizen("citizen", "9876543210");
        List<String> ids = IntStream.rangeClosed(1, 75).mapToObj(i -> "id-" + i).toList();
        PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().tenantId("pg.amritsar")
                .ids(ids).limit(1).offset(2).build();
        List<PetRegistrationApplication> applications = IntStream.rangeClosed(1, 75)
                .mapToObj(i -> PetRegistrationApplication.builder().applicationNumber("PT-" + i).build()).toList();
        when(petRegistrationRepository.getApplications(criteria)).thenAnswer(invocation -> {
            assertThat(criteria.getLimit()).isNull();
            assertThat(criteria.getOffset()).isNull();
            assertThat(criteria.getCitizenOwnerMobile()).isEqualTo("9876543210");
            return applications;
        });
        when(identityService.isVisibleToCitizen(any(), any())).thenAnswer(invocation -> true);

        assertThat(petRegistrationService.detailSearchPtrApplications(request, criteria)).hasSize(75);
        assertThat(criteria.getIds()).hasSize(75);
        verify(identityService).isVisibleToCitizen(eq(request.getUserInfo()), eq(applications.get(0)));
    }

    @Test
    void detailSearchIgnoresPaginationForApplicationNumbersAfterAListSearch() {
        List<String> numbers = IntStream.rangeClosed(1, 60).mapToObj(i -> "PT-" + i).toList();
        PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().tenantId("pg.amritsar")
                .listOfApplicationNumbers(numbers).limit(1).offset(1).build();
        when(petRegistrationRepository.getApplications(criteria)).thenReturn(Collections.emptyList());
        petRegistrationService.searchPtrApplications(RequestInfo.builder().build(), criteria);

        assertThat(petRegistrationService.detailSearchPtrApplications(RequestInfo.builder().build(), criteria)).isEmpty();
        assertThat(criteria.getLimit()).isNull();
        assertThat(criteria.getOffset()).isNull();
        assertThat(criteria.getListOfApplicationNumbers()).hasSize(60);
    }

    @Test
    void citizenSearchWithoutUuidDoesNotFallBackToUnrestrictedQueries() {
        RequestInfo request = citizen(null, "9876543210");
        PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().tenantId("pg.amritsar").build();

        assertThatThrownBy(() -> petRegistrationService.searchPtrApplications(request, criteria))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode()).isEqualTo("UNAUTHORIZED_USER_UUID");
        verify(petRegistrationRepository, never()).getApplications(any());
    }

    private RequestInfo citizen(String uuid, String mobile) {
        return RequestInfo.builder().userInfo(User.builder().uuid(uuid).mobileNumber(mobile)
                .roles(List.of(Role.builder().code("CITIZEN").build())).build()).build();
    }

    @Test
    void updatePersistsEncryptedContactBeforePreparingResponse() {
        RequestInfo requestInfo = RequestInfo.builder().build();
        PetRegistrationApplication input = PetRegistrationApplication.builder()
                .workflow(Workflow.builder().action("VERIFY").build()).build();
        PetRegistrationApplication existing = PetRegistrationApplication.builder()
                .additionalInfo(Map.of("emailId", "encrypted-email")).build();
        PetRegistrationRequest request = PetRegistrationRequest.builder().requestInfo(requestInfo)
                .petRegistrationApplications(List.of(input)).build();
        when(validator.validateApplicationExistence(input)).thenReturn(existing);
        when(workflowService.updateWorkflowStatus(request)).thenReturn(State.builder().applicationStatus("PENDING").build());
        when(config.getUpdatePtrTopic()).thenReturn("update-ptr");
        doAnswer(invocation -> {
            assertThat(existing.getAdditionalInfo()).containsEntry("emailId", "encrypted-email");
            return null;
        }).when(producer).push("update-ptr", request);
        doAnswer(invocation -> {
            existing.setEmailId("person@example.com");
            existing.setAdditionalInfo(null);
            return null;
        }).when(identityService).decryptAdditionalInfo(anyList(), eq(requestInfo));

        PetRegistrationApplication result = petRegistrationService.updatePtrApplication(request);

        InOrder order = inOrder(producer, identityService);
        order.verify(producer).push("update-ptr", request);
        order.verify(identityService).decryptAdditionalInfo(anyList(), eq(requestInfo));
        assertThat(result.getEmailId()).isEqualTo("person@example.com");
        assertThat(result.getAdditionalInfo()).isNull();
    }
}
