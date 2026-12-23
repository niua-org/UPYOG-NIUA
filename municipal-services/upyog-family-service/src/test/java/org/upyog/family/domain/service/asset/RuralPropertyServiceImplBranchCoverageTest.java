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
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.asset.RuralPropertyDetail;
import org.upyog.family.domain.model.asset.UserProperty;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.persistence.repository.UserPropertyRepository;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.asset.RuralPropertyRequest;
import org.upyog.family.web.contract.asset.RuralPropertySearchCriteria;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RuralPropertyServiceImplBranchCoverageTest {

    @Mock private UserPropertyRepository propertyRepository;
    @Mock private IdGenRepository idGenRepository;
    @Mock private UserClient userClient;

    private RuralPropertyServiceImpl service;
    private AssetAuthorizationService authService;
    private RequestInfo requestInfo;

    @BeforeEach
    void setUp() {
        FamilyConfiguration cfg = FamilyConfiguration.builder()
                .assetPrivilegedRoles("EMPLOYEE")
                .stateLevelTenantId("pg")
                .build();
        authService = new AssetAuthorizationService(userClient, null, cfg, null);
        lenient().when(userClient.searchUsersByUuids(any(), any()))
                .thenReturn(Collections.singletonMap("citizen-1",
                        CitizenProfile.builder().uuid("citizen-1").build()));
        service = new RuralPropertyServiceImpl(propertyRepository, idGenRepository, authService);
        requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        lenient().doNothing().when(propertyRepository).saveProperty(any());
        when(idGenRepository.generateRuralPropertyId(any(), anyString())).thenReturn("PG-RP-001");
    }

    @Test
    void createRuralProperty_dedupBySurveyAndClearsClientId() {
        RuralPropertyDetail rural = RuralPropertyDetail.builder()
                .gramPanchayat("GP")
                .villageName("Village")
                .surveyNumber("S-1")
                .build();
        UserProperty prop = UserProperty.builder()
                .id("client-supplied")
                .tenantId("pg.citya")
                .ruralPropertyDetail(rural)
                .build();
        RuralPropertyRequest req = RuralPropertyRequest.builder().requestInfo(requestInfo).property(prop).build();
        when(propertyRepository.findRuralPropertyId(eq("citizen-1"), eq("S-1"))).thenReturn("existing-rec");

        UserProperty result = service.createRuralProperty(req);
        assertEquals("existing-rec", result.getId());
        assertEquals(AssetConstants.LOCALITY_TYPE_RURAL, result.getLocalityType());
        verify(propertyRepository).saveProperty(any());
    }

    @Test
    void generateRuralPropertyId_throwsWhenIdGenMissing() {
        RuralPropertyServiceImpl noIdGen = new RuralPropertyServiceImpl(propertyRepository, authService);
        assertThrows(CustomException.class, () -> noIdGen.generateRuralPropertyId(requestInfo, "pg.citya"));
    }

    @Test
    void updateRuralProperty_createsMissingRuralDetailAndDocument() {
        UserProperty existing = UserProperty.builder()
                .id("p1")
                .userUuid("citizen-1")
                .tenantId("pg.citya")
                .build();
        when(propertyRepository.findRuralPropertyById("p1")).thenReturn(existing);

        RuralPropertyDetail incomingRural = RuralPropertyDetail.builder()
                .gramPanchayat("GP2")
                .villageName("V2")
                .surveyNumber("SN2")
                .build();
        UserProperty incoming = UserProperty.builder()
                .ownershipType("JOINT")
                .document(UserDocument.builder().filestoreId("fs-1").build())
                .ruralPropertyDetail(incomingRural)
                .build();
        RuralPropertyRequest req = RuralPropertyRequest.builder()
                .requestInfo(requestInfo)
                .propertyId("p1")
                .property(incoming)
                .build();

        UserProperty updated = service.updateRuralProperty(req);
        assertNotNull(updated.getRuralPropertyDetail());
        assertEquals("GP2", updated.getRuralPropertyDetail().getGramPanchayat());
    }

    @Test
    void searchRuralProperties_scopedCitizenSearch() {
        RuralPropertySearchCriteria scoped = RuralPropertySearchCriteria.builder().surveyNumber("S1").build();
        when(propertyRepository.searchRuralProperties(any())).thenReturn(Collections.emptyList());
        assertDoesNotThrow(() -> service.searchRuralProperties(scoped, requestInfo));
    }

    @Test
    void deactivateRuralProperty_notFoundOnStatusUpdate() {
        UserProperty existing = UserProperty.builder().id("p1").userUuid("citizen-1").tenantId("pg.citya").build();
        when(propertyRepository.findRuralPropertyById("p1")).thenReturn(existing);
        when(propertyRepository.updatePropertyStatus(anyString(), anyString(), anyString(), anyString())).thenReturn(false);
        assertThrows(CustomException.class, () -> service.deactivateRuralProperty("p1", "citizen-1", requestInfo));
    }
}