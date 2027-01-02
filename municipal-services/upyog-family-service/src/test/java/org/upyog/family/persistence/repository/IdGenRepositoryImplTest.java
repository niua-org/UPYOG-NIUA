package org.upyog.family.persistence.repository;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.upyog.family.config.FamilyConfiguration;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

@ExtendWith(MockitoExtension.class)
class IdGenRepositoryImplTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private FamilyConfiguration configuration;

    private IdGenRepositoryImpl idGenRepository;

    @BeforeEach
    void setUp() {
        idGenRepository = new IdGenRepositoryImpl(serviceRequestRepository, configuration);
    }

    @Test
    @DisplayName("generateFamilyId: Successfully generates single family ID via IDGen")
    void testGenerateFamilyId_Success() {
        when(configuration.getIdGenHost()).thenReturn("http://localhost:8086");
        when(configuration.getIdGenPath()).thenReturn("/egov-idgen/id/_generate");
        when(configuration.getIdGenFamilyIdName()).thenReturn("family.id");

        Map<String, Object> mockResponse = new HashMap<>();
        Map<String, Object> idRes = new HashMap<>();
        idRes.put("id", "FAM-2026-000001");
        mockResponse.put("idResponses", Collections.singletonList(idRes));

        when(serviceRequestRepository.fetchResult(eq("http://localhost:8086/egov-idgen/id/_generate"), any(HttpEntity.class)))
                .thenReturn(mockResponse);

        String familyId = idGenRepository.generateFamilyId(new RequestInfo(), "pg.citya");

        assertEquals("FAM-2026-000001", familyId);

        ArgumentCaptor<HttpEntity> captor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(serviceRequestRepository).fetchResult(anyString(), captor.capture());
        Map<String, Object> body = (Map<String, Object>) captor.getValue().getBody();
        List<Map<String, Object>> requests = (List<Map<String, Object>>) body.get("idRequests");
        assertEquals(1, requests.size());
        assertEquals("family.id", requests.get(0).get("idName"));
        assertEquals("pg", requests.get(0).get("tenantId"));
        assertNull(requests.get(0).get("format"));
    }

    @Test
    @DisplayName("generateMemberIds: Successfully generates multiple member IDs in bulk via IDGen")
    void testGenerateMemberIds_Success() {
        when(configuration.getIdGenHost()).thenReturn("http://localhost:8086");
        when(configuration.getIdGenPath()).thenReturn("/egov-idgen/id/_generate");
        when(configuration.getIdGenMemberIdName()).thenReturn("family.member.id");

        Map<String, Object> mockResponse = new HashMap<>();
        Map<String, Object> idRes1 = new HashMap<>();
        idRes1.put("id", "MEM-2026-000001");
        Map<String, Object> idRes2 = new HashMap<>();
        idRes2.put("id", "MEM-2026-000002");
        mockResponse.put("idResponses", Arrays.asList(idRes1, idRes2));

        when(serviceRequestRepository.fetchResult(eq("http://localhost:8086/egov-idgen/id/_generate"), any(HttpEntity.class)))
                .thenReturn(mockResponse);

        List<String> memberIds = idGenRepository.generateMemberIds(new RequestInfo(), "pg.citya", 2);

        assertEquals(2, memberIds.size());
        assertEquals("MEM-2026-000001", memberIds.get(0));
        assertEquals("MEM-2026-000002", memberIds.get(1));
    }

    @Test
    @DisplayName("generateFamilyId: Throws CustomException when host is missing")
    void testGenerateFamilyId_MissingHost_ThrowsCustomException() {
        when(configuration.getIdGenFamilyIdName()).thenReturn("family.id");
        when(configuration.getIdGenHost()).thenReturn("");

        RequestInfo requestInfo = new RequestInfo();
        CustomExceptionTestSupport.assertThrows( () -> idGenRepository.generateFamilyId(requestInfo, "pg.citya"));
    }

    @Test
    @DisplayName("generateMemberIds: Throws CustomException when member id name is missing")
    void testGenerateMemberIds_MissingMemberIdName_ThrowsCustomException() {
        when(configuration.getIdGenMemberIdName()).thenReturn(null);

        RequestInfo requestInfo = new RequestInfo();
        CustomExceptionTestSupport.assertThrows( () -> idGenRepository.generateMemberIds(requestInfo, "pg.citya", 2));
    }

    @Test
    @DisplayName("generateApplicationNo: Successfully generates single application number via IDGen")
    void testGenerateApplicationNo_Success() {
        when(configuration.getIdGenHost()).thenReturn("http://localhost:8086");
        when(configuration.getIdGenPath()).thenReturn("/egov-idgen/id/_generate");
        when(configuration.getIdGenApplicationNum()).thenReturn("family.application.num");

        Map<String, Object> mockResponse = new HashMap<>();
        Map<String, Object> idRes = new HashMap<>();
        idRes.put("id", "APP-2026-000001");
        mockResponse.put("idResponses", Collections.singletonList(idRes));

        when(serviceRequestRepository.fetchResult(eq("http://localhost:8086/egov-idgen/id/_generate"), any(HttpEntity.class)))
                .thenReturn(mockResponse);

        String appNo = idGenRepository.generateApplicationNo(new RequestInfo(), "pg.citya");

        assertEquals("APP-2026-000001", appNo);
    }

    @Test
    @DisplayName("generateApplicationNo: Throws CustomException when application num name is missing")
    void testGenerateApplicationNo_MissingApplicationNum_ThrowsCustomException() {
        when(configuration.getIdGenApplicationNum()).thenReturn(null);

        RequestInfo requestInfo = new RequestInfo();
        CustomException ex = CustomExceptionTestSupport.assertThrows( () ->
                idGenRepository.generateApplicationNo(requestInfo, "pg.citya"));
        assertEquals(org.upyog.family.util.FamilyConstants.ERROR_INVALID_REQUEST, ex.getCode());
        assertEquals(org.upyog.family.util.FamilyConstants.MSG_IDGEN_APPLICATION_NUM_NOT_CONFIGURED, ex.getMessage());
    }

    @Test
    @DisplayName("generateRuralPropertyId: Successfully generates single rural property ID via IDGen")
    void testGenerateRuralPropertyId_Success() {
        when(configuration.getIdGenHost()).thenReturn("http://localhost:8086");
        when(configuration.getIdGenPath()).thenReturn("/egov-idgen/id/_generate");
        when(configuration.getIdGenRuralPropertyIdName()).thenReturn("rural.property.id");

        Map<String, Object> mockResponse = new HashMap<>();
        Map<String, Object> idRes = new HashMap<>();
        idRes.put("id", "RP-2026-000001");
        mockResponse.put("idResponses", Collections.singletonList(idRes));

        when(serviceRequestRepository.fetchResult(eq("http://localhost:8086/egov-idgen/id/_generate"), any(HttpEntity.class)))
                .thenReturn(mockResponse);

        String ruralId = idGenRepository.generateRuralPropertyId(new RequestInfo(), "pg.citya");

        assertEquals("RP-2026-000001", ruralId);
    }

    @Test
    @DisplayName("generateRuralPropertyId: Throws CustomException when rural property ID name is missing")
    void testGenerateRuralPropertyId_MissingConfig_ThrowsCustomException() {
        when(configuration.getIdGenRuralPropertyIdName()).thenReturn(null);

        RequestInfo requestInfo = new RequestInfo();
        CustomExceptionTestSupport.assertThrows( () ->
                idGenRepository.generateRuralPropertyId(requestInfo, "pg.citya"));
    }

    @Test
    @DisplayName("getIdList: Throws CustomException when IDGen service returns empty response")
    void testGetIdList_EmptyResponse_ThrowsCustomException() {
        when(configuration.getIdGenHost()).thenReturn("http://localhost:8086");
        when(configuration.getIdGenPath()).thenReturn("/egov-idgen/id/_generate");

        when(serviceRequestRepository.fetchResult(anyString(), any(HttpEntity.class)))
                .thenReturn(Collections.emptyMap());

        RequestInfo requestInfo = new RequestInfo();
        CustomExceptionTestSupport.assertThrows( () ->
                idGenRepository.getIdList(requestInfo, "pg.citya", "family.id", null, 1));
    }
}
