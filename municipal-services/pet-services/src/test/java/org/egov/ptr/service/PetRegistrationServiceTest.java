package org.egov.ptr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;

import java.util.Collections;
import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.PetApplicationSearchCriteria;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.repository.PetRegistrationRepository;
import org.egov.ptr.user.service.PetIdentityService;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PetRegistrationServiceTest {

    @Mock private PetRegistrationRepository petRegistrationRepository;
    @Mock private PetIdentityService identityService;
    @Mock private PetConfiguration config;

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
}
