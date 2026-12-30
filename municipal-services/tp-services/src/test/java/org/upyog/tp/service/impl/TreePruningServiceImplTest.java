package org.upyog.tp.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import digit.models.coremodels.Bill;
import digit.models.coremodels.Payment;
import digit.models.coremodels.PaymentDetail;
import digit.models.coremodels.PaymentRequest;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.ServiceRequestRepository;
import org.upyog.tp.repository.TreePruningRepository;
import org.upyog.tp.service.DemandService;
import org.upyog.tp.service.EnrichmentService;
import org.upyog.tp.service.TpEncryptionService;
import org.upyog.tp.service.UserAddressMapper;
import org.upyog.tp.service.UserIdentityResolutionService;
import org.upyog.tp.service.WorkflowService;
import digit.models.coremodels.user.AddressV2;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.AuditDetails;
import org.upyog.tp.web.models.Demand;
import org.upyog.tp.web.models.Workflow;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.treePruning.TreePruningBookingSearchCriteria;
import digit.models.coremodels.user.AddressV2;
import org.upyog.tp.web.models.workflow.State;

import java.math.BigDecimal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for {@link TreePruningServiceImpl}.
 */
class TreePruningServiceImplTest {

    @Test
    void createNewTreePruningBookingRequest_authorizesBeforeEnrichmentAndWorkflow() {
        List<String> callOrder = new ArrayList<>();
        TreePruningConfiguration config = new TreePruningConfiguration();

        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public void resolveAndAuthorize(RequestInfo requestInfo, TreePruningBookingDetail detail) {
                callOrder.add("resolveAndAuthorize");
            }

            @Override
            public AddressV2 fetchAddressById(RequestInfo requestInfo, String userUuid, Long addressId, String tenantId) {
                callOrder.add("fetchAddressById");
                return AddressV2.builder().locality("LOC1").build();
            }
        };

        EnrichmentService enrichmentService = new EnrichmentService(config, null, null) {
            @Override
            public void enrichCreateTreePruningRequest(TreePruningBookingRequest treePruningRequest) {
                callOrder.add("enrichCreateTreePruningRequest");
            }
        };

