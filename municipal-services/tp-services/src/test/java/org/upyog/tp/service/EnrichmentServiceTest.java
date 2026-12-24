package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import digit.models.coremodels.IdGenerationResponse;
import digit.models.coremodels.IdResponse;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.IdGenRepository;
import org.upyog.tp.repository.ServiceRequestRepository;
import org.upyog.tp.util.UserUtil;
import org.upyog.tp.web.models.Address;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.user.AddressV2;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Unit tests for {@link EnrichmentService}.
 */
class EnrichmentServiceTest {

    private AtomicInteger userServiceCalls;
    private EnrichmentService enrichmentService;

    @BeforeEach
    void setUp() {
        userServiceCalls = new AtomicInteger(0);
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setTreePruningApplicationKey("tp.booking.id");
        config.setTreePruningApplicationFormat("TP-[cy:yyyy-MM-dd]-[SEQ_EG_TP]");

        IdGenRepository idGenRepository = new IdGenRepository(null, config) {
            @Override
            public IdGenerationResponse getId(RequestInfo requestInfo, String tenantId, String name, String format, int count) {
                return IdGenerationResponse.builder()
                        .idResponses(Collections.singletonList(IdResponse.builder().id("TP-2026-0001").build()))
                        .build();
            }
        };

        UserService userService = new UserService(new ObjectMapper(), new ServiceRequestRepository(null), config) {
            @Override
            public org.upyog.tp.web.models.user.User fetchExistingUser(String tenantId, ApplicantDetail applicantDetail, RequestInfo requestInfo) {
                userServiceCalls.incrementAndGet();
                return null;
            }

            @Override
            public AddressV2 createNewAddressV2ByUserUuid(AddressV2 addressV2, RequestInfo requestInfo, String userUuid) {
                userServiceCalls.incrementAndGet();
                return addressV2;
            }
        };

        enrichmentService = new EnrichmentService(config, idGenRepository, userService);
    }

    @Test
    void enrichCreateTreePruningRequest_uuidAndAddressIdOnly_doesNotCrashOrNullIds() {
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("citizen-1")
                        .roles(Collections.singletonList(Role.builder().name("Citizen").build()))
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

        enrichmentService.enrichCreateTreePruningRequest(request);

        assertEquals("citizen-1", detail.getApplicantUuid());
        assertEquals("101", detail.getAddressDetailId());
        assertEquals("TP-2026-0001", detail.getBookingNo());
        assertNotNull(detail.getBookingId());
        assertEquals("Citizen", detail.getBookingCreatedBy());
        assertEquals(0, userServiceCalls.get());
    }

    @Test
    void enrichCreateTreePruningRequest_uuidAndAddressWithoutApplicantDetail_preservesUuidAndEnrichesAddress() {
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").build())
                .build();
        Address address = Address.builder().localityCode("LOC-9").build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .applicantUuid("citizen-1")
                .addressDetailId("202")
                .address(address)
                .bookingStatus("BOOKING_CREATED")
                .build();
        TreePruningBookingRequest request = TreePruningBookingRequest.builder()
                .requestInfo(requestInfo)
                .treePruningBookingDetail(detail)
                .build();

        enrichmentService.enrichCreateTreePruningRequest(request);

        assertEquals("citizen-1", detail.getApplicantUuid());
        assertEquals("202", detail.getAddressDetailId());
        assertEquals("LOC-9", detail.getLocalityCode());
        assertNotNull(address.getAddressId());
        assertNull(address.getApplicantId());
        assertEquals("", detail.getBookingCreatedBy());
        assertEquals(0, userServiceCalls.get());
    }

    @Test
    void enrichCreateTreePruningRequest_applicantDetailAndAddressIdOnly_preservesAddressIdAndEnrichesApplicant() {
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .roles(Collections.singletonList(Role.builder().name("Employee").build()))
                        .build())
                .build();
        ApplicantDetail applicant = ApplicantDetail.builder()
                .name("Test User")
                .mobileNumber("9876543210")
                .emailId("test@example.com")
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .applicantUuid("citizen-1")
                .addressDetailId("303")
                .applicantDetail(applicant)
                .bookingStatus("BOOKING_CREATED")
                .build();
        TreePruningBookingRequest request = TreePruningBookingRequest.builder()
                .requestInfo(requestInfo)
                .treePruningBookingDetail(detail)
                .build();

        enrichmentService.enrichCreateTreePruningRequest(request);

        assertEquals("citizen-1", detail.getApplicantUuid());
        assertEquals("303", detail.getAddressDetailId());
        assertEquals("9876543210", detail.getMobileNumber());
        assertNotNull(applicant.getApplicantId());
        assertEquals(detail.getBookingId(), applicant.getBookingId());
        assertEquals(0, userServiceCalls.get());
    }

    @Test
    void isCurrentUserApplicant_missingApplicantDetailOrMobile_returnsFalseWithoutNpe() {
        TreePruningBookingRequest noApplicantDetail = TreePruningBookingRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().mobileNumber("9876543210").build()).build())
                .treePruningBookingDetail(TreePruningBookingDetail.builder().applicantUuid("citizen-1").build())
                .build();
        assertFalse(UserUtil.isCurrentUserApplicant(noApplicantDetail));

        TreePruningBookingRequest noCallerMobile = TreePruningBookingRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("emp-1").build()).build())
                .treePruningBookingDetail(TreePruningBookingDetail.builder()
                        .applicantDetail(ApplicantDetail.builder().mobileNumber("9876543210").build())
                        .build())
                .build();
        assertFalse(UserUtil.isCurrentUserApplicant(noCallerMobile));
    }
}
