package upyog.notification.config;

import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Externalized configuration properties for MDMS-driven and localization-backed estate notifications.
 */
@Data
@Component
public class NotificationProperties {

    @Value("${upyog.notification.enabled}")
    private boolean enabled;

    @Value("${est.module.name}")
    private String moduleName;

    @Value("${egov.mdms.host}")
    private String mdmsHost;

    @Value("${egov.mdms.search.endpoint}")
    private String mdmsEndPoint;

    @Value("${upyog.notification.mdms.config.module}")
    private String mdmsConfigModule;

    @Value("${upyog.notification.mdms.config.master}")
    private String mdmsConfigMaster;

    /** MDMS config cache TTL in milliseconds. */
    @Value("${upyog.notification.config.cache.ttl.ms}")
    private long configCacheTtlMs;

    /** When true, message text is read from MDMS notificationConfig.messages. */
    @Value("${upyog.notification.messages.from-mdms}")
    private boolean mdmsMessagesEnabled;

    /** When true, missing MDMS templates fall back to localization service. */
    @Value("${upyog.notification.messages.localization-fallback}")
    private boolean localizationFallbackEnabled;

    @Value("${egov.localization.host}")
    private String localizationHost;

    @Value("${egov.localization.context.path}")
    private String localizationContextPath;

    @Value("${egov.localization.search.endpoint}")
    private String localizationSearchEndpoint;

    @Value("${egov.localization.statelevel}")
    private boolean localizationStateLevel;

    @Value("${upyog.notification.default-locale}")
    private String defaultLocale;

    @Value("${egov.sms.notification.topic}")
    private String smsTopic;

    @Value("${kafka.topics.notification.email}")
    private String emailTopic;

    @Value("${kafka.topics.notification.event}")
    private String eventTopic;

    @Value("${upyog.notification.generic.topic}")
    private String genericNotificationTopic;
}
