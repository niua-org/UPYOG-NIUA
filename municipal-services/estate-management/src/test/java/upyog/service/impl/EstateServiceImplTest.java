package upyog.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import upyog.config.EstateConfiguration;
import upyog.config.ServiceConstants;
import upyog.repository.EstateRepository;
import upyog.service.AssetService;
import upyog.service.DemandService;
import upyog.service.EnrichmentService;
import upyog.service.EstateEncryptionService;
import upyog.service.UserIdentityResolutionService;
import upyog.web.models.Allotment;
import upyog.web.models.AllotmentRequest;
import upyog.web.models.AllotmentResponse;
import upyog.web.models.AllotmentSearchCriteria;
import upyog.web.models.AllotmentSearchRequest;
import upyog.web.models.ApplicantDetail;
import upyog.web.models.Asset;
import upyog.web.models.AssetRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link EstateServiceImpl} covering create, search, detailsearch, and update flows.
 */
@ExtendWith(MockitoExtension.class)
class EstateServiceImplTest {

    @Mock private EnrichmentService enrichmentService;
    @Mock private EstateRepository estateRepository;
    @Mock private UserIdentityResolutionService userIdentityResolutionService;
    @Mock private EstateEncryptionService encryptionService;
    @Mock private AssetService assetService;
    @Mock private DemandService demandService;

    private EstateConfiguration estateConfiguration;
    private EstateServiceImpl estateService;

    @BeforeEach
    void setUp() {
        estateConfiguration = new EstateConfiguration();
        estateConfiguration.setEstateAllotmentSaveTopic("save-allotment-details");
        estateConfiguration.setEstateAllotmentUpdateTopic("update-allotment-details");
        estateConfiguration.setEstateAssetUpdateTopic("update-asset-details");
        estateConfiguration.setStateLevelTenantId("pg");
        estateConfiguration.setOnBehalfRoles(List.of("EST_CEMP", "SUPERUSER"));
        estateService = new EstateServiceImpl(
                enrichmentService, estateRepository, userIdentityResolutionService,
                encryptionService, estateConfiguration, assetService, demandService);
    }

    @Test
    void createAsset_whenNoAssets_throws() {
        AssetRequest request = new AssetRequest();
        request.setRequestInfo(RequestInfo.builder().build());

        assertThatThrownBy(() -> estateService.createAsset(request))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("at least one asset");
    }

    @Test
    void createAllotment_resolvesEncryptsStripsKafkaAndHydratesResponse() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();

        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setAssetNo("EST-1");
        allotment.setAgreementStartDate(LocalDate.now().plusDays(1));
        allotment.setAlloteeName("Alice");
        allotment.setMobileNo("9999999999");
        allotment.setEmailId("alice@example.com");
        allotment.setAlternateMobileNo("8888888888");
        allotment.setAdditionalDetails(Map.of(
                "encryptedEmailId", "spoofed",
                "EmailId", "case-variant@example.com",
                "nested", Map.of("mobile", "9999999999"),
                "note", "keep"));

        doAnswer(inv -> {
            Allotment a = inv.getArgument(1);
            a.setUserUuid("cit-1");
            return null;
        }).when(userIdentityResolutionService).resolveAndAuthorize(eq(req), any(Allotment.class));

        when(encryptionService.encryptBatch(List.of("alice@example.com", "8888888888")))
                .thenReturn(List.of("enc-email", "enc-alt"));
        when(estateRepository.searchAssets(any())).thenReturn(List.of(new Asset()));

        doAnswer(inv -> {
            AllotmentRequest reqArg = inv.getArgument(0);
            assertThat(reqArg.getAllotments().get(0).getEmailId()).isEqualTo("alice@example.com");
            return null;
        }).when(demandService).createDemand(any(AllotmentRequest.class), eq(true));

        AllotmentRequest request = new AllotmentRequest(req, List.of(allotment));
        AllotmentResponse response = estateService.createAllotment(request);

