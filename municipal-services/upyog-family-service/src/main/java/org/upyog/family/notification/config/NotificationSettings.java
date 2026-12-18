package org.upyog.family.notification.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Configuration and external-service dependencies for the notification flow.
 *
 * <p>Property names are stable so another service can copy this class unchanged.
 * Channel switches live here; per-action channel lists live in MDMS.</p>
 */
@Component
@Getter
@Setter
public class NotificationSettings {

    @Value("${notification.enabled}")
    private boolean enabled;

    @Value("${notification.sms.enabled}")
    private boolean smsEnabled;

    @Value("${notification.email.enabled}")
    private boolean emailEnabled;

    @Value("${notification.user.event.enabled}")
    private boolean userEventEnabled;

    @Value("${kafka.topics.notification.sms}")
    private String smsTopic;

    @Value("${kafka.topics.notification.email}")
    private String emailTopic;

    @Value("${egov.usr.events.create.topic}")
    private String userEventTopic;

    @Value("${egov.localization.host}")
    private String localizationHost;

    @Value("${egov.localization.context.path}")
    private String localizationContextPath;

    @Value("${egov.localization.search.endpoint}")
    private String localizationSearchEndpoint;

    @Value("${egov.localization.statelevel}")
    private boolean localizationStateLevel;

    @Value("${notification.localization.module}")
    private String localizationModule;

    @Value("${notification.localization.locale}")
    private String localizationLocale;

    @Value("${notification.localization.code.prefix}")
    private String localizationCodePrefix;

    @Value("${notification.localization.cache.ttl.millis}")
    private long localizationCacheTtlMillis;

    @Value("${egov.mdms.host}")
    private String mdmsHost;

    @Value("${egov.mdms.search.path}")
    private String mdmsSearchPath;

    @Value("${notification.mdms.channel.module}")
    private String mdmsChannelModule;

    @Value("${notification.mdms.channel.master}")
    private String mdmsChannelMaster;

    @Value("${notification.mdms.business.module}")
    private String businessModule;

    @Value("${notification.business.service}")
    private String businessService;

    @Value("${notification.mdms.fallback.to.config}")
    private boolean mdmsFallbackToConfig;

    @Value("${notification.mdms.channel.cache.ttl.millis}")
    private long mdmsCacheTtlMillis;

    @Value("${notification.ui.host}")
    private String uiHost;

    @Value("${egov.usr.events.view.application.triggers}")
    private String viewApplicationTriggers;

    @Value("${egov.usr.events.view.application.link}")
    private String viewApplicationLink;

    @Value("${egov.usr.events.view.application.code}")
    private String viewApplicationCode;

    @Value("${notification.event.type}")
    private String eventType;

    @Value("${notification.event.name}")
    private String eventName;

    @Value("${notification.event.postedBy}")
    private String eventPostedBy;

    @Value("${notification.email.default.subject}")
    private String defaultEmailSubject;
}
