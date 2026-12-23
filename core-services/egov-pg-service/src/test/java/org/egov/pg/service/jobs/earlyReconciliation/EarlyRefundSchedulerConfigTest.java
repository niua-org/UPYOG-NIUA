package org.egov.pg.service.jobs.earlyReconciliation;

import org.egov.pg.AppPropertiesEnvironment;
import org.egov.pg.config.AppProperties;
import org.junit.Test;
import org.quartz.JobDetail;
import org.springframework.scheduling.quartz.CronTriggerFactoryBean;
import org.springframework.scheduling.quartz.JobDetailFactoryBean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class EarlyRefundSchedulerConfigTest {

    @Test
    public void beansAreCreatedTest() throws Exception {
        AppProperties props = new AppProperties(AppPropertiesEnvironment.create());
        EarlyRefundSchedulerConfig config = new EarlyRefundSchedulerConfig();
        org.springframework.test.util.ReflectionTestUtils.setField(config, "appProperties", props);

        JobDetailFactoryBean jobDetailFactoryBean = config.refundStatusJob();
        jobDetailFactoryBean.afterPropertiesSet();
        JobDetail jobDetail = jobDetailFactoryBean.getObject();
        assertNotNull(jobDetail);
        assertEquals(EarlyRefundScheduler.class, jobDetail.getJobClass());

        CronTriggerFactoryBean triggerFactoryBean = config.earlyRefundCronTrigger(jobDetail);
        triggerFactoryBean.afterPropertiesSet();
        assertNotNull(triggerFactoryBean.getObject());
    }
}