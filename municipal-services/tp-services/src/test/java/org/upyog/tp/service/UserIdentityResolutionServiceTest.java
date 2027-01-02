package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.ServiceRequestRepository;
import digit.models.coremodels.user.AddressV2;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.user.AddressRequestV2;
import org.upyog.tp.web.models.user.AddressResponseV2;
import digit.models.coremodels.user.AddressV2;
import org.upyog.tp.web.models.user.UserDetailResponse;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for {@link UserIdentityResolutionService}.
 */
class UserIdentityResolutionServiceTest {

    @Test
    void resolveAndAuthorize_citizenSpoofingAnotherUuid_throws() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setOnBehalfRoles(Collections.singletonList("EMPLOYEE"));

        ServiceRequestRepository repo = new ServiceRequestRepository(null);
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        User citizen = User.builder().uuid("citizen-1").type("CITIZEN").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(citizen).build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .applicantUuid("citizen-2")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndAuthorize(requestInfo, detail));
        assertEquals("UNAUTHORIZED_USER_UUID", ex.getCode());
    }

    @Test
    void resolveAndAuthorize_unauthorizedEmployeeRole_throws() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setOnBehalfRoles(Collections.singletonList("TP_CEMP"));

        ServiceRequestRepository repo = new ServiceRequestRepository(null);
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        User employee = User.builder()
                .uuid("emp-1")
                .type("EMPLOYEE")
                .roles(Collections.singletonList(Role.builder().code("OTHER_ROLE").build()))
                .build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(employee).build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndAuthorize(requestInfo, detail));
        assertEquals("UNAUTHORIZED_ROLE", ex.getCode());
    }

    @Test
    void resolveAndAuthorize_createAddress_doesNotCopyBookingCoordinatesOntoPersonalAddress() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setUserHost("http://egov-user");
        config.setUserCreateAddressEndpointV2("/user/v2/address/_create");

        AtomicReference<AddressRequestV2> capturedRequest = new AtomicReference<>();
        ServiceRequestRepository repo = new ServiceRequestRepository(null) {
            @Override
            public Object fetchResult(StringBuilder uri, Object request) {
                capturedRequest.set((AddressRequestV2) request);
                return new AddressResponseV2(
                        null, Collections.singletonList(AddressV2.builder().id(999L).build()));
            }
        };
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        User citizen = User.builder().uuid("citizen-1").type("CITIZEN").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(citizen).build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .latitude(new BigDecimal("28.6139"))
                .longitude(new BigDecimal("77.2090"))
                .address(AddressV2.builder().locality("LOC-1").city("CityA").pinCode("110001").build())
                .build();

        service.resolveAndAuthorize(requestInfo, detail);

        assertEquals("999", detail.getAddressDetailId());
        assertEquals("citizen-1", capturedRequest.get().getUuid());
        assertEquals("citizen-1", capturedRequest.get().getUserUuid());
        AddressV2 sentAddress = capturedRequest.get().getAddress();
        assertNull(sentAddress.getLatitude());
        assertNull(sentAddress.getLongitude());
        assertEquals("LOC-1", sentAddress.getLocality());
    }

    @Test
    void fetchAddressesMap_retriesInactiveWhenMissingFromActive_andUsesCanonicalKeys() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setUserHost("http://egov-user");
        config.setUserSearchAddressEndpointV2("/user/v2/address/_search");

        List<Map<String, Object>> capturedRequests = new ArrayList<>();
        ServiceRequestRepository repo = new ServiceRequestRepository(null) {
            @Override
            @SuppressWarnings("unchecked")
            public Object fetchResult(StringBuilder uri, Object request) {
                Map<String, Object> body = (Map<String, Object>) request;
                capturedRequests.add(body);
                if ("INACTIVE".equals(body.get("status"))) {
                    return new AddressResponseV2(null, Collections.singletonList(
                            AddressV2.builder().id(202L).locality("OLD-LOC").build()));
                }
                return new AddressResponseV2(null, Collections.singletonList(
                        AddressV2.builder().id(101L).locality("ACTIVE-LOC").build()));
            }
        };
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());
        RequestInfo requestInfo = RequestInfo.builder().userInfo(User.builder().uuid("u-1").build()).build();

        List<TreePruningBookingDetail> bookings = Arrays.asList(
                TreePruningBookingDetail.builder().applicantUuid("u-1").addressDetailId("101").tenantId("pg.citya").build(),
                TreePruningBookingDetail.builder().applicantUuid("u-1").addressDetailId("202").tenantId("pg.citya").build()
        );
        Map<Long, AddressV2> map = service.fetchAddressV2Map(requestInfo, bookings);

        assertEquals(2, capturedRequests.size());
        assertFalse(capturedRequests.get(0).containsKey("requestInfo"));
        assertEquals("u-1", capturedRequests.get(0).get("uuid"));
        assertEquals("INACTIVE", capturedRequests.get(1).get("status"));
        assertNotNull(map.get(101L));
        assertEquals("ACTIVE-LOC", service.toAddress(map.get(101L)).getLocality());
        assertNotNull(map.get(202L));
        assertEquals("OLD-LOC", service.toAddress(map.get(202L)).getLocality());
    }

    @Test
    void resolveAndAuthorize_nonNumericAddressDetailId_throwsInvalidAddressId() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        ServiceRequestRepository repo = new ServiceRequestRepository(null);
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        RequestInfo citizen = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .addressDetailId("not-a-number")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndAuthorize(citizen, detail));
        assertEquals("INVALID_ADDRESS_ID", ex.getCode());
    }

    @Test
    void resolveAndAuthorize_citizenBlankUuid_throwsInvalidUserUuid() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        ServiceRequestRepository repo = new ServiceRequestRepository(null);
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        RequestInfo citizenBlankUuid = RequestInfo.builder()
                .userInfo(User.builder().uuid("  ").type("CITIZEN").build())
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .addressDetailId("101")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndAuthorize(citizenBlankUuid, detail));
        assertEquals("INVALID_USER_UUID", ex.getCode());
    }

    @Test
    void resolveAndAuthorize_addressTenantOrOwnerMismatch_throwsInvalidAddressId() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setUserHost("http://egov-user");
        config.setUserSearchAddressEndpointV2("/user/v2/address/_search");

        AtomicReference<String> requestedTenant = new AtomicReference<>();
        ServiceRequestRepository repo = new ServiceRequestRepository(null) {
            @Override
            @SuppressWarnings("unchecked")
            public Object fetchResult(StringBuilder uri, Object request) {
                Map<String, Object> body = (Map<String, Object>) request;
                requestedTenant.set((String) body.get("tenantId"));
                return new AddressResponseV2(null, Collections.singletonList(
                        AddressV2.builder().id(999L).build()));
            }
        };
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        RequestInfo citizen = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.cityb")
                .addressDetailId("101")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndAuthorize(citizen, detail));
        assertEquals("INVALID_ADDRESS_ID", ex.getCode());
        assertEquals("pg.cityb", requestedTenant.get());
    }

    @Test
    void resolveAndAuthorize_employeeUnknownApplicantUuid_throwsInvalidUserUuid() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setUserHost("http://egov-user");
        config.setUserSearchEndpoint("/user/_search");
        config.setStateLevelTenantId("pg");
        config.setOnBehalfRoles(Collections.singletonList("TP_CEMP"));

        ServiceRequestRepository repo = new ServiceRequestRepository(null) {
            @Override
            public Object fetchResult(StringBuilder uri, Object request) {
                return new UserDetailResponse(null, Collections.emptyList());
            }
        };
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("TP_CEMP").build()))
                        .build())
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .applicantUuid("unknown-uuid")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndAuthorize(employee, detail));
        assertEquals("INVALID_USER_UUID", ex.getCode());
    }

    @Test
    void resolveAndAuthorize_citizenWithDifferentApplicantName_keepsCallerUuid() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setUserHost("http://egov-user");
        config.setUserSearchAddressEndpointV2("/user/v2/address/_search");

        ServiceRequestRepository repo = new ServiceRequestRepository(null) {
            @Override
            public Object fetchResult(StringBuilder uri, Object request) {
                return new AddressResponseV2(null, Collections.singletonList(
                        AddressV2.builder().id(101L).build()));
            }
        };
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        RequestInfo citizen = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").name("Account Owner").type("CITIZEN").build())
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .addressDetailId("101")
                .applicantDetail(ApplicantDetail.builder()
                        .name("Different Name")
                        .mobileNumber("9999999999")
                        .build())
                .build();

        service.resolveAndAuthorize(citizen, detail);
        assertEquals("citizen-1", detail.getApplicantUuid());
    }

    @Test
    void resolveAndAuthorize_duplicateAddressOnCreate_reusesExistingAddressId() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setUserHost("http://egov-user");
        config.setUserCreateAddressEndpointV2("/user/v2/address/_create");
        config.setUserSearchAddressEndpointV2("/user/v2/address/_search");

        ServiceRequestRepository repo = new ServiceRequestRepository(null) {
            @Override
            public Object fetchResult(StringBuilder uri, Object request) {
                if (uri.toString().endsWith("/_create")) {
                    throw new org.egov.tracer.model.ServiceCallException(
                            "{\"Errors\":[{\"code\":\"DUPLICATE_ADDRESS\"}]}");
                }
                return new AddressResponseV2(null, Arrays.asList(
                        AddressV2.builder().id(101L).houseNumber("1").locality("OTHER").pinCode("110001").build(),
                        AddressV2.builder().id(202L).houseNumber("46").locality("LOC-1").pinCode("143004").build()));
            }
        };
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        RequestInfo citizen = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .address(AddressV2.builder().houseNumber("46").locality("LOC-1").pinCode("143004").build())
                .build();

        service.resolveAndAuthorize(citizen, detail);
        assertEquals("202", detail.getAddressDetailId());
    }

    @Test
    void createCitizenUser_usesStateLevelTenantIdForUserAndRole() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setUserHost("http://egov-user");
        config.setUserCreateEndpointV2("/user/users/_createnovalidate");
        config.setStateLevelTenantId("pg");

        AtomicReference<org.upyog.tp.web.models.user.CreateUserRequest> captured = new AtomicReference<>();
        ServiceRequestRepository repo = new ServiceRequestRepository(null) {
            @Override
            public Object fetchResult(StringBuilder uri, Object request) {
                captured.set((org.upyog.tp.web.models.user.CreateUserRequest) request);
                org.upyog.tp.web.models.user.User created = new org.upyog.tp.web.models.user.User();
                created.setUuid("new-citizen-uuid");
                return new UserDetailResponse(null, Collections.singletonList(created));
            }
        };
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        String uuid = service.createCitizenUser(
                new RequestInfo(),
                ApplicantDetail.builder().name("Alice").mobileNumber("9999999999").build(),
                "pg.citya");

        assertEquals("new-citizen-uuid", uuid);
        assertEquals("pg", captured.get().getUser().getTenantId());
        assertEquals("pg", captured.get().getUser().getRoles().get(0).getTenantId());
    }
}