        assertThat(response.getAllotments()).hasSize(1);
        Allotment result = response.getAllotments().get(0);
        assertThat(result.getEmailId()).isEqualTo("alice@example.com");
        assertThat(result.getAlternateMobileNo()).isEqualTo("8888888888");
        ArgumentCaptor<AllotmentRequest> kafkaCaptor = ArgumentCaptor.forClass(AllotmentRequest.class);
        verify(estateRepository).save(eq("save-allotment-details"), kafkaCaptor.capture());
        AllotmentRequest published = kafkaCaptor.getValue();
        assertThat(published.getRequestInfo().getUserInfo().getName()).isNull();
        assertThat(published.getRequestInfo().getUserInfo().getUuid()).isEqualTo("cit-1");
        @SuppressWarnings("unchecked")
        Map<String, Object> publishedDetails = (Map<String, Object>) published.getAllotments().get(0).getAdditionalDetails();
        assertThat(publishedDetails)
                .doesNotContainKeys("encryptedEmailId", "EmailId", "nested")
                .containsEntry("note", "keep");
    }

    @Test
    void createAllotment_multipleAllotments_throwsInvalidRequest() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();
        AllotmentRequest request = new AllotmentRequest(req, List.of(new Allotment(), new Allotment()));

        assertThatThrownBy(() -> estateService.createAllotment(request))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.EstateConstants.INVALID_REQUEST);
    }

    @Test
    void createAllotment_unknownEstateNo_doesNotCreateUser() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setAssetNo("UNKNOWN-EST");
        allotment.setAgreementStartDate(LocalDate.now().plusDays(1));

        when(estateRepository.searchAssets(any())).thenReturn(List.of());

        assertThatThrownBy(() -> estateService.createAllotment(new AllotmentRequest(req, List.of(allotment))))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.EstateConstants.INVALID_REQUEST);

        verify(userIdentityResolutionService, never()).resolveAndAuthorize(any(), any());
    }

    @Test
    void createAllotment_encryptionFailure_doesNotCreateDemandOrUpdateAsset() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setAssetNo("EST-1");
        allotment.setAgreementStartDate(LocalDate.now().plusDays(1));
        allotment.setEmailId("alice@example.com");

        when(estateRepository.searchAssets(any())).thenReturn(List.of(new Asset()));
        when(encryptionService.encryptBatch(any())).thenThrow(new CustomException("ENCRYPTION_ERROR", "enc down"));

        assertThatThrownBy(() -> estateService.createAllotment(new AllotmentRequest(req, List.of(allotment))))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", "ENCRYPTION_ERROR");

        verify(demandService, never()).createDemand(any(), eq(true));
        verify(estateRepository, never()).save(eq("update-asset-details"), any());
    }

    @Test
    void searchAllotments_citizenWithMobileFilter_throwsUnauthorizedSearch() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();
        AllotmentSearchCriteria criteria = new AllotmentSearchCriteria();
        criteria.setMobileNumber("9999999999");

        assertThatThrownBy(() -> estateService.searchAllotments(new AllotmentSearchRequest(req, criteria)))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED_SEARCH);
    }

    @Test
    void searchAllotments_employeeWithOnlyCitizenRole_throwsUnauthorizedSearch() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();

        assertThatThrownBy(() -> estateService.searchAllotments(
                new AllotmentSearchRequest(req, new AllotmentSearchCriteria())))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED_SEARCH);
    }

    @Test
    void detailSearchAllotments_hydratesUsersAndDecryptsAdditionalDetails() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();
        AllotmentSearchCriteria criteria = new AllotmentSearchCriteria();
        criteria.setTenantId("pg.citya");

        Allotment row = new Allotment();
        row.setAllotmentId("AL-1");
        row.setTenantId("pg.citya");
        row.setUserUuid("cit-1");
        row.setEmailId("12345|c-email");
        row.setAlternateMobileNo("12345|c-alt");

        Allotment legacyRow = new Allotment();
        legacyRow.setAllotmentId("AL-LEGACY");
        legacyRow.setTenantId("pg.citya");
        legacyRow.setAlloteeName("Legacy User");
        legacyRow.setMobileNo("7777777777");
        legacyRow.setEmailId("legacy@example.com");
        legacyRow.setAlternateMobileNo("6666666666");

        when(estateRepository.searchAllotments(any())).thenReturn(List.of(row, legacyRow));
        upyog.web.models.User u = new upyog.web.models.User();
        u.setUuid("cit-1");
        u.setName("Alice");
        u.setMobileNumber("9999999999");
        when(userIdentityResolutionService.fetchUsersMap(eq(req), any())).thenReturn(Map.of("cit-1", u));
        when(encryptionService.decryptBatch(List.of("12345|c-email", "12345|c-alt")))
                .thenReturn(List.of("alice@example.com", "8888888888"));

        AllotmentResponse response = estateService.detailSearchAllotments(new AllotmentSearchRequest(req, criteria));

        assertThat(response.getAllotments()).hasSize(2);
        Allotment enriched = response.getAllotments().get(0);
        assertThat(enriched.getAlloteeName()).isEqualTo("Alice");
        assertThat(enriched.getMobileNo()).isEqualTo("9999999999");
        assertThat(enriched.getEmailId()).isEqualTo("alice@example.com");
        assertThat(enriched.getAlternateMobileNo()).isEqualTo("8888888888");
        Allotment legacyResult = response.getAllotments().get(1);
        assertThat(legacyResult.getAlloteeName()).isEqualTo("Legacy User");
        assertThat(legacyResult.getEmailId()).isEqualTo("legacy@example.com");
    }

    @Test
    void detailSearchAllotments_whenEncServiceDown_degradesGracefullyWithout500() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();
        AllotmentSearchCriteria criteria = new AllotmentSearchCriteria();
        criteria.setTenantId("pg.citya");

        Allotment row = new Allotment();
        row.setAllotmentId("AL-1");
        row.setTenantId("pg.citya");
        row.setUserUuid("cit-1");
        row.setEmailId("12345|c-email");

        when(estateRepository.searchAllotments(any())).thenReturn(List.of(row));
        when(userIdentityResolutionService.fetchUsersMap(eq(req), any())).thenReturn(Map.of());
        when(encryptionService.decryptBatch(any())).thenThrow(new CustomException("DECRYPTION_ERROR", "enc down"));

        AllotmentResponse response = estateService.detailSearchAllotments(new AllotmentSearchRequest(req, criteria));

        assertThat(response.getAllotments()).hasSize(1);
        assertThat(response.getAllotments().get(0).getEmailId()).isNull();
    }

    @Test
    void searchAllotments_nonEstateEmployeeRole_throwsUnauthorizedSearch() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("PGR_LME").tenantId("pg.citya").build())).build())
                .build();
        AllotmentSearchCriteria criteria = new AllotmentSearchCriteria();
        criteria.setTenantId("pg.citya");

        assertThatThrownBy(() -> estateService.searchAllotments(new AllotmentSearchRequest(req, criteria)))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED_SEARCH);
    }

    @Test
    void searchAllotments_cityaEmployeeSearchingCityb_throwsUnauthorizedSearch() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();
        AllotmentSearchCriteria criteria = new AllotmentSearchCriteria();
        criteria.setTenantId("pg.cityb");

        assertThatThrownBy(() -> estateService.searchAllotments(new AllotmentSearchRequest(req, criteria)))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED_SEARCH);
    }

    @Test
    void searchAllotments_employeeBlankTenantId_throwsUnauthorizedSearch() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();

        assertThatThrownBy(() -> estateService.searchAllotments(
                new AllotmentSearchRequest(req, new AllotmentSearchCriteria())))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED_SEARCH);
    }

    @Test
    void searchAllotments_alloteeNameFilter_throwsUnauthorizedSearch() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();
        AllotmentSearchCriteria criteria = new AllotmentSearchCriteria();
        criteria.setTenantId("pg.citya");
        criteria.setAlloteeName("Arjun");

        assertThatThrownBy(() -> estateService.searchAllotments(new AllotmentSearchRequest(req, criteria)))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.EstateConstants.INVALID_REQUEST);
    }

    @Test
    void searchAllotments_whenEgovUserDown_degradesGracefullyWithout500() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();
        AllotmentSearchCriteria criteria = new AllotmentSearchCriteria();
        criteria.setTenantId("pg.citya");

        Allotment row = new Allotment();
        row.setAllotmentId("AL-1");
        row.setTenantId("pg.citya");
        row.setUserUuid("cit-1");

        when(estateRepository.searchAllotments(any())).thenReturn(List.of(row));
        when(userIdentityResolutionService.fetchUsersMap(eq(req), any()))
                .thenThrow(new CustomException("EXTERNAL_SERVICE_ERROR", "egov-user down"));

        AllotmentResponse response = estateService.searchAllotments(new AllotmentSearchRequest(req, criteria));

        assertThat(response.getAllotments()).hasSize(1);
        assertThat(response.getAllotments().get(0).getAllotmentId()).isEqualTo("AL-1");
        assertThat(response.getAllotments().get(0).getAlloteeName()).isNull();
    }

    @Test
    void updateAllotment_preservesServerOwnedFieldsAndAudit() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();

        Allotment existing = new Allotment();
        existing.setAllotmentId("AL-1");
        existing.setAllotmentNo("AL-NO-1");
        existing.setTenantId("pg.citya");
        existing.setUserUuid("cit-1");
        existing.setStatus("PENDING_FOR_PAYMENT");
        existing.setAdditionalDetails(Map.of("existingKey", "keep"));
        existing.setAuditDetails(org.egov.common.contract.models.AuditDetails.builder()
                .createdBy("creator-1").createdTime(1000L).build());

        Allotment incoming = new Allotment();
        incoming.setAllotmentId("AL-1");
        incoming.setTenantId("pg.citya");
        incoming.setEmailId("new@example.com");

        when(estateRepository.searchAllotments(any())).thenReturn(List.of(existing));
        when(encryptionService.encryptBatch(List.of("new@example.com"))).thenReturn(List.of("12345|enc-new"));

        org.mockito.Mockito.doAnswer(inv -> {
            AllotmentRequest reqArg = inv.getArgument(1);
            Allotment saved = reqArg.getAllotments().get(0);
            assertThat(saved.getTenantId()).isEqualTo("pg.citya");
            assertThat(saved.getUserUuid()).isEqualTo("cit-1");
            assertThat(saved.getAllotmentNo()).isEqualTo("AL-NO-1");
            assertThat(saved.getStatus()).isEqualTo("PENDING_FOR_PAYMENT");
            assertThat(saved.getEmailId()).isEqualTo("12345|enc-new");
            assertThat(saved.getAdditionalDetails()).isEqualTo(Map.of("existingKey", "keep"));
            assertThat(saved.getAuditDetails().getCreatedBy()).isEqualTo("creator-1");
            assertThat(saved.getAuditDetails().getCreatedTime()).isEqualTo(1000L);
            return null;
        }).when(estateRepository).save(eq("update-allotment-details"), any(AllotmentRequest.class));

        AllotmentResponse response = estateService.updateAllotment(new AllotmentRequest(req, List.of(incoming)));

        verify(estateRepository).save(eq("update-allotment-details"), any(AllotmentRequest.class));
        assertThat(response.getAllotments().get(0).getAllotmentId()).isEqualTo("AL-1");
        assertThat(response.getAllotments().get(0).getEmailId()).isEqualTo("new@example.com");
        verify(userIdentityResolutionService, never()).resolveAndAuthorize(any(), any());
    }

    @Test
    void updateAllotment_whenStoredAdditionalDetailsIsObjectNode_preservesWithoutThrowing() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();

        com.fasterxml.jackson.databind.node.ObjectNode storedNode =
                new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode()
                        .put("note", "keep")
                        .put("encryptedEmailId", "drop");

        Allotment existing = new Allotment();
        existing.setAllotmentId("AL-1");
        existing.setAllotmentNo("AL-NO-1");
        existing.setTenantId("pg.citya");
        existing.setUserUuid("cit-1");
        existing.setStatus("PENDING_FOR_PAYMENT");
        existing.setAdditionalDetails(storedNode);

        Allotment incoming = new Allotment();
        incoming.setAllotmentId("AL-1");
        incoming.setTenantId("pg.citya");

        when(estateRepository.searchAllotments(any())).thenReturn(List.of(existing));

        org.mockito.Mockito.doAnswer(inv -> {
            AllotmentRequest reqArg = inv.getArgument(1);
            assertThat(reqArg.getAllotments().get(0).getAdditionalDetails()).isEqualTo(Map.of("note", "keep"));
            return null;
        }).when(estateRepository).save(eq("update-allotment-details"), any(AllotmentRequest.class));

        AllotmentResponse response = estateService.updateAllotment(new AllotmentRequest(req, List.of(incoming)));

        verify(estateRepository).save(eq("update-allotment-details"), any(AllotmentRequest.class));
        assertThat(response.getAllotments().get(0).getAdditionalDetails()).isEqualTo(Map.of("note", "keep"));
    }

    @Test
    void createAllotment_invalidAdditionalDetails_failsBeforeDemandOrAssetUpdate() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();
        Allotment allotment = new Allotment();
        allotment.setAssetNo("EST-1");
        allotment.setTenantId("pg.citya");
        allotment.setAlloteeName("Arjun Kapoor");
        allotment.setMobileNo("9999999999");
        allotment.setAgreementStartDate(java.time.LocalDate.of(2026, 12, 29));
        allotment.setAgreementEndDate(java.time.LocalDate.of(2027, 9, 12));
        allotment.setAdditionalDetails("not-a-json-object");

        when(estateRepository.searchAssets(any())).thenReturn(List.of(new Asset()));

        assertThatThrownBy(() -> estateService.createAllotment(new AllotmentRequest(req, List.of(allotment))))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("additionalDetails must be a JSON object");

        verify(demandService, never()).createDemand(any(), org.mockito.ArgumentMatchers.anyBoolean());
        verify(estateRepository, never()).save(any(), any());
    }

    @Test
    void updateAllotment_crossTenantEmployee_throwsUnauthorizedUpdate() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.cityb").build())).build())
                .build();

        Allotment incoming = new Allotment();
        incoming.setAllotmentId("AL-1");
        incoming.setTenantId("pg.citya");

        assertThatThrownBy(() -> estateService.updateAllotment(new AllotmentRequest(req, List.of(incoming))))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED_UPDATE);
    }

    @Test
    void updateAllotment_multipleAllotments_throwsInvalidApplication() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();
        AllotmentRequest request = new AllotmentRequest(req, List.of(new Allotment(), new Allotment()));

        assertThatThrownBy(() -> estateService.updateAllotment(request))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.INVALID_APPLICATION);
    }

    @Test
    void updateAllotment_withoutEmail_keepsStoredCiphertext() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();

        Allotment existing = new Allotment();
        existing.setAllotmentId("AL-1");
        existing.setAllotmentNo("AL-NO-1");
        existing.setTenantId("pg.citya");
        existing.setUserUuid("cit-1");
        existing.setEmailId("12345|stored-enc");

        Allotment incoming = new Allotment();
        incoming.setAllotmentNo("AL-NO-1");
        incoming.setTenantId("pg.citya");

        when(estateRepository.searchAllotments(any())).thenReturn(List.of(existing));
        org.mockito.Mockito.doAnswer(inv -> {
            AllotmentRequest reqArg = inv.getArgument(1);
            assertThat(reqArg.getAllotments().get(0).getEmailId()).isEqualTo("12345|stored-enc");
            return null;
        }).when(estateRepository).save(eq("update-allotment-details"), any(AllotmentRequest.class));

        estateService.updateAllotment(new AllotmentRequest(req, List.of(incoming)));

        verify(estateRepository).save(eq("update-allotment-details"), any(AllotmentRequest.class));
        verify(encryptionService, never()).encryptBatch(any());
    }
}
