package org.egov.pg.service.jobs.dailyReconciliation;

import org.junit.Test;
import org.quartz.JobDetail;
import org.springframework.scheduling.quartz.CronTriggerFactoryBean;
import org.springframework.scheduling.quartz.JobDetailFactoryBean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class DailyReconciliationJobConfigTest {

    private final DailyReconciliationJobConfig config = new DailyReconciliationJobConfig();

    @Test
    public void processStatusUpdateJobBeanIsConfigured() {
        JobDetailFactoryBean jobDetailFactoryBean = config.processStatusUpdateJob();
        jobDetailFactoryBean.afterPropertiesSet();

        assertNotNull(jobDetailFactoryBean.getObject());
        assertEquals(DailyReconciliationJob.class, jobDetailFactoryBean.getObject().getJobClass());
    }

    @Test
    public void processStatusUpdateTriggerUsesExpectedCron() throws Exception {
        JobDetailFactoryBean jobDetailFactoryBean = config.processStatusUpdateJob();
        jobDetailFactoryBean.afterPropertiesSet();
        JobDetail jobDetail = jobDetailFactoryBean.getObject();

        CronTriggerFactoryBean triggerFactoryBean = config.processStatusUpdateTrigger(jobDetail);
        triggerFactoryBean.afterPropertiesSet();

        assertEquals("0 0 0,12 * * ?", triggerFactoryBean.getObject().getCronExpression());
    }
}