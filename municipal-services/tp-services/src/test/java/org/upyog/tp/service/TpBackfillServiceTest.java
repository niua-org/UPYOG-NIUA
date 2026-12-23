package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.ServiceRequestRepository;
import org.upyog.tp.repository.TpBackfillRepository;
import org.upyog.tp.repository.TpBackfillRepository.BackfillBookingRow;
import org.upyog.tp.service.TpBackfillService.BackfillBatchResult;
import org.upyog.tp.web.models.Address;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.user.AddressV2;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
    void runBackfillBatch_whenDisabled_throwsCustomException() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setBackfillEnabled(false);
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("e-1").type("EMPLOYEE").build())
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
                        .address(Address.builder().localityCode("LOC-1").build())
                        .build();
            }
        };

        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(new ObjectMapper(), null), new UserAddressMapper(), new ObjectMapper()) {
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
                .userInfo(User.builder().uuid("e-1").type("EMPLOYEE").build())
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
}
