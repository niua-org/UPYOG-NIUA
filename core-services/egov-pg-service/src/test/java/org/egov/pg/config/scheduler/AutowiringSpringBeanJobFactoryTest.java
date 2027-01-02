package org.egov.pg.config.scheduler;

import org.egov.pg.config.AppProperties;
import org.egov.pg.repository.TransactionRepository;
import org.egov.pg.service.TransactionService;
import org.egov.pg.service.jobs.dailyreconciliation.DailyReconciliationJob;
import org.egov.pg.service.jobs.earlyreconciliation.EarlyReconciliationJob;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobExecutionContext;
import org.quartz.spi.TriggerFiredBundle;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.context.ApplicationContext;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class AutowiringSpringBeanJobFactoryTest {

    @Mock
    private ApplicationContext applicationContext;

    @Test
    public void autowiresJobInstanceAfterCreation() throws Exception {
        AutowiringSpringBeanJobFactory factory = new AutowiringSpringBeanJobFactory();
        AutowireCapableBeanFactory beanFactory = mock(AutowireCapableBeanFactory.class);
        TestJob testJob = new TestJob();
        when(applicationContext.getAutowireCapableBeanFactory()).thenReturn(beanFactory);
        doReturn(testJob).when(beanFactory).createBean(TestJob.class);
        factory.setApplicationContext(applicationContext);

        TriggerFiredBundle bundle = new TriggerFiredBundle(
                JobBuilder.newJob(TestJob.class).withIdentity("testJob").build(),
                mock(org.quartz.spi.OperableTrigger.class),
                mock(org.quartz.Calendar.class),
                false,
                null,
                null,
                null,
                null);

        Object jobInstance = factory.createJobInstance(bundle);

        assertNotNull(jobInstance);
        verify(beanFactory).autowireBean(jobInstance);
    }

    @Test
    public void createJobInstanceForDailyReconciliationJobTest() throws Exception {
        assertJobInstanceCreatedAndAutowired(DailyReconciliationJob.class);
    }

    @Test
    public void createJobInstanceForEarlyReconciliationJobTest() throws Exception {
        assertJobInstanceCreatedAndAutowired(EarlyReconciliationJob.class);
    }

    private void assertJobInstanceCreatedAndAutowired(Class<? extends Job> jobClass) throws Exception {
        AutowiringSpringBeanJobFactory factory = new AutowiringSpringBeanJobFactory();
        AutowireCapableBeanFactory beanFactory = mock(AutowireCapableBeanFactory.class);
        Object jobBean = buildReconciliationJob(jobClass);
        when(applicationContext.getAutowireCapableBeanFactory()).thenReturn(beanFactory);
        doReturn(jobBean).when(beanFactory).createBean(any(Class.class));
        factory.setApplicationContext(applicationContext);

        TriggerFiredBundle bundle = new TriggerFiredBundle(
                JobBuilder.newJob(jobClass).withIdentity(jobClass.getSimpleName()).build(),
                mock(org.quartz.spi.OperableTrigger.class),
                mock(org.quartz.Calendar.class),
                false,
                null,
                null,
                null,
                null);

        Object jobInstance = factory.createJobInstance(bundle);
        assertNotNull(jobInstance);
        assertTrue(jobClass.isInstance(jobInstance));
        verify(beanFactory).autowireBean(jobInstance);
    }

    private Object buildReconciliationJob(Class<? extends Job> jobClass) {
        AppProperties appProperties = mock(AppProperties.class);
        TransactionService transactionService = mock(TransactionService.class);
        TransactionRepository transactionRepository = mock(TransactionRepository.class);
        if (DailyReconciliationJob.class.equals(jobClass)) {
            return new DailyReconciliationJob(appProperties, transactionService, transactionRepository);
        }
        if (EarlyReconciliationJob.class.equals(jobClass)) {
            return new EarlyReconciliationJob(appProperties, transactionService, transactionRepository);
        }
        throw new IllegalArgumentException("Unsupported job class: " + jobClass);
    }

    public static class TestJob implements Job {
        @Override
        public void execute(JobExecutionContext context) {
            // No-op: only used to verify Quartz job factory wiring in tests.
        }
    }
}