package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.ServiceRequestRepository;
import org.upyog.tp.web.models.Address;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.user.AddressRequestV2;
import org.upyog.tp.web.models.user.AddressResponseV2;
import org.upyog.tp.web.models.user.AddressV2;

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
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserIdentityResolutionServiceTest {

    @Test
    void resolveAndAuthorize_citizenSpoofingAnotherUuid_throws() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setOnBehalfRoles(Collections.singletonList("EMPLOYEE"));

        ServiceRequestRepository repo = new ServiceRequestRepository(new ObjectMapper(), null);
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

        ServiceRequestRepository repo = new ServiceRequestRepository(new ObjectMapper(), null);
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
    void resolveAndAuthorize_createAddress_includesLatitudeLongitudeAndLocality() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setUserHost("http://egov-user");
        config.setUserCreateAddressEndpointV2("/user/v2/address/_create");

        AtomicReference<AddressRequestV2> capturedRequest = new AtomicReference<>();
        ServiceRequestRepository repo = new ServiceRequestRepository(new ObjectMapper(), null) {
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
                .address(Address.builder().localityCode("LOC-1").city("CityA").pincode("110001").build())
                .build();

        service.resolveAndAuthorize(requestInfo, detail);

        assertEquals("999", detail.getAddressDetailId());
        assertEquals("citizen-1", capturedRequest.get().getUuid());
        assertEquals("citizen-1", capturedRequest.get().getUserUuid());
        AddressV2 sentAddress = capturedRequest.get().getAddress();
        assertEquals(28.6139, sentAddress.getLatitude());
        assertEquals(77.2090, sentAddress.getLongitude());
        assertEquals("LOC-1", sentAddress.getLocality());
    }

    @Test
    void fetchAddressesMap_retriesInactiveWhenMissingFromActive_andUsesCanonicalKeys() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setUserHost("http://egov-user");
        config.setUserSearchAddressEndpointV2("/user/v2/address/_search");

        List<Map<String, Object>> capturedRequests = new ArrayList<>();
        ServiceRequestRepository repo = new ServiceRequestRepository(new ObjectMapper(), null) {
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
        Map<Long, Address> map = service.fetchAddressesMap(requestInfo, bookings);

        assertEquals(2, capturedRequests.size());
        assertFalse(capturedRequests.get(0).containsKey("requestInfo"));
        assertEquals("u-1", capturedRequests.get(0).get("uuid"));
        assertEquals("INACTIVE", capturedRequests.get(1).get("status"));
        assertNotNull(map.get(101L));
        assertEquals("ACTIVE-LOC", map.get(101L).getLocality());
        assertNotNull(map.get(202L));
        assertEquals("OLD-LOC", map.get(202L).getLocality());
    }
}
