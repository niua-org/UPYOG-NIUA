package org.egov.ewst.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.ewst.config.EwasteConfiguration;
import org.egov.ewst.models.AuditDetails;
import org.egov.ewst.models.EwasteApplication;
import org.egov.ewst.models.EwasteApplicationSearchCriteria;
import org.egov.ewst.models.EwasteDetails;
import org.egov.ewst.models.EwasteRegistrationRequest;
import org.egov.ewst.models.Workflow;
import org.egov.ewst.producer.Producer;
import org.egov.ewst.repository.EwasteApplicationRepository;
import org.egov.ewst.user.mapper.UserAddressMapper;
import org.egov.ewst.user.service.UserIdentityResolutionService;
import org.egov.ewst.validator.EwasteRequestValidator;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EwasteServiceTest {

    @Mock private Producer producer;
    @Mock private EwasteConfiguration config;
    @Mock private EnrichmentService enrichmentService;
    @Mock private EwasteRequestValidator validator;
    @Mock private WorkflowService wfService;
    @Mock private EwasteApplicationRepository ewasteApplicationRepository;
    @Mock private UserIdentityResolutionService userIdentityResolutionService;
    @Mock private UserAddressMapper userAddressMapper;
    @Mock private EwasteEncryptionService ewasteEncryptionService;

    @InjectMocks
    private EwasteService ewasteService;

    @Test
    void searchEwasteApplications_whenRepositoryEmpty_returnsEmptyList() {
        EwasteApplicationSearchCriteria criteria = EwasteApplicationSearchCriteria.builder().tenantId("pb.amritsar").build();
        when(ewasteApplicationRepository.getApplication(criteria)).thenReturn(Collections.emptyList());

        assertThat(ewasteService.searchEwasteApplications(RequestInfo.builder().build(), criteria)).isEmpty();
    }

    /** Verifies SENDPICKUPALERT succeeds when ewasteDetails are unchanged. */
    @Test
    void updateEwasteRequest_sendPickupAlertWithUnchangedProducts_succeeds() {
        EwasteDetails detail = EwasteDetails.builder().productId("p1").productName("Camera").quantity("1").price("500").build();
        EwasteApplication existing = EwasteApplication.builder()
                .id("app-1").tenantId("pg.citya").requestStatus("PRODUCTVERIFIED")
                .ewasteDetails(List.of(detail)).auditDetails(AuditDetails.builder().build()).build();
        EwasteApplication payload = EwasteApplication.builder()
                .id("app-1").tenantId("pg.citya").pickUpDate("2026-12-17")
                .ewasteDetails(List.of(EwasteDetails.builder().productId("p1").productName("Camera").quantity("1").price("500").build()))
                .workflow(Workflow.builder().action("SENDPICKUPALERT").build()).build();
        EwasteRegistrationRequest req = EwasteRegistrationRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("emp-1").build()).build())
                .ewasteApplication(List.of(payload)).build();

        when(validator.validateApplicationExistence(payload)).thenReturn(existing);
        when(config.getUpdateEwasteTopic()).thenReturn("update-ewaste-request");

        EwasteApplication updated = ewasteService.updateEwasteRequest(req);

        assertThat(updated.getRequestStatus()).isEqualTo("COMPLETIONPENDING");
        assertThat(updated.getPickUpDate()).isEqualTo("2026-12-17");
        verify(producer).push(any(), any());
    }

    /** Verifies COMPLETEREQUEST persists paymentMode when ewasteDetails are unchanged. */
    @Test
    void updateEwasteRequest_completeRequestWithUnchangedProducts_persistsPaymentMode() {
        EwasteDetails detail = EwasteDetails.builder().productId("p1").productName("Camera").quantity("1").price("500").build();
        EwasteApplication existing = EwasteApplication.builder()
                .id("app-1").tenantId("pg.citya").requestStatus("COMPLETIONPENDING")
                .ewasteDetails(List.of(detail)).auditDetails(AuditDetails.builder().build()).build();
        EwasteApplication payload = EwasteApplication.builder()
                .id("app-1").tenantId("pg.citya").transactionId("TXN-1").paymentMode("UPI").finalAmount("450")
                .ewasteDetails(List.of(EwasteDetails.builder().productId("p1").productName("Camera").quantity("1").price("500").build()))
                .workflow(Workflow.builder().action("COMPLETEREQUEST").build()).build();
        EwasteRegistrationRequest req = EwasteRegistrationRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("emp-1").build()).build())
                .ewasteApplication(List.of(payload)).build();

        when(validator.validateApplicationExistence(payload)).thenReturn(existing);
        when(config.getUpdateEwasteTopic()).thenReturn("update-ewaste-request");

        EwasteApplication updated = ewasteService.updateEwasteRequest(req);

        assertThat(updated.getRequestStatus()).isEqualTo("REQUESTCOMPLETED");
        assertThat(updated.getPaymentMode()).isEqualTo("UPI");
        assertThat(updated.getTransactionId()).isEqualTo("TXN-1");
    }

    /** Verifies product edits are rejected outside NEWREQUEST and REQUESTCREATED. */
    @Test
    void updateEwasteRequest_productEditOutsideInitialState_throwsCustomException() {
        EwasteDetails existingDetail = EwasteDetails.builder().productId("p1").productName("Camera").quantity("1").price("500").build();
        EwasteApplication existing = EwasteApplication.builder()
                .id("app-1").tenantId("pg.citya").requestStatus("PRODUCTVERIFIED")
                .ewasteDetails(List.of(existingDetail)).auditDetails(AuditDetails.builder().build()).build();
        EwasteApplication payload = EwasteApplication.builder()
                .id("app-1").tenantId("pg.citya")
                .ewasteDetails(List.of(EwasteDetails.builder().productId("p1").productName("Camera").quantity("2").price("1000").build()))
                .workflow(Workflow.builder().action("SENDPICKUPALERT").build()).build();
        EwasteRegistrationRequest req = EwasteRegistrationRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("emp-1").build()).build())
                .ewasteApplication(List.of(payload)).build();

        when(validator.validateApplicationExistence(payload)).thenReturn(existing);

        assertThatThrownBy(() -> ewasteService.updateEwasteRequest(req))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("Products can only be updated when the request is in initial state");
    }

    /** Verifies detailSearch returns paymentMode from repository results. */
    @Test
    void detailSearchEwasteApplications_returnsPaymentMode() {
        EwasteApplication app = EwasteApplication.builder()
                .id("app-1").tenantId("pg.citya").paymentMode("UPI").transactionId("TXN-1").build();
        EwasteApplicationSearchCriteria criteria = EwasteApplicationSearchCriteria.builder()
                .tenantId("pg.citya").requestId("REQ-1").build();
        when(ewasteApplicationRepository.getApplication(criteria)).thenReturn(List.of(app));

        List<EwasteApplication> result = ewasteService.searchEwasteApplicationDetails(
                RequestInfo.builder().userInfo(User.builder().type("EMPLOYEE").build()).build(), criteria);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getPaymentMode()).isEqualTo("UPI");
    }

    /** Verifies citizen callers are rejected when attempting to update request status. */
    @Test
    void updateEwasteRequest_citizenCaller_throwsUnauthorized() {
        EwasteApplication existing = EwasteApplication.builder()
                .id("app-1").tenantId("pg.citya").userUuid("cit-1").requestStatus("REQUESTCREATED").build();
        EwasteApplication payload = EwasteApplication.builder()
                .id("app-1").tenantId("pg.citya")
                .workflow(Workflow.builder().action("VERIFYPRODUCT").build()).build();
        EwasteRegistrationRequest req = EwasteRegistrationRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("cit-2").type("CITIZEN").build()).build())
                .ewasteApplication(List.of(payload)).build();

        when(validator.validateApplicationExistence(payload)).thenReturn(existing);

        assertThatThrownBy(() -> ewasteService.updateEwasteRequest(req))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("Citizen cannot update another citizen's application");
    }
}
