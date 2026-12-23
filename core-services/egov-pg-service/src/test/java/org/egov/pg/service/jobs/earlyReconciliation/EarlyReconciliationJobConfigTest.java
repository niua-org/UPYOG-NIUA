package org.egov.pg.service.jobs.earlyReconciliation;

import org.egov.pg.AppPropertiesEnvironment;
import org.egov.pg.config.AppProperties;
import org.junit.Before;
import org.junit.Test;
import org.quartz.JobDetail;
import org.springframework.scheduling.quartz.CronTriggerFactoryBean;
import org.springframework.scheduling.quartz.JobDetailFactoryBean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class EarlyReconciliationJobConfigTest {

    private EarlyReconciliationJobConfig config;

    @Before
    public void setUp() {
        config = new EarlyReconciliationJobConfig(new AppProperties(AppPropertiesEnvironment.create()));
    }

    @Test
    public void earlyReconciliationJobsBeanIsConfigured() {
        JobDetailFactoryBean jobDetailFactoryBean = config.earlyReconciliationJobs();
        jobDetailFactoryBean.afterPropertiesSet();

        assertNotNull(jobDetailFactoryBean.getObject());
        assertEquals(EarlyReconciliationJob.class, jobDetailFactoryBean.getObject().getJobClass());
    }

    @Test
    public void earlyReconciliationTriggerUsesIntervalFromProperties() throws Exception {
        JobDetailFactoryBean jobDetailFactoryBean = config.earlyReconciliationJobs();
        jobDetailFactoryBean.afterPropertiesSet();
        JobDetail jobDetail = jobDetailFactoryBean.getObject();

        CronTriggerFactoryBean triggerFactoryBean = config.earlyReconciliationTrigger(jobDetail);
        triggerFactoryBean.afterPropertiesSet();

        assertEquals("0 0/15 * * * ?", triggerFactoryBean.getObject().getCronExpression());
    }
}