package upyog.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import upyog.config.EstateConfiguration;
import upyog.config.ServiceConstants;
import upyog.repository.EstateBackfillRepository;
import upyog.repository.EstateBackfillRepository.BackfillAllotmentRow;
import upyog.service.EstateBackfillService.BackfillBatchResult;
import upyog.web.models.ApplicantDetail;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link EstateBackfillService} authorization, feature gating, and ambiguous-match handling.
 */
@ExtendWith(MockitoExtension.class)
class EstateBackfillServiceTest {

    @Mock
    private EstateBackfillRepository backfillRepository;
    @Mock
    private UserIdentityResolutionService userIdentityResolutionService;
    @Mock
    private EstateEncryptionService encryptionService;

    private EstateConfiguration config;
    private EstateBackfillService backfillService;

    @BeforeEach
    void setUp() {
        config = new EstateConfiguration();
        config.setStateLevelTenantId("pg");
        config.setBackfillEnabled(true);
        config.setUserAutoCreate(false);
        config.setBackfillMaxBatchSize(100);
        backfillService = new EstateBackfillService(
                config, backfillRepository, userIdentityResolutionService, encryptionService);
    }

    @Test
    void runBackfillBatch_whenNotSuperuser_throwsUnauthorized() {
        RequestInfo citizenReq = RequestInfo.builder()
                .userInfo(User.builder().uuid("u1").type("CITIZEN")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();

        assertThatThrownBy(() -> backfillService.runBackfillBatch(citizenReq, null, null, 10))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED);
    }

    @Test
    void runBackfillBatch_whenBackfillDisabled_throwsBackfillDisabled() {
        config.setBackfillEnabled(false);
        RequestInfo superuserReq = superuserRequest();

        assertThatThrownBy(() -> backfillService.runBackfillBatch(superuserReq, null, null, 10))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.BACKFILL_DISABLED);
    }

    @Test
    void runBackfillBatch_skipsAmbiguousAndMismatchedMobileMatches() {
        RequestInfo superuserReq = superuserRequest();
        BackfillAllotmentRow row1 = new BackfillAllotmentRow(
                "AL-1", "pg.citya", null, "9999999999", "Alice", null, null);
        BackfillAllotmentRow row2 = new BackfillAllotmentRow(
                "AL-2", "pg.citya", null, "8888888888", "Bob", null, null);
        BackfillAllotmentRow row3 = new BackfillAllotmentRow(
                "AL-3", "pg.citya", null, "7777777777", "Suresh", null, null);

        when(backfillRepository.fetchBatch("pg.citya", null, 10)).thenReturn(List.of(row1, row2, row3));
        when(userIdentityResolutionService.searchUserUuidsByMobile(superuserReq, "9999999999", "pg.citya"))
                .thenReturn(List.of("uuid-1", "uuid-2"));
        when(userIdentityResolutionService.searchUserUuidsByMobile(superuserReq, "8888888888", "pg.citya"))
                .thenReturn(List.of("uuid-bob"));
        when(userIdentityResolutionService.searchUserUuidsByMobile(superuserReq, "7777777777", "pg.citya"))
                .thenReturn(List.of("uuid-ramesh"));

        upyog.web.models.User bob = new upyog.web.models.User();
        bob.setUuid("uuid-bob");
        bob.setName("Bob");
        when(userIdentityResolutionService.fetchUserByUuid(superuserReq, "uuid-bob")).thenReturn(bob);

        upyog.web.models.User ramesh = new upyog.web.models.User();
        ramesh.setUuid("uuid-ramesh");
        ramesh.setName("Ramesh");
        when(userIdentityResolutionService.fetchUserByUuid(superuserReq, "uuid-ramesh")).thenReturn(ramesh);

        when(backfillRepository.updateUserProfile(eq("AL-2"), eq("uuid-bob"), any(), any(), eq("su-1"), anyLong(), any()))
                .thenReturn(1);
        when(backfillRepository.getRemainingCount("pg.citya")).thenReturn(0L);

        BackfillBatchResult result = backfillService.runBackfillBatch(superuserReq, "pg.citya", null, 10);

        assertThat(result.processed()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(2);
        assertThat(result.failed()).isEqualTo(0);
        assertThat(result.lastId()).isEqualTo("AL-3");
        verify(backfillRepository, never()).updateUserProfile(eq("AL-3"), any(), any(), any(), any(), anyLong(), any());
    }

    @Test
    void runBackfillBatch_autoCreateDecryptsCiphertextEmailBeforeCallingUserCreate() {
        config.setUserAutoCreate(true);
        RequestInfo superuserReq = superuserRequest();
        BackfillAllotmentRow row = new BackfillAllotmentRow(
                "AL-10", "pg.citya", null, "9999999999", "Alice", "12345|cipher-email", null);

        when(backfillRepository.fetchBatch(null, null, 10)).thenReturn(List.of(row));
        when(encryptionService.decryptBatch(List.of("12345|cipher-email")))
                .thenReturn(List.of("alice@example.com"));
        when(userIdentityResolutionService.searchUserUuidsByMobile(superuserReq, "9999999999", "pg.citya"))
                .thenReturn(List.of());
        when(userIdentityResolutionService.createCitizenUser(
                eq(superuserReq),
                argThat((ApplicantDetail d) -> "alice@example.com".equals(d.getEmailId())),
                eq("pg.citya"))).thenReturn("new-uuid");
        when(encryptionService.encryptBatch(List.of("alice@example.com"))).thenReturn(List.of("12345|cipher-email"));
        when(backfillRepository.updateUserProfile(eq("AL-10"), eq("new-uuid"), eq("12345|cipher-email"), any(), eq("su-1"), anyLong(), any()))
                .thenReturn(1);
        when(backfillRepository.getRemainingCount(null)).thenReturn(0L);

        BackfillBatchResult result = backfillService.runBackfillBatch(superuserReq, null, null, 10);

        assertThat(result.processed()).isEqualTo(1);
    }

    @Test
    void runBackfillBatch_nonStateSuperuserForAllTenants_throwsUnauthorized() {
        RequestInfo cityaSuperuser = RequestInfo.builder()
                .userInfo(User.builder().uuid("su-citya").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("SUPERUSER").tenantId("pg.citya").build())).build())
                .build();

        assertThatThrownBy(() -> backfillService.runBackfillBatch(cityaSuperuser, null, null, 10))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED);
    }

    private RequestInfo superuserRequest() {
        return RequestInfo.builder()
                .userInfo(User.builder().uuid("su-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("SUPERUSER").tenantId("pg").build())).build())
                .build();
    }
}
