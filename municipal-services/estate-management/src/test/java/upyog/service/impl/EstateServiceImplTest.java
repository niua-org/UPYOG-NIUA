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
        estateService = new EstateServiceImpl(
                enrichmentService, estateRepository, userIdentityResolutionService,
                encryptionService, estateConfiguration, assetService, demandService, new ObjectMapper());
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
        allotment.setAdditionalDetails(Map.of("encryptedEmailId", "spoofed", "note", "keep"));

        doAnswer(inv -> {
            Allotment a = inv.getArgument(1);
            a.setUserUuid("cit-1");
            return null;
        }).when(userIdentityResolutionService).resolveAndAuthorize(eq(req), any(Allotment.class));

        when(encryptionService.encrypt("alice@example.com")).thenReturn("enc-email");
        when(encryptionService.encrypt("8888888888")).thenReturn("enc-alt");
        when(estateRepository.searchAssets(any())).thenReturn(List.of(new Asset()));

        AllotmentRequest request = new AllotmentRequest(req, List.of(allotment));
        AllotmentResponse response = estateService.createAllotment(request);

        assertThat(response.getAllotments()).hasSize(1);
        Allotment result = response.getAllotments().get(0);
        assertThat(result.getEmailId()).isEqualTo("alice@example.com");
        assertThat(result.getAlternateMobileNo()).isEqualTo("8888888888");
        verify(estateRepository).save(eq("save-allotment-details"), any(AllotmentRequest.class));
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
                        .roles(List.of(Role.builder().code("EST_CEMP").build())).build())
                .build();
        AllotmentSearchCriteria criteria = new AllotmentSearchCriteria();
        criteria.setTenantId("pg.citya");

        Allotment row = new Allotment();
        row.setAllotmentId("AL-1");
        row.setTenantId("pg.citya");
        row.setUserUuid("cit-1");
        row.setEmailId("c-email");
        row.setAlternateMobileNo("c-alt");

        when(estateRepository.searchAllotments(any())).thenReturn(List.of(row));
        upyog.web.models.User u = new upyog.web.models.User();
        u.setUuid("cit-1");
        u.setName("Alice");
        u.setMobileNumber("9999999999");
        when(userIdentityResolutionService.fetchUsersMap(eq(req), any())).thenReturn(Map.of("cit-1", u));
        when(encryptionService.decryptBatch(List.of("c-email", "c-alt")))
                .thenReturn(List.of("alice@example.com", "8888888888"));

        AllotmentResponse response = estateService.detailSearchAllotments(new AllotmentSearchRequest(req, criteria));

        assertThat(response.getAllotments()).hasSize(1);
        Allotment enriched = response.getAllotments().get(0);
        assertThat(enriched.getAlloteeName()).isEqualTo("Alice");
        assertThat(enriched.getMobileNo()).isEqualTo("9999999999");
        assertThat(enriched.getEmailId()).isEqualTo("alice@example.com");
        assertThat(enriched.getAlternateMobileNo()).isEqualTo("8888888888");
    }

    @Test
    void updateAllotment_preservesServerOwnedFields() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").build())).build())
                .build();

        Allotment existing = new Allotment();
        existing.setAllotmentId("AL-1");
        existing.setAllotmentNo("AL-NO-1");
        existing.setTenantId("pg.citya");
        existing.setUserUuid("cit-1");

        Allotment incoming = new Allotment();
        incoming.setAllotmentNo("AL-NO-1");
        incoming.setTenantId("pg.cityb");
        incoming.setUserUuid("spoofed-uuid");

        when(estateRepository.searchAllotments(any())).thenReturn(List.of(existing));

        AllotmentResponse response = estateService.updateAllotment(new AllotmentRequest(req, List.of(incoming)));

        ArgumentCaptor<AllotmentRequest> captor = ArgumentCaptor.forClass(AllotmentRequest.class);
        verify(estateRepository).save(eq("update-allotment-details"), captor.capture());
        Allotment saved = captor.getValue().getAllotments().get(0);
        assertThat(saved.getTenantId()).isEqualTo("pg.citya");
        assertThat(saved.getUserUuid()).isEqualTo("cit-1");
        assertThat(response.getAllotments().get(0).getAllotmentId()).isEqualTo("AL-1");
        verify(userIdentityResolutionService, never()).resolveAndAuthorize(any(), any());
    }
}
