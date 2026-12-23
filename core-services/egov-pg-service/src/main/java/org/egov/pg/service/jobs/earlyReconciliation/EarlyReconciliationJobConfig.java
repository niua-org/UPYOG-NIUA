package org.egov.pg.service.jobs.earlyReconciliation;

import org.egov.pg.config.AppProperties;
import org.quartz.JobDetail;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.quartz.CronTriggerFactoryBean;
import org.springframework.scheduling.quartz.JobDetailFactoryBean;

/**
 * Scheduled to run frequent interval, configurable
 */
@Configuration
public class EarlyReconciliationJobConfig {

    private final AppProperties appProperties;

    public EarlyReconciliationJobConfig(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    @Bean
    @Primary
    JobDetailFactoryBean earlyReconciliationJobs() {
        JobDetailFactoryBean jobDetailFactory = new JobDetailFactoryBean();
        jobDetailFactory.setJobClass(EarlyReconciliationJob.class);
        jobDetailFactory.setGroup("status-update");
        jobDetailFactory.setDurability(true);
        return jobDetailFactory;
    }

    @Bean
    CronTriggerFactoryBean earlyReconciliationTrigger(JobDetail earlyReconciliationJob) {
        int runEvery = appProperties.getEarlyReconcileJobRunInterval();
        int runEveryHours = runEvery / 60;
        int runEveryMinutes = runEvery % 60;

        CronTriggerFactoryBean cronTriggerFactoryBean = new CronTriggerFactoryBean();
        cronTriggerFactoryBean.setJobDetail(earlyReconciliationJob);
        cronTriggerFactoryBean.setCronExpression("0 " + runEveryHours + "/" + runEveryMinutes + " * * * ?");
        cronTriggerFactoryBean.setGroup("status-update");
        return cronTriggerFactoryBean;
    }


}