package org.egov.pg.service.jobs.earlyReconciliation;

import org.egov.pg.config.AppProperties;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Refund;
import org.egov.pg.models.Refund.RefundStatusEnum;
import org.egov.pg.repository.RefundRepository;
import org.egov.pg.service.RefundService;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.quartz.JobExecutionContext;

import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class EarlyRefundSchedulerTest {

    @Mock
    private AppProperties appProperties;
    @Mock
    private RefundRepository refundRepository;
    @Mock
    private RefundService refundService;
    @Mock
    private JobExecutionContext jobExecutionContext;

    private EarlyRefundScheduler scheduler;

    @Before
    public void setUp() {
        when(appProperties.getEarlyReconcileJobRunIntervalRefund()).thenReturn(30);
        when(appProperties.getEgovPgReconciliationSystemUserUuid()).thenReturn("uuid-refund");
        scheduler = new EarlyRefundScheduler();
        org.springframework.test.util.ReflectionTestUtils.setField(scheduler, "appProperties", appProperties);
        org.springframework.test.util.ReflectionTestUtils.setField(scheduler, "refundRepository", refundRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(scheduler, "refundService", refundService);
        scheduler.init();
    }

    @Test
    public void executeUpdatesPendingRefundsTest() {
        Refund pending = Refund.builder().refundId("RF-PEND").status(RefundStatusEnum.PENDING).build();
        when(refundRepository.fetchRefundTransactionsByTimeRange(any(), anyLong(), anyLong()))
                .thenReturn(Collections.singletonList(pending));
        when(refundService.updateRefundTransaction(any(), any())).thenReturn(Collections.singletonList(pending));

        scheduler.execute(jobExecutionContext);

        verify(refundService).updateRefundTransaction(any(),
                eq(Collections.singletonMap(PgConstants.PG_REFUND_TXN_IN_LABEL, "RF-PEND")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void executeRejectsNonPositiveIntervalTest() {
        when(appProperties.getEarlyReconcileJobRunIntervalRefund()).thenReturn(0);
        scheduler.execute(jobExecutionContext);
    }
}