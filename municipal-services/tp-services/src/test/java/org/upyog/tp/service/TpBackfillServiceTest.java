package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.ServiceRequestRepository;
import org.upyog.tp.repository.TpBackfillRepository;
import org.upyog.tp.repository.TpBackfillRepository.BackfillBookingRow;
import org.upyog.tp.service.TpBackfillService.BackfillBatchResult;
import digit.models.coremodels.user.AddressV2;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import digit.models.coremodels.user.AddressV2;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for {@link TpBackfillService}.
 */
class TpBackfillServiceTest {

    @Test
    void runBackfillBatch_whenCitizenCaller_throwsUnauthorized() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setBackfillEnabled(true);
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("c-1").type("CITIZEN").build())
                .build();

        TpBackfillService service = new TpBackfillService(config, null, null);
        CustomException ex = assertThrows(CustomException.class,
                () -> service.runBackfillBatch(requestInfo, null, 50));
        assertEquals("UNAUTHORIZED", ex.getCode());
    }

    @Test
    void runBackfillBatch_whenEmployeeWithoutSuperuserRole_throwsUnauthorized() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setBackfillEnabled(true);
        TpBackfillService service = new TpBackfillService(config, null, null);

        RequestInfo employeeNoRole = RequestInfo.builder()
                .userInfo(User.builder().uuid("e-1").type("EMPLOYEE").build())
                .build();
        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.runBackfillBatch(employeeNoRole, null, 50)).getCode());

        RequestInfo employeeNonAdmin = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("e-2")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("TP_CEMP").build()))
                        .build())
                .build();
        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.runBackfillBatch(employeeNonAdmin, null, 50)).getCode());
    }

    @Test
    void runBackfillBatch_whenDisabled_throwsCustomException() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setBackfillEnabled(false);
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("e-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("SUPERUSER").build()))
                        .build())
                .build();

        TpBackfillService service = new TpBackfillService(config, null, null);
        CustomException ex = assertThrows(CustomException.class,
                () -> service.runBackfillBatch(requestInfo, null, 50));
        assertEquals("BACKFILL_DISABLED", ex.getCode());
    }

    @Test
    void runBackfillBatch_respectsAutoCreateFlags() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setBackfillEnabled(true);
        config.setBackfillMaxBatchSize(10);
        config.setUserAutoCreate(false);
        config.setAddressAutoCreate(false);

        AtomicInteger userCreateCalls = new AtomicInteger(0);
        AtomicInteger addressCreateCalls = new AtomicInteger(0);
        AtomicReference<String> updatedProfile = new AtomicReference<>();

        TpBackfillRepository repo = new TpBackfillRepository(null, null) {
            @Override
            public List<BackfillBookingRow> fetchBatch(String lastId, int limit) {
                return Collections.singletonList(new BackfillBookingRow("bk-1", "pg.citya", "9999999999", null, null));
            }

            @Override
            public long getRemainingCount() {
                return 0L;
            }

            @Override
            public void updateUserProfile(String bookingId, String applicantUuid, String addressDetailId) {
                updatedProfile.set(bookingId + ":" + applicantUuid + ":" + addressDetailId);
            }

            @Override
            public ApplicantDetail fetchLegacyApplicant(String bookingId) {
                return ApplicantDetail.builder().name("Legacy").mobileNumber("9999999999").build();
            }

            @Override
            public TreePruningBookingDetail fetchLegacyAddressDetail(String bookingId) {
                return TreePruningBookingDetail.builder()
                        .address(AddressV2.builder().locality("LOC-1").build())
                        .build();
            }
        };

        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public List<String> searchUserUuidsByMobile(RequestInfo requestInfo, String mobileNumber, String tenantId) {
                return Collections.emptyList();
            }

            @Override
            public List<AddressV2> searchAddresses(RequestInfo requestInfo, String userUuid, String tenantId) {
                return Collections.emptyList();
            }

            @Override
            public String createCitizenUser(RequestInfo requestInfo, ApplicantDetail applicant, String tenantId) {
                userCreateCalls.incrementAndGet();
                return "created-uuid";
            }

            @Override
            public Long createAddressForUser(RequestInfo requestInfo, String userUuid, TreePruningBookingDetail detail, String tenantId) {
                addressCreateCalls.incrementAndGet();
                return 555L;
            }
        };

        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("e-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("SUPERUSER").build()))
                        .build())
                .build();
        TpBackfillService service = new TpBackfillService(config, repo, resolutionService);

        BackfillBatchResult disabledResult = service.runBackfillBatch(employee, null, 5);
        assertEquals(0, disabledResult.processed());
        assertEquals(1, disabledResult.failed());
        assertEquals(0, userCreateCalls.get());
        assertEquals(0, addressCreateCalls.get());

        config.setUserAutoCreate(true);
        config.setAddressAutoCreate(true);
        BackfillBatchResult enabledResult = service.runBackfillBatch(employee, null, 5);
        assertEquals(1, enabledResult.processed());
        assertEquals(0, enabledResult.failed());
        assertEquals(1, userCreateCalls.get());
        assertEquals(1, addressCreateCalls.get());
        assertEquals("bk-1:created-uuid:555", updatedProfile.get());
    }

    @Test
    void getRemainingCount_requiresEmployeeAuthorization() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        TpBackfillRepository repo = new TpBackfillRepository(null, null) {
            @Override
            public long getRemainingCount() {
                return 42L;
            }
        };
        TpBackfillService service = new TpBackfillService(config, repo, null);

        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.getRemainingCount(null)).getCode());
        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.getRemainingCount(RequestInfo.builder()
                        .userInfo(User.builder().uuid("c-1").type("CITIZEN").build()).build())).getCode());
        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.getRemainingCount(RequestInfo.builder()
                        .userInfo(User.builder().uuid("u-1").type("").build()).build())).getCode());
        assertEquals("UNAUTHORIZED", assertThrows(CustomException.class,
                () -> service.getRemainingCount(RequestInfo.builder()
                        .userInfo(User.builder()
                                .uuid("e-2")
                                .type("EMPLOYEE")
                                .roles(Collections.singletonList(Role.builder().code("TP_CEMP").build()))
                                .build()).build())).getCode());

        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("e-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("SUPERUSER").build()))
                        .build())
                .build();
        assertEquals(42L, service.getRemainingCount(employee));
    }

    @Test
    void runBackfillBatch_usesRowTenantAndIsIdempotentWhenProfileAlreadySet() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setBackfillEnabled(true);
        config.setBackfillMaxBatchSize(10);
        config.setUserAutoCreate(true);
        config.setAddressAutoCreate(true);

        AtomicInteger userSearchCalls = new AtomicInteger(0);
        AtomicInteger userCreateCalls = new AtomicInteger(0);
        AtomicInteger addressCreateCalls = new AtomicInteger(0);
        AtomicReference<String> searchedAddressTenant = new AtomicReference<>();
        AtomicReference<String> updatedProfile = new AtomicReference<>();

        TpBackfillRepository repo = new TpBackfillRepository(null, null) {
            @Override
            public List<BackfillBookingRow> fetchBatch(String lastId, int limit) {
                return Arrays.asList(
                        new BackfillBookingRow("bk-1", "pg.cityb", "9999999999", "existing-uuid", null),
                        new BackfillBookingRow("bk-2", "pg.citya", "8888888888", "existing-uuid-2", null));
            }

            @Override
            public long getRemainingCount() {
                return 0L;
            }

            @Override
            public TreePruningBookingDetail fetchLegacyAddressDetail(String bookingId) {
                return null;
            }

            @Override
            public void updateUserProfile(String bookingId, String applicantUuid, String addressDetailId) {
                updatedProfile.set(bookingId + ":" + applicantUuid + ":" + addressDetailId);
            }
        };

        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public List<String> searchUserUuidsByMobile(RequestInfo requestInfo, String mobileNumber, String tenantId) {
                userSearchCalls.incrementAndGet();
                return Collections.emptyList();
            }

            @Override
            public List<AddressV2> searchAddresses(RequestInfo requestInfo, String userUuid, String tenantId) {
                if ("existing-uuid".equals(userUuid)) {
                    searchedAddressTenant.set(tenantId);
                    return Collections.singletonList(AddressV2.builder().id(202L).build());
                }
                return Collections.emptyList();
            }

            @Override
            public String createCitizenUser(RequestInfo requestInfo, ApplicantDetail applicant, String tenantId) {
                userCreateCalls.incrementAndGet();
                return "unexpected";
            }

            @Override
            public Long createAddressForUser(RequestInfo requestInfo, String userUuid, TreePruningBookingDetail detail, String tenantId) {
                addressCreateCalls.incrementAndGet();
                return 999L;
            }
        };

        RequestInfo employee = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("e-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("SUPERUSER").build()))
                        .build())
                .build();
        TpBackfillService service = new TpBackfillService(config, repo, resolutionService);

        BackfillBatchResult result = service.runBackfillBatch(employee, null, 10);
        assertEquals(1, result.processed());
        assertEquals(1, result.failed());
        assertEquals("bk-2", result.lastId());
        assertEquals(0, userSearchCalls.get());
        assertEquals(0, userCreateCalls.get());
        assertEquals(0, addressCreateCalls.get());
        assertEquals("pg.cityb", searchedAddressTenant.get());
        assertEquals("bk-1:existing-uuid:202", updatedProfile.get());
    }

    @Test
    void runBackfillBatch_matchesLegacyAddressBeforeFallingBackOrCreating() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setBackfillEnabled(true);
        config.setBackfillMaxBatchSize(10);
        config.setAddressAutoCreate(true);

        AtomicInteger addressCreateCalls = new AtomicInteger(0);
        Map<String, String> updates = new LinkedHashMap<>();

        TpBackfillRepository repo = new TpBackfillRepository(null, null) {
            @Override
            public List<BackfillBookingRow> fetchBatch(String lastId, int limit) {
                return Arrays.asList(
                        new BackfillBookingRow("bk-match", "pg.citya", "9999999999", "u-1", null),
                        new BackfillBookingRow("bk-nomatch", "pg.citya", "9999999999", "u-1", null));
            }

            @Override
            public long getRemainingCount() {
                return 0L;
            }

            @Override
            public TreePruningBookingDetail fetchLegacyAddressDetail(String bookingId) {
                String house = "bk-match".equals(bookingId) ? "46" : "99";
                return TreePruningBookingDetail.builder()
                        .address(AddressV2.builder().houseNumber(house).locality("OTH6").pinCode("143004").build())
                        .build();
            }

            @Override
            public void updateUserProfile(String bookingId, String applicantUuid, String addressDetailId) {
                updates.put(bookingId, applicantUuid + ":" + addressDetailId);
            }
        };

        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public List<AddressV2> searchAddresses(RequestInfo requestInfo, String userUuid, String tenantId) {
                return Arrays.asList(
                        AddressV2.builder().id(101L).houseNumber("12").locality("OTHER").pinCode("110001").build(),
                        AddressV2.builder().id(202L).houseNumber("46").locality("OTH6").pinCode("143004").build());
            }

            @Override
            public Long createAddressForUser(RequestInfo requestInfo, String userUuid, TreePruningBookingDetail detail, String tenantId) {
                addressCreateCalls.incrementAndGet();
                return 999L;
            }
        };

        RequestInfo superuser = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("e-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("SUPERUSER").build()))
                        .build())
                .build();
        TpBackfillService service = new TpBackfillService(config, repo, resolutionService);

        BackfillBatchResult result = service.runBackfillBatch(superuser, null, 10);
        assertEquals(2, result.processed());
        assertEquals("u-1:202", updates.get("bk-match"));
        assertEquals("u-1:999", updates.get("bk-nomatch"));
        assertEquals(1, addressCreateCalls.get());
    }
}
