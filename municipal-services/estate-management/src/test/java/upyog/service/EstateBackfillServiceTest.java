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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    private EstateConfiguration config;
    private EstateBackfillService backfillService;

    @BeforeEach
    void setUp() {
        config = new EstateConfiguration();
        config.setBackfillEnabled(true);
        config.setUserAutoCreate(false);
        config.setBackfillMaxBatchSize(100);
        backfillService = new EstateBackfillService(config, backfillRepository, userIdentityResolutionService);
    }

    @Test
    void runBackfillBatch_whenNotSuperuser_throwsUnauthorized() {
        RequestInfo citizenReq = RequestInfo.builder()
                .userInfo(User.builder().uuid("u1").type("CITIZEN")
                        .roles(List.of(Role.builder().code("CITIZEN").build())).build())
                .build();

        assertThatThrownBy(() -> backfillService.runBackfillBatch(citizenReq, null, 10))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED);
    }

    @Test
    void runBackfillBatch_whenBackfillDisabled_throwsBackfillDisabled() {
        config.setBackfillEnabled(false);
        RequestInfo superuserReq = superuserRequest();

        assertThatThrownBy(() -> backfillService.runBackfillBatch(superuserReq, null, 10))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.BACKFILL_DISABLED);
    }

    @Test
    void runBackfillBatch_skipsAmbiguousMultiUserMobileMatches() {
        RequestInfo superuserReq = superuserRequest();
        BackfillAllotmentRow row1 = new BackfillAllotmentRow(
                "AL-1", "pg.citya", null, "9999999999", "Alice", null, null);
        BackfillAllotmentRow row2 = new BackfillAllotmentRow(
                "AL-2", "pg.citya", null, "8888888888", "Bob", null, null);

        when(backfillRepository.fetchBatch(null, 10)).thenReturn(List.of(row1, row2));
        when(userIdentityResolutionService.searchUserUuidsByMobile(superuserReq, "9999999999", "pg.citya"))
                .thenReturn(List.of("uuid-1", "uuid-2"));
        when(userIdentityResolutionService.searchUserUuidsByMobile(superuserReq, "8888888888", "pg.citya"))
                .thenReturn(List.of("uuid-bob"));
        when(backfillRepository.getRemainingCount()).thenReturn(0L);

        BackfillBatchResult result = backfillService.runBackfillBatch(superuserReq, null, 10);

        assertThat(result.processed()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.lastId()).isEqualTo("AL-2");
        verify(backfillRepository, never()).updateUserProfile("AL-1", "uuid-1");
        verify(backfillRepository).updateUserProfile("AL-2", "uuid-bob");
    }

    private RequestInfo superuserRequest() {
        return RequestInfo.builder()
                .userInfo(User.builder().uuid("su-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("SUPERUSER").build())).build())
                .build();
    }
}