        WorkflowService workflowService = new WorkflowService(config, null, new ObjectMapper()) {
            @Override
            public State updateWorkflowStatus(PaymentRequest paymentRequest, TreePruningBookingRequest treePruningRequest) {
                callOrder.add("updateWorkflowStatus");
                return new State();
            }
        };

        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
                callOrder.add("saveTreePruningBooking");
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Collections.emptyList();
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };

        TreePruningServiceImpl service = new TreePruningServiceImpl(
                enrichmentService, repository, workflowService, null, resolutionService, null);

        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("citizen-1")
                        .type("CITIZEN")
                        .roles(Collections.singletonList(Role.builder().code("CITIZEN").name("Citizen").build()))
                        .build())
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .applicantUuid("citizen-1")
                .addressDetailId("101")
                .bookingStatus("BOOKING_CREATED")
                .build();
        TreePruningBookingRequest request = TreePruningBookingRequest.builder()
                .requestInfo(requestInfo)
                .treePruningBookingDetail(detail)
                .build();

        TreePruningBookingDetail result = service.createNewTreePruningBookingRequest(request);

        assertEquals(Arrays.asList(
                "resolveAndAuthorize",
                "enrichCreateTreePruningRequest",
                "updateWorkflowStatus",
                "fetchAddressById",
                "saveTreePruningBooking"), callOrder);
        assertEquals("LOC1", result.getLocalityCode());
        assertEquals("citizen-1", result.getApplicantUuid());
        assertEquals("101", result.getAddressDetailId());
    }

    @Test
    void createNewTreePruningBookingRequest_unauthorizedCaller_stopsBeforeEnrichmentAndWorkflow() {
        List<String> callOrder = new ArrayList<>();
        TreePruningConfiguration config = new TreePruningConfiguration();

        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper());

        EnrichmentService enrichmentService = new EnrichmentService(config, null, null) {
            @Override
            public void enrichCreateTreePruningRequest(TreePruningBookingRequest treePruningRequest) {
                callOrder.add("enrichCreateTreePruningRequest");
            }
        };

        WorkflowService workflowService = new WorkflowService(config, null, new ObjectMapper()) {
            @Override
            public State updateWorkflowStatus(PaymentRequest paymentRequest, TreePruningBookingRequest treePruningRequest) {
                callOrder.add("updateWorkflowStatus");
                return new State();
            }
        };

        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
                callOrder.add("saveTreePruningBooking");
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Collections.emptyList();
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };

        TreePruningServiceImpl service = new TreePruningServiceImpl(
                enrichmentService, repository, workflowService, null, resolutionService, null);

        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-a").type("CITIZEN").build())
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .applicantUuid("citizen-b")
                .address(AddressV2.builder().locality("LOC1").build())
                .build();
        TreePruningBookingRequest request = TreePruningBookingRequest.builder()
                .requestInfo(requestInfo)
                .treePruningBookingDetail(detail)
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.createNewTreePruningBookingRequest(request));
        assertEquals("UNAUTHORIZED_USER_UUID", ex.getCode());
        assertEquals(Collections.emptyList(), callOrder);
    }

    @Test
    void searchDetailSearchAndCount_missingUserInfo_throwsUnauthorized() {
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, null, null, null, null, null);
        TreePruningBookingSearchCriteria criteria = TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya")
                .build();

        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.getTreePruningBookingDetails(null, criteria)).getCode());
        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.getTreePruningBookingDetailSearch(RequestInfo.builder().build(), criteria)).getCode());
        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.getApplicationsCount(criteria, RequestInfo.builder().build())).getCode());
    }

    @Test
    void searchDetailSearchAndCount_invalidTypeOrEmployeeWithoutEmployeeRole_throwsUnauthorizedSearch() {
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, null, null, null, null, null);
        TreePruningBookingSearchCriteria criteria = TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya")
                .build();

        RequestInfo blankType = RequestInfo.builder()
                .userInfo(User.builder().uuid("u-1").type("").build())
                .build();
        assertEquals("UNAUTHORIZED_SEARCH", assertThrows(CustomException.class,
                () -> service.getTreePruningBookingDetails(blankType, criteria)).getCode());

        RequestInfo employeeNoRoles = RequestInfo.builder()
                .userInfo(User.builder().uuid("e-1").type("EMPLOYEE").build())
                .build();
        assertEquals("UNAUTHORIZED_SEARCH", assertThrows(CustomException.class,
                () -> service.getTreePruningBookingDetailSearch(employeeNoRoles, criteria)).getCode());

        RequestInfo employeeCitizenRoleOnly = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("e-2")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("CITIZEN").build()))
                        .build())
                .build();
        assertEquals("UNAUTHORIZED_SEARCH", assertThrows(CustomException.class,
                () -> service.getApplicationsCount(criteria, employeeCitizenRoleOnly)).getCode());
    }

    @Test
    void searchAndCount_citizenBlankUuid_throwsInvalidUserUuid() {
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, null, null, null, null, null);
        TreePruningBookingSearchCriteria criteria = TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya")
                .build();
        RequestInfo citizenBlankUuid = RequestInfo.builder()
                .userInfo(User.builder().uuid("  ").type("CITIZEN").build())
                .build();

        assertEquals("INVALID_USER_UUID", assertThrows(CustomException.class,
                () -> service.getTreePruningBookingDetails(citizenBlankUuid, criteria)).getCode());
        assertEquals("INVALID_USER_UUID", assertThrows(CustomException.class,
                () -> service.getApplicationsCount(criteria, citizenBlankUuid)).getCode());
    }

    @Test
    void detailSearch_citizenCaller_isScopedToOwnUuidAndRejectsMobileFilter() {
        AtomicReference<TreePruningBookingSearchCriteria> captured = new AtomicReference<>();
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                captured.set(criteria);
                return Collections.emptyList();
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, null, null, null, null);
        TreePruningBookingSearchCriteria criteria = TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya")
                .userUuids(Collections.singletonList("victim-uuid"))
                .build();
        RequestInfo citizen = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();

        service.getTreePruningBookingDetailSearch(citizen, criteria);
        assertEquals(Collections.singletonList("citizen-1"), captured.get().getUserUuids());

        TreePruningBookingSearchCriteria mobileCriteria = TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya")
                .mobileNumber("9876543210")
                .build();
        assertEquals("UNAUTHORIZED_SEARCH", assertThrows(CustomException.class,
                () -> service.getTreePruningBookingDetailSearch(citizen, mobileCriteria)).getCode());
    }

    @Test
    void searchAndCount_clearsClientSuppliedUserUuids_andScopesCitizenToOwnUuid() {
        AtomicReference<TreePruningBookingSearchCriteria> capturedSearch = new AtomicReference<>();
        AtomicReference<TreePruningBookingSearchCriteria> capturedCount = new AtomicReference<>();
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                capturedSearch.set(criteria);
                return Collections.emptyList();
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                capturedCount.set(criteria);
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, null, null, null, null);

        TreePruningBookingSearchCriteria clientCriteria = TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya")
                .userUuids(Collections.singletonList("victim-uuid"))
                .createdBy(Collections.singletonList("victim-uuid"))
                .build();

        RequestInfo citizen = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        service.getTreePruningBookingDetails(citizen, clientCriteria);
        service.getApplicationsCount(clientCriteria, citizen);
        assertEquals(Collections.singletonList("citizen-1"), capturedSearch.get().getUserUuids());
        assertEquals(Collections.singletonList("citizen-1"), capturedCount.get().getUserUuids());
        assertNull(capturedSearch.get().getCreatedBy());
        assertNull(capturedCount.get().getCreatedBy());

        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("TP_VERIFIER").build()))
                        .build())
                .build();
        service.getTreePruningBookingDetailSearch(employee, clientCriteria);
        service.getApplicationsCount(clientCriteria, employee);
        assertNull(capturedSearch.get().getUserUuids());
        assertNull(capturedCount.get().getUserUuids());
        assertNull(capturedSearch.get().getCreatedBy());
        assertNull(capturedCount.get().getCreatedBy());
    }

    @Test
    void createAndUpdate_stripPlaintextPiiFromKafka_andAllowListAdditionalDetails() {
        AtomicReference<TreePruningBookingRequest> savedKafka = new AtomicReference<>();
        AtomicReference<TreePruningBookingRequest> updatedKafka = new AtomicReference<>();
        TreePruningConfiguration config = new TreePruningConfiguration();

        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public void resolveAndAuthorize(RequestInfo requestInfo, TreePruningBookingDetail detail) {
            }
        };
        EnrichmentService enrichmentService = new EnrichmentService(config, null, null) {
            @Override
            public void enrichCreateTreePruningRequest(TreePruningBookingRequest treePruningRequest) {
                treePruningRequest.getTreePruningBookingDetail().setBookingId("bk-1");
                treePruningRequest.getTreePruningBookingDetail().setBookingNo("TP-1");
            }

            @Override
            public void enrichTreePruningBookingUponUpdate(String bookingStatus, TreePruningBookingRequest treePruningRequest) {
                treePruningRequest.getTreePruningBookingDetail().setBookingStatus(bookingStatus);
            }
        };
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
                savedKafka.set(treePruningRequest);
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Collections.emptyList();
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
                updatedKafka.set(treePruningRequest);
            }
        };
        WorkflowService workflowService = new WorkflowService(config, null, new ObjectMapper()) {
            @Override
            public State updateWorkflowStatus(PaymentRequest paymentRequest, TreePruningBookingRequest treePruningRequest) {
                return new State();
            }
        };
        TpEncryptionService encryptionService = new TpEncryptionService(config, null) {
            @Override
            public String encrypt(String plaintext) {
                return "enc(" + plaintext + ")";
            }
        };

        TreePruningServiceImpl service = new TreePruningServiceImpl(
                enrichmentService, repository, workflowService, null, resolutionService, encryptionService);

        Map<String, Object> injectedAdditional = new LinkedHashMap<>();
        injectedAdditional.put("encryptedEmailId", "forged-cipher");
        injectedAdditional.put("digipin", "123456");

        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .applicantUuid("citizen-1")
                .addressDetailId("101")
                .localityCode("LOC1")
                .bookingStatus("BOOKING_CREATED")
                .mobileNumber("9876543210")
                .applicantDetail(ApplicantDetail.builder()
                        .name("Alice")
                        .mobileNumber("9876543210")
                        .emailId("alice@example.com")
                        .build())
                .address(AddressV2.builder().locality("LOC1").houseNumber("12A").build())
                .additionalDetails(injectedAdditional)
                .build();
        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("TP_CEMP").build()))
                        .build())
                .build();

        TreePruningBookingDetail result = service.createNewTreePruningBookingRequest(
                TreePruningBookingRequest.builder().requestInfo(employee).treePruningBookingDetail(detail).build());

        TreePruningBookingDetail kafkaDetail = savedKafka.get().getTreePruningBookingDetail();
        assertNull(kafkaDetail.getApplicantDetail());
        assertNull(kafkaDetail.getAddress());
        assertNull(kafkaDetail.getMobileNumber());
        @SuppressWarnings("unchecked")
        Map<String, Object> kafkaAdditional = (Map<String, Object>) kafkaDetail.getAdditionalDetails();
        assertEquals("enc(alice@example.com)", kafkaAdditional.get("encryptedEmailId"));
        assertEquals("123456", kafkaAdditional.get("digipin"));
        assertEquals(Collections.singletonMap("digipin", "123456"), result.getAdditionalDetails());

        detail.setAdditionalDetails(Collections.singletonMap("injected", "bad"));
        detail.setWorkflow(Workflow.builder().action("VERIFY").build());
        service.updateTreePruningBooking(
                TreePruningBookingRequest.builder().requestInfo(employee).treePruningBookingDetail(detail).build(),
                null);
        TreePruningBookingDetail updatedDetail = updatedKafka.get().getTreePruningBookingDetail();
        assertNull(updatedDetail.getApplicantDetail());
        assertNull(updatedDetail.getAddress());
        assertNull(updatedDetail.getMobileNumber());
        assertNull(updatedDetail.getAdditionalDetails());
    }

    @Test
    void searchAndDetailSearch_batchEnrichUsersAndExactAddressId() {
        List<TreePruningBookingDetail> repoResults = Arrays.asList(
                TreePruningBookingDetail.builder()
                        .bookingId("bk-1").bookingNo("TP-1").applicantUuid("u-1").addressDetailId("202").tenantId("pg.citya").build(),
                TreePruningBookingDetail.builder()
                        .bookingId("bk-2").bookingNo("TP-2").applicantUuid("u-1").addressDetailId("101").tenantId("pg.citya").build()
        );
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Arrays.asList(
                        TreePruningBookingDetail.builder()
                                .bookingId(repoResults.get(0).getBookingId())
                                .bookingNo(repoResults.get(0).getBookingNo())
                                .applicantUuid("u-1")
                                .addressDetailId("202")
                                .tenantId("pg.citya")
                                .build(),
                        TreePruningBookingDetail.builder()
                                .bookingId(repoResults.get(1).getBookingId())
                                .bookingNo(repoResults.get(1).getBookingNo())
                                .applicantUuid("u-1")
                                .addressDetailId("101")
                                .tenantId("pg.citya")
                                .build());
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 2;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };

        List<String> calls = new ArrayList<>();
        TreePruningConfiguration config = new TreePruningConfiguration();
        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public Map<String, org.upyog.tp.web.models.user.User> fetchUsersMap(
                    RequestInfo requestInfo, Collection<String> uuids) {
                calls.add("fetchUsersMap:" + uuids.size());
                org.upyog.tp.web.models.user.User u = new org.upyog.tp.web.models.user.User();
                u.setUuid("u-1");
                u.setName("Alice");
                u.setMobileNumber("9999999999");
                return Collections.singletonMap("u-1", u);
            }

            @Override
            public Map<Long, AddressV2> fetchAddressV2Map(
                    RequestInfo requestInfo, Collection<TreePruningBookingDetail> bookings) {
                calls.add("fetchAddressV2Map:" + bookings.size());
                Map<Long, AddressV2> map = new LinkedHashMap<>();
                map.put(101L, AddressV2.builder().id(101L).locality("LOC-101").build());
                map.put(202L, AddressV2.builder().id(202L).locality("LOC-202").build());
                return map;
            }
        };

        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, null, null, resolutionService, null);
        RequestInfo citizen = RequestInfo.builder()
                .userInfo(User.builder().uuid("u-1").type("CITIZEN").build())
                .build();
        TreePruningBookingSearchCriteria criteria = TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya")
                .build();

        List<TreePruningBookingDetail> summary = service.getTreePruningBookingDetails(citizen, criteria);
        assertEquals(Arrays.asList("fetchUsersMap:1", "fetchAddressV2Map:2"), calls);
        assertEquals("LOC-202", summary.get(0).getAddress().getLocality());
        assertEquals("LOC-101", summary.get(1).getAddress().getLocality());
        assertEquals("Alice", summary.get(0).getApplicantDetail().getName());

        calls.clear();
        List<TreePruningBookingDetail> detail = service.getTreePruningBookingDetailSearch(citizen, criteria);
        assertEquals(Arrays.asList("fetchUsersMap:1", "fetchAddressV2Map:2"), calls);
        assertEquals("LOC-202", detail.get(0).getAddress().getLocality());
        assertEquals("LOC-101", detail.get(1).getAddress().getLocality());
    }

    @Test
    void detailSearch_decryptsAdditionalDetailsAndStripsCiphertextKeys() throws Exception {
        JsonNode additionalJsonNode = new ObjectMapper().readTree(
                "{\"encryptedEmailId\":\"cipher-email\",\"encryptedAlternateNumber\":\"cipher-alt\"}");

        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Collections.singletonList(TreePruningBookingDetail.builder()
                        .bookingId("bk-1")
                        .bookingNo("TP-1")
                        .applicantUuid("u-1")
                        .addressDetailId("101")
                        .tenantId("pg.citya")
                        .additionalDetails(additionalJsonNode)
                        .build());
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 1;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };
        TreePruningConfiguration config = new TreePruningConfiguration();
        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public Map<String, org.upyog.tp.web.models.user.User> fetchUsersMap(
                    RequestInfo requestInfo, Collection<String> uuids) {
                org.upyog.tp.web.models.user.User u = new org.upyog.tp.web.models.user.User();
                u.setUuid("u-1");
                u.setName("Alice");
                u.setMobileNumber("9999999999");
                return Collections.singletonMap("u-1", u);
            }

            @Override
            public Map<Long, AddressV2> fetchAddressV2Map(
                    RequestInfo requestInfo, Collection<TreePruningBookingDetail> bookings) {
                return Collections.singletonMap(101L, AddressV2.builder()
                        .id(101L).latitude(28.5891).longitude(77.2257).locality("OTH6").build());
            }
        };
        TpEncryptionService encryptionService = new TpEncryptionService(config, null) {
            @Override
            public List<String> decryptBatch(List<String> ciphertexts) {
                assertEquals(Arrays.asList("cipher-email", "cipher-alt"), ciphertexts);
                return Arrays.asList("alice@example.com", "9988776655");
            }
        };

        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, null, null, resolutionService, encryptionService);
        RequestInfo citizen = RequestInfo.builder()
                .userInfo(User.builder().uuid("u-1").type("CITIZEN").build())
                .build();

        List<TreePruningBookingDetail> result = service.getTreePruningBookingDetailSearch(
                citizen, TreePruningBookingSearchCriteria.builder().tenantId("pg.citya").build());

        assertEquals("alice@example.com", result.get(0).getApplicantDetail().getEmailId());
        assertEquals("9988776655", result.get(0).getApplicantDetail().getAlternateNumber());
        assertEquals("9999999999", result.get(0).getMobileNumber());
        assertEquals("OTH6", result.get(0).getLocalityCode());
        assertEquals(BigDecimal.valueOf(28.5891), result.get(0).getLatitude());
        assertEquals(BigDecimal.valueOf(77.2257), result.get(0).getLongitude());
        assertNull(result.get(0).getAdditionalDetails());
    }

    @Test
    void updateTreePruningBooking_unauthorizedCallers_rejectBeforeWorkflowAndDemand() {
        List<String> sideEffects = new ArrayList<>();
        TreePruningConfiguration config = new TreePruningConfiguration();
        WorkflowService workflowService = new WorkflowService(config, null, new ObjectMapper()) {
            @Override
            public State updateWorkflowStatus(PaymentRequest paymentRequest, TreePruningBookingRequest treePruningRequest) {
                sideEffects.add("workflow");
                return new State();
            }
        };
        DemandService demandService = new DemandService(null, null, null) {
            @Override
            public List<Demand> createDemand(TreePruningBookingRequest request) {
                sideEffects.add("demand");
                return Collections.emptyList();
            }
        };
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Collections.emptyList();
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
                sideEffects.add("kafka");
            }
        };
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, workflowService, demandService, null, null);

        Workflow approveWf = Workflow.builder()
                .action("APPROVE")
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .bookingNo("TP-1")
                .workflow(approveWf)
                .build();

        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.updateTreePruningBooking(
                        TreePruningBookingRequest.builder().treePruningBookingDetail(detail).build(), null)).getCode());
        assertEquals("UNAUTHORIZED_UPDATE", assertThrows(CustomException.class,
                () -> service.updateTreePruningBooking(TreePruningBookingRequest.builder()
                        .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("c-1").type("CITIZEN").build()).build())
                        .treePruningBookingDetail(detail).build(), null)).getCode());
        assertEquals("UNAUTHORIZED_UPDATE", assertThrows(CustomException.class,
                () -> service.updateTreePruningBooking(TreePruningBookingRequest.builder()
                        .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("u-1").type("").build()).build())
                        .treePruningBookingDetail(detail).build(), null)).getCode());
        assertEquals("UNAUTHORIZED_UPDATE", assertThrows(CustomException.class,
                () -> service.updateTreePruningBooking(TreePruningBookingRequest.builder()
                        .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("e-1").type("EMPLOYEE").build()).build())
                        .treePruningBookingDetail(detail).build(), null)).getCode());
        assertEquals(Collections.emptyList(), sideEffects);
    }

    @Test
    void createNewTreePruningBookingRequest_nonNumericAddressId_stopsBeforeEnrichmentAndWorkflow() {
        List<String> callOrder = new ArrayList<>();
        TreePruningConfiguration config = new TreePruningConfiguration();
        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper());
        EnrichmentService enrichmentService = new EnrichmentService(config, null, null) {
            @Override
            public void enrichCreateTreePruningRequest(TreePruningBookingRequest treePruningRequest) {
                callOrder.add("enrich");
            }
        };
        WorkflowService workflowService = new WorkflowService(config, null, new ObjectMapper()) {
            @Override
            public State updateWorkflowStatus(PaymentRequest paymentRequest, TreePruningBookingRequest treePruningRequest) {
                callOrder.add("workflow");
                return new State();
            }
        };
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                enrichmentService, null, workflowService, null, resolutionService, null);

        TreePruningBookingRequest request = TreePruningBookingRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build()).build())
                .treePruningBookingDetail(TreePruningBookingDetail.builder()
                        .tenantId("pg.citya")
                        .addressDetailId("abc-not-numeric")
                        .build())
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.createNewTreePruningBookingRequest(request));
        assertEquals("INVALID_ADDRESS_ID", ex.getCode());
        assertEquals(Collections.emptyList(), callOrder);
    }

    @Test
    void detailSearch_employeeWithoutBookingKey_returnsEnrichedAndDecryptedBookings() {
        AtomicReference<TreePruningBookingSearchCriteria> captured = new AtomicReference<>();
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                captured.set(criteria);
                return Collections.singletonList(TreePruningBookingDetail.builder()
                        .bookingId("bk-1")
                        .bookingNo("TP-1")
                        .applicantUuid("citizen-1")
                        .addressDetailId("101")
                        .tenantId("pg.citya")
                        .additionalDetails(Collections.singletonMap("encryptedEmailId", "cipher-email"))
                        .build());
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 1;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };
        TreePruningConfiguration config = new TreePruningConfiguration();
        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public Map<String, org.upyog.tp.web.models.user.User> fetchUsersMap(
                    RequestInfo requestInfo, Collection<String> uuids) {
                org.upyog.tp.web.models.user.User u = new org.upyog.tp.web.models.user.User();
                u.setUuid("citizen-1");
                u.setName("Alice");
                u.setMobileNumber("9999999999");
                return Collections.singletonMap("citizen-1", u);
            }

            @Override
            public Map<Long, AddressV2> fetchAddressV2Map(
                    RequestInfo requestInfo, Collection<TreePruningBookingDetail> bookings) {
                return Collections.singletonMap(101L, AddressV2.builder().id(101L).locality("LOC-1").build());
            }
        };
        TpEncryptionService encryptionService = new TpEncryptionService(config, null) {
            @Override
            public List<String> decryptBatch(List<String> ciphertexts) {
                return Collections.singletonList("alice@example.com");
            }
        };
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, null, null, resolutionService, encryptionService);

        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("TP_VERIFIER").build()))
                        .build())
                .build();
        List<TreePruningBookingDetail> results = service.getTreePruningBookingDetailSearch(
                employee, TreePruningBookingSearchCriteria.builder().tenantId("pg.citya").status("BOOKED").build());

        assertNull(captured.get().getBookingNo());
        assertNull(captured.get().getUserUuids());
        assertEquals(1, results.size());
        assertEquals("alice@example.com", results.get(0).getApplicantDetail().getEmailId());
        assertEquals("LOC-1", results.get(0).getLocalityCode());
    }

    @Test
    void searchAndDetailSearch_legacyBookingWithoutProfileIds_doesNotThrowOrCallBatchLookups() {
        List<String> calls = new ArrayList<>();
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Collections.singletonList(TreePruningBookingDetail.builder()
                        .bookingId("bk-legacy")
                        .bookingNo("TP-LEGACY")
                        .tenantId("pg.citya")
                        .build());
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 1;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };
        TreePruningConfiguration config = new TreePruningConfiguration();
        ServiceRequestRepository failOnHttpRepo = new ServiceRequestRepository(null) {
            @Override
            public Object fetchResult(StringBuilder uri, Object request) {
                calls.add("http:" + uri);
                return null;
            }
        };
        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, failOnHttpRepo, new UserAddressMapper(), new ObjectMapper());
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, null, null, resolutionService, null);
        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("TP_VERIFIER").build()))
                        .build())
                .build();

        List<TreePruningBookingDetail> summary = service.getTreePruningBookingDetails(
                employee, TreePruningBookingSearchCriteria.builder().tenantId("pg.citya").build());
        assertEquals(1, summary.size());
        assertEquals("TP-LEGACY", summary.get(0).getBookingNo());

        List<TreePruningBookingDetail> detail = service.getTreePruningBookingDetailSearch(
                employee, TreePruningBookingSearchCriteria.builder().tenantId("pg.citya").build());
        assertEquals(1, detail.size());
        assertEquals("bk-legacy", detail.get(0).getBookingId());
        assertEquals(Collections.emptyList(), calls);
    }

    @Test
    void updateTreePruningBooking_paymentRequest_updatesFoundBookingAndSkipsMissing() {
        AtomicReference<TreePruningBookingRequest> updatedKafka = new AtomicReference<>();
        AtomicReference<TreePruningBookingDetail> repoBooking = new AtomicReference<>();
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                assertEquals("TP-100", criteria.getBookingNo());
                return repoBooking.get() == null ? Collections.emptyList() : Collections.singletonList(repoBooking.get());
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
                updatedKafka.set(treePruningRequest);
            }
        };
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, null, null, null, null);

        PaymentRequest paymentRequest = new PaymentRequest();
        paymentRequest.setRequestInfo(RequestInfo.builder()
                .userInfo(User.builder().uuid("pay-user").build())
                .build());
        Payment payment = new Payment();
        PaymentDetail paymentDetail = new PaymentDetail();
        Bill bill = new Bill();
        bill.setConsumerCode("TP-100");
        paymentDetail.setBill(bill);
        payment.setPaymentDetails(Collections.singletonList(paymentDetail));
        paymentRequest.setPayment(payment);

        // Missing booking: must not throw or publish update
        service.updateTreePruningBooking(paymentRequest, "BOOKED");
        assertNull(updatedKafka.get());

        // Found booking: must update status, paymentDate, auditDetails, and publish
        repoBooking.set(TreePruningBookingDetail.builder()
                .bookingId("bk-100")
                .bookingNo("TP-100")
                .auditDetails(AuditDetails.builder().createdBy("c-1").createdTime(1L).build())
                .build());
        service.updateTreePruningBooking(paymentRequest, "BOOKED");
        assertEquals("BOOKED", updatedKafka.get().getTreePruningBookingDetail().getBookingStatus());
        assertEquals("pay-user", updatedKafka.get().getTreePruningBookingDetail().getAuditDetails().getLastModifiedBy());
    }

    @Test
    void updateTreePruningBooking_nullDetailOrMissingWorkflow_rejectsWithoutPublishing() {
        List<String> sideEffects = new ArrayList<>();
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Collections.emptyList();
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
                sideEffects.add("kafka");
            }
        };
        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, null, null, null, null);
        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("TP_VERIFIER").build()))
                        .build())
                .build();

        assertEquals("INVALID_BOOKING_CODE", assertThrows(CustomException.class,
                () -> service.updateTreePruningBooking(
                        TreePruningBookingRequest.builder().requestInfo(employee).build(), null)).getCode());

        assertEquals("INVALID APPLICATION", assertThrows(CustomException.class,
                () -> service.updateTreePruningBooking(
                        TreePruningBookingRequest.builder()
                                .requestInfo(employee)
                                .treePruningBookingDetail(TreePruningBookingDetail.builder()
                                        .bookingNo("TP-1")
                                        .bookingStatus("BOOKED")
                                        .build())
                                .build(), null)).getCode());
        assertEquals(Collections.emptyList(), sideEffects);
    }

    @Test
    void updateTreePruningBooking_approveWithoutApplicantDetail_resolvesFromApplicantUuidBeforeDemand() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        EnrichmentService enrichmentService = new EnrichmentService(config, null, null) {
            @Override
            public void enrichTreePruningBookingUponUpdate(String bookingStatus, TreePruningBookingRequest treePruningRequest) {
                treePruningRequest.getTreePruningBookingDetail().setBookingStatus(bookingStatus);
            }
        };
        WorkflowService workflowService = new WorkflowService(config, null, new ObjectMapper()) {
            @Override
            public State updateWorkflowStatus(PaymentRequest paymentRequest, TreePruningBookingRequest treePruningRequest) {
                State state = new State();
                state.setApplicationStatus("PENDING_FOR_PAYMENT");
                return state;
            }
        };
        AtomicReference<ApplicantDetail> demandApplicant = new AtomicReference<>();
        DemandService demandService = new DemandService(null, null, config) {
            @Override
            public List<Demand> createDemand(TreePruningBookingRequest request) {
                demandApplicant.set(request.getTreePruningBookingDetail().getApplicantDetail());
                return Collections.emptyList();
            }
        };
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Collections.singletonList(TreePruningBookingDetail.builder()
                        .bookingNo("TP-1").applicantUuid("citizen-1").build());
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };
        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public Map<String, org.upyog.tp.web.models.user.User> fetchUsersMap(
                    RequestInfo requestInfo, Collection<String> uuids) {
                org.upyog.tp.web.models.user.User user = new org.upyog.tp.web.models.user.User();
                user.setUuid("citizen-1");
                user.setName("Alice");
                user.setMobileNumber("9999999999");
                user.setEmailId("alice@example.com");
                return Collections.singletonMap("citizen-1", user);
            }
        };

        TreePruningServiceImpl service = new TreePruningServiceImpl(
                enrichmentService, repository, workflowService, demandService, resolutionService, null);
        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("TP_APPROVER").build()))
                        .build())
                .build();
        TreePruningBookingRequest request = TreePruningBookingRequest.builder()
                .requestInfo(employee)
                .treePruningBookingDetail(TreePruningBookingDetail.builder()
                        .bookingNo("TP-1")
                        .tenantId("pg.citya")
                        .workflow(Workflow.builder().action("APPROVE").build())
                        .build())
                .build();

        service.updateTreePruningBooking(request, null);
        assertEquals("Alice", demandApplicant.get().getName());
        assertEquals("9999999999", demandApplicant.get().getMobileNumber());
    }

    @Test
    void createNewTreePruningBookingRequest_uuidAndAddressIdOnly_hydratesApplicantAndAddressInResponse() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        AtomicReference<TreePruningBookingRequest> kafkaPayload = new AtomicReference<>();

        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public void resolveAndAuthorize(RequestInfo requestInfo, TreePruningBookingDetail detail) {
            }

            @Override
            public AddressV2 fetchAddressById(RequestInfo requestInfo, String userUuid, Long addressId, String tenantId) {
                return AddressV2.builder()
                        .uuid("101")
                        .houseNumber("46")
                        .locality("OTH6")
                        .locality("OTH6")
                        .pinCode("143004")
                        .build();
            }

            @Override
            public Map<String, org.upyog.tp.web.models.user.User> fetchUsersMap(
                    RequestInfo requestInfo, Collection<String> uuids) {
                org.upyog.tp.web.models.user.User u = new org.upyog.tp.web.models.user.User();
                u.setUuid("citizen-1");
                u.setName("Arjun Kapoor");
                u.setMobileNumber("9999999999");
                u.setEmailId("arjun@example.com");
                return Collections.singletonMap("citizen-1", u);
            }
        };
        EnrichmentService enrichmentService = new EnrichmentService(config, null, null) {
            @Override
            public void enrichCreateTreePruningRequest(TreePruningBookingRequest treePruningRequest) {
                treePruningRequest.getTreePruningBookingDetail().setBookingId("bk-ack");
                treePruningRequest.getTreePruningBookingDetail().setBookingNo("TP-ACK");
            }
        };
        WorkflowService workflowService = new WorkflowService(config, null, new ObjectMapper()) {
            @Override
            public State updateWorkflowStatus(PaymentRequest paymentRequest, TreePruningBookingRequest treePruningRequest) {
                return new State();
            }
        };
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
                kafkaPayload.set(treePruningRequest);
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                return Collections.emptyList();
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };

        TreePruningServiceImpl service = new TreePruningServiceImpl(
                enrichmentService, repository, workflowService, null, resolutionService, null);
        TreePruningBookingRequest request = TreePruningBookingRequest.builder()
                .requestInfo(RequestInfo.builder()
                        .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                        .build())
                .treePruningBookingDetail(TreePruningBookingDetail.builder()
                        .tenantId("pg.citya")
                        .applicantUuid("citizen-1")
                        .addressDetailId("101")
                        .bookingStatus("BOOKING_CREATED")
                        .build())
                .build();

        TreePruningBookingDetail result = service.createNewTreePruningBookingRequest(request);

        assertNull(kafkaPayload.get().getTreePruningBookingDetail().getApplicantDetail());
        assertNull(kafkaPayload.get().getTreePruningBookingDetail().getAddress());
        assertEquals("Arjun Kapoor", result.getApplicantDetail().getName());
        assertEquals("9999999999", result.getApplicantDetail().getMobileNumber());
        assertEquals("arjun@example.com", result.getApplicantDetail().getEmailId());
        assertEquals("46", result.getAddress().getHouseNumber());
        assertEquals("OTH6", result.getAddress().getLocality());
    }

    @Test
    void search_employeeWithMobileNumber_resolvesUserUuidsAndFallsBackWhenEmpty() {
        AtomicReference<TreePruningBookingSearchCriteria> captured = new AtomicReference<>();
        TreePruningRepository repository = new TreePruningRepository() {
            @Override
            public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }

            @Override
            public List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria criteria) {
                captured.set(criteria);
                return Collections.emptyList();
            }

            @Override
            public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
                captured.set(criteria);
                return 0;
            }

            @Override
            public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
            }
        };

        TreePruningConfiguration config = new TreePruningConfiguration();
        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public List<String> searchUserUuidsByMobile(RequestInfo requestInfo, String mobileNumber, String tenantId) {
                if ("9999999999".equals(mobileNumber)) {
                    return Collections.singletonList("citizen-1");
                }
                return Collections.emptyList();
            }
        };

        TreePruningServiceImpl service = new TreePruningServiceImpl(
                null, repository, null, null, resolutionService, null);
        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("TP_VERIFIER").build()))
                        .build())
                .build();

        service.getTreePruningBookingDetails(employee, TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya").mobileNumber("9999999999").build());
        assertEquals(Collections.singletonList("citizen-1"), captured.get().getUserUuids());
        assertNull(captured.get().getMobileNumber());

        service.getTreePruningBookingDetails(employee, TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya").mobileNumber("8888888888").build());
        assertNull(captured.get().getUserUuids());
        assertEquals("8888888888", captured.get().getMobileNumber());
    }
}
