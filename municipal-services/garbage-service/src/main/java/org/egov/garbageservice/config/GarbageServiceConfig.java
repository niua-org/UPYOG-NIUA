package org.egov.garbageservice.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Spring configuration properties bean holding application settings, external endpoints, Kafka topics, and MDMS configs.
 */
@Component
@Getter
@Setter
public class GarbageServiceConfig {

    @Value("${workflow.context.path}")
    public String workflowHost;

    @Value("${workflow.transition.path}")
    public String workflowEndpointTransition;

    @Value("${workflow.business.search}")
    public String workflowBusinessServiceSearchPath;

    @Value("${workflow.valid.action.search.path}")
    private String workflowValidActionSearchPath;

    @Value("${egov.billing.host}")
    public String billingHost;

    @Value("${egov.bill.endpoint.fetch}")
    public String fetchBillEndpoint;

    @Value("${egov.bill.endpoint.search}")
    public String searchBillEndpoint;

    @Value("${egov.cancel.bill.endpoint}")
    public String cancleBillEndpoint;

    @Value("${egov.update.bill.endpoint}")
    private String updateBillEndpoint;

    @Value("${egov.gc.business.service}")
    private String businessService;

    @Value("${egov.gc.module.name}")
    private String moduleName;

    @Value("${egov.demand.create.endpoint}")
    private String demandCreateEndpoint;

    @Value("${egov.demand.update.endpoint}")
    private String demandUpdateEndpoint;

    @Value("${egov.demand.search.endpoint}")
    private String demandSearchEndpoint;

    @Value("${kafka.topics.save.scheduler.log}")
    private String schedulerLogTopic;

    @Value("${kafka.topics.save.monthly.bill}")
    private String monthlyRentPaymentSaveTopic;

    @Value("${egov.mdms.host}")
    private String mdmsHost;

    @Value("${egov.mdms.search.endpoint}")
    private String mdmsSearchEndpoint;

    @Value("${egov.mdms.host}")
    private String mdmsServiceHostUrl;

    @Value("${kafka.topics.save.garbage}")
    private String saveGarbageApplicationTopic;

    @Value("${kafka.topics.update.garbage}")
    private String updateGarbageApplicationTopic;

    @Value("${kafka.topics.save.connection.log}")
    private String saveConnectionLogTopic;

    @Value("${kafka.topics.update.connection.log}")
    private String updateConnectionLogTopic;

    @Value("${kafka.topics.notification.sms}")
    private String notificationSmsTopic;

    @Value("${egov.user.host}")
    private String userServiceHostUrl;

    @Value("${egov.user.context.path}")
    private String userContextPath;

    @Value("${egov.user.v2.enabled:true}")
    private boolean userV2Enabled;

    @Value("${egov.user.v2.search.path}")
    private String userV2SearchPath;

    @Value("${egov.user.v2.create.path}")
    private String userV2CreatePath;

    @Value("${egov.user.v2.update.path}")
    private String userV2UpdatePath;

    @Value("${egov.pt.host}")
    private String ptHost;

    @Value("${egov.pt.search.endpoint}")
    private String ptSearchEndpoint;

    @Value("${egov.localization.host}")
    private String localizationHost;

    @Value("${egov.localization.context.path}")
    private String localizationContextPath;

    @Value("${egov.localization.search.endpoint}")
    private String localizationSearchEndpoint;

    @Value("${egov.localization.statelevel:true}")
    private Boolean isLocalizationStateLevel;

    // ==============================================================================
    // GROUPED WORKFLOW LIFECYCLE STATUSES & ACTIONS
    // ==============================================================================
    @Value("${gc.status.create}")
    private List<String> createStatuses;

    @Value("${gc.action.create}")
    private List<String> createActions;

    @Value("${gc.status.disconnection}")
    private List<String> disconnectionStatuses;

    @Value("${gc.action.disconnection}")
    private List<String> disconnectionActions;

    @Value("${gc.status.permanent.disconnection}")
    private List<String> permanentDisconnectionStatuses;

    @Value("${gc.action.permanent.disconnection}")
    private List<String> permanentDisconnectionActions;

    @Value("${gc.status.reconnection}")
    private List<String> reconnectionStatuses;

    @Value("${gc.action.reconnection}")
    private List<String> reconnectionActions;

    @Value("${gc.employee.roles}")
    private List<String> employeeRoles;
}
