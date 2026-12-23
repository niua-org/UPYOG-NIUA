package org.upyog.family.domain.service.asset;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.asset.UserIncome;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.persistence.repository.UserIncomeRepository;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.asset.IncomeRequest;
import org.upyog.family.web.contract.asset.IncomeSearchCriteria;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IncomeServiceImplBranchCoverageTest {

    @Mock private UserIncomeRepository incomeRepository;
    @Mock private FamilyMasterDataService masterDataService;
    @Mock private UserClient userClient;

    private AssetAuthorizationService authService;
    private IncomeServiceImpl service;
    private RequestInfo requestInfo;
    private FamilyConfiguration configuration;

    @BeforeEach
    void setUp() {
        configuration = FamilyConfiguration.builder()
                .assetPrivilegedRoles("EMPLOYEE")
                .stateLevelTenantId("pg")
                .incomeIdentifierTypeCacheTtlMillis(60_000L)
                .mdmsIncomeIdentifierTypeEnabled(false)
                .allowedIncomeIdentifierTypes("PAN,GSTIN")
                .build();
        authService = new AssetAuthorizationService(userClient, null, configuration, null);
        service = new IncomeServiceImpl(incomeRepository, authService, configuration, null, masterDataService);
        requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        lenient().doNothing().when(incomeRepository).saveIncome(any());
        lenient().when(userClient.searchUsersByUuids(any(), any()))
                .thenReturn(Collections.singletonMap("citizen-1",
                        CitizenProfile.builder().uuid("citizen-1").build()));
    }

    @Test
    void getAllowedIdentifierTypes_propertiesFallbackAndCache() {
        Set<String> types = service.getAllowedIdentifierTypes(requestInfo, "pg.citya");
        assertTrue(types.contains("PAN"));
        Set<String> cached = service.getAllowedIdentifierTypes(requestInfo, "pg.citya");
        assertEquals(types.size(), cached.size());
    }

    @Test
    void createIncome_unemployedAndNoPanSkipsMandatoryFields() {
        UserIncome inc = UserIncome.builder()
                .tenantId("pg.citya")
                .sourceOfIncome(AssetConstants.SOURCE_UNEMPLOYED)
                .hasPanCard(false)
                .build();
        IncomeRequest req = IncomeRequest.builder().requestInfo(requestInfo).income(inc).build();
        UserIncome saved = service.createIncome(req);
        assertNotNull(saved.getId());
        assertEquals("citizen-1", saved.getUserUuid());
    }

    @Test
    void createIncome_invalidIdentifierType() {
        UserIncome inc = UserIncome.builder()
                .tenantId("pg.citya")
                .userUuid("citizen-1")
                .sourceOfIncome("SALARIED")
                .annualIncome(new BigDecimal("1000"))
                .identifierType("INVALID")
                .hasPanCard(true)
                .build();
        IncomeRequest req = IncomeRequest.builder().requestInfo(requestInfo).income(inc).build();
        assertThrows(CustomException.class, () -> service.createIncome(req));
    }

    @Test
    void searchIncome_scopedCitizenSearch() {
        IncomeSearchCriteria criteria = IncomeSearchCriteria.builder()
                .tenantId("pg.citya")
                .sourceOfIncome("SALARIED")
                .build();
        when(incomeRepository.searchIncome(any())).thenReturn(List.of());
        assertDoesNotThrow(() -> service.searchIncome(criteria, requestInfo));
    }

    @Test
    void deactivateIncome_userMismatchThrows() {
        when(incomeRepository.findIncomeById("inc-1")).thenReturn(UserIncome.builder()
                .id("inc-1").userUuid("owner").tenantId("pg.citya").build());
        assertThrows(CustomException.class, () -> service.deactivateIncome("inc-1", "other", requestInfo));
    }

    @Test
    void getStateLevelTenant_viaReflection() {
        assertEquals("pg", ReflectionTestUtils.invokeMethod(service, "getStateLevelTenant", "pg.citya"));
        assertThrows(CustomException.class, () -> ReflectionTestUtils.invokeMethod(service, "getStateLevelTenant", " "));
    }

    @Test
    void validateSourceOfIncomeIfPresent_callsMasterWhenNotUnemployed() {
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(service, "validateSourceOfIncomeIfPresent",
                requestInfo, "pg.citya", AssetConstants.SOURCE_UNEMPLOYED));
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(service, "validateSourceOfIncomeIfPresent",
                requestInfo, "pg.citya", "SALARIED"));
    }

    @Test
    void searchIncome_nullCriteriaThrows() {
        assertThrows(CustomException.class, () -> service.searchIncome(null, requestInfo));
    }
}