package org.upyog.family.domain.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.StateFamilySyncRepository;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.ResponseInfoFactory;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.upyog.family.web.contract.state.StateFamily;
import org.upyog.family.web.contract.state.StateFamilyJitProvisionRequest;
import org.upyog.family.web.contract.state.StateFamilyMember;
import org.upyog.family.web.contract.state.StateFamilySyncRequest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StateFamilySyncServiceImplBranchCoverageTest {

    @Mock
    private StateFamilySyncRepository stateFamilySyncRepository;
    @Mock
    private FamilyRepository familyRepository;
    @Mock
    private ResponseInfoFactory responseInfoFactory;

    private StateFamilySyncServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new StateFamilySyncServiceImpl(
                stateFamilySyncRepository, familyRepository, responseInfoFactory, new ObjectMapper());
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(org.egov.common.contract.response.ResponseInfo.builder().build());
    }

    @Test
    void syncStateFamily_validatesAndStagesWithGeneratedMemberIds() {
        StateFamilyMember m1 = StateFamilyMember.builder().name("A").mobileNumber("9876543210").aadhaarNumber("234567890124").build();
        StateFamily stateFamily = StateFamily.builder()
                .stateFamilyId("HR-1")
                .tenantId("pg.citya")
                .members(List.of(m1))
                .build();
        StateFamilySyncRequest request = StateFamilySyncRequest.builder()
                .requestInfo(new RequestInfo())
                .stateFamily(stateFamily)
                .build();

        var response = service.syncStateFamily(request);
        assertNotNull(response.getReferenceId());
        assertNotNull(m1.getMemberId());
        verify(stateFamilySyncRepository).save(anyString(), any(StateFamily.class));
    }

    @Test
    void syncStateFamily_rejectsInvalidPayload() {
        CustomExceptionTestSupport.assertThrows( () -> service.syncStateFamily(null));
        StateFamilySyncRequest incompleteRequest = StateFamilySyncRequest.builder()
                .stateFamily(StateFamily.builder().build()).build();
        CustomExceptionTestSupport.assertThrows( () -> service.syncStateFamily(incompleteRequest));
    }

    @Test
    void getStateFamily_findsByReferenceOrStateId() {
        StateFamily staged = StateFamily.builder().stateFamilyId("HR-1").tenantId("pg").members(List.of()).build();
        when(stateFamilySyncRepository.findByReferenceId("REF-1")).thenReturn(staged);
        assertNotNull(service.getStateFamily("REF-1", null, new RequestInfo()));

        when(stateFamilySyncRepository.findByReferenceId("missing")).thenReturn(null);
        when(stateFamilySyncRepository.findByStateFamilyId("HR-1")).thenReturn(staged);
        assertNotNull(service.getStateFamily("missing", "HR-1", new RequestInfo()));

        when(stateFamilySyncRepository.findByStateFamilyId("nope")).thenReturn(null);
        RequestInfo requestInfo = new RequestInfo();
        CustomExceptionTestSupport.assertThrows( () -> service.getStateFamily(null, "nope", requestInfo));
    }

    @Test
    void helperMethods_extractAndConvertAdditionalDetails() {
        Map<String, Object> map = Map.of("memberId", "MEM-2", "aadhaarNumber", "234567890124");
        assertEquals("MEM-2", ReflectionTestUtils.invokeMethod(service,
                "extractFieldFromAdditionalDetails", map, "memberId"));
        ObjectNode node = new ObjectMapper().createObjectNode().put("mobileNumber", "9876543211");
        assertEquals("9876543211", ReflectionTestUtils.invokeMethod(service,
                "extractFieldFromAdditionalDetails", node, "mobileNumber"));
        assertNull(ReflectionTestUtils.invokeMethod(service,
                "extractFieldFromAdditionalDetails", null, "x"));

        @SuppressWarnings("unchecked")
        Map<String, Object> converted = ReflectionTestUtils.invokeMethod(service, "getOrConvertToMap", map);
        assertEquals("MEM-2", converted.get("memberId"));
        @SuppressWarnings("unchecked")
        Map<String, Object> fromNode = ReflectionTestUtils.invokeMethod(service, "getOrConvertToMap", node);
        assertEquals("9876543211", fromNode.get("mobileNumber"));
    }

    @Test
    void jitProvision_matchesPlaceholderByAadhaar() {
        String stateFamilyId = "HR-AADHAAR";
        String tenantId = "pg.citya";
        Map<String, Object> details = new HashMap<>();
        details.put("memberId", "MEM-A");
        details.put("maskedAadhaar", "XXXXXXXX0124");

        Family existing = Family.builder()
                .familyId(stateFamilyId)
                .tenantId(tenantId)
                .members(List.of(FamilyMember.builder()
                        .id("row-a")
                        .userUuid(FamilyConstants.PREFIX_EXT + "1")
                        .active(true)
                        .additionalDetails(details)
                        .build()))
                .auditDetails(AuditDetails.builder().createdTime(1L).build())
                .build();
        when(familyRepository.search(any(FamilySearchCriteria.class))).thenReturn(List.of(existing));
        when(familyRepository.update(any(Family.class))).thenAnswer(inv -> inv.getArgument(0));

        StateFamilyJitProvisionRequest request = StateFamilyJitProvisionRequest.builder()
                .stateFamilyId(stateFamilyId)
                .tenantId(tenantId)
                .userUuid("user-new")
                .aadhaarNumber("234567890124")
                .build();

        Family result = service.jitProvisionFamilyAndMember(request);
        assertEquals("user-new", result.getMembers().get(0).getUserUuid());
        assertEquals(MemberStatus.ACTIVE, result.getMembers().get(0).getStatus());
        verify(familyRepository).update(any(Family.class));
        verify(familyRepository, never()).save(any());
    }
}