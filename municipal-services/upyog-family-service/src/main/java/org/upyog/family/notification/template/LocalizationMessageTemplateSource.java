package org.upyog.family.notification.template;

import com.jayway.jsonpath.JsonPath;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.spi.MessageTemplateSource;
import org.upyog.family.persistence.repository.ServiceRequestRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads localization messages for the configured module and resolves a code of the form
 * {@code {prefix}.{action}.{status}}, appending {@code .email} for the email channel.
 * SMS and user events share the base code, as they do in trade license.
 */
@Component
@Slf4j
public class LocalizationMessageTemplateSource implements MessageTemplateSource {

    private final ServiceRequestRepository serviceRequestRepository;
    private final NotificationSettings settings;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public LocalizationMessageTemplateSource(ServiceRequestRepository serviceRequestRepository,
                                             NotificationSettings settings,
                                             ObjectMapper objectMapper) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.settings = settings;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<String> template(NotificationContext context, NotificationChannelType channel) {
        if (context == null || channel == null) {
            return Optional.empty();
        }
        String messages = messagesFor(context);
        if (StringUtils.isBlank(messages)) {
            return Optional.empty();
        }
        return readCode(messages, codeFor(context, channel));
    }

    /**
     * @return localization code for this transition and channel
     */
    public String codeFor(NotificationContext context, NotificationChannelType channel) {
        String action = StringUtils.defaultString(context.getAction()).toLowerCase(Locale.ROOT);
        String status = StringUtils.defaultString(context.getApplicationStatus()).toLowerCase(Locale.ROOT);
        String code = settings.getLocalizationCodePrefix() + "." + action + "." + status;
        if (channel == NotificationChannelType.EMAIL) {
            code = code + ".email";
        }
        return code;
    }

    private Optional<String> readCode(String messages, String code) {
        String path = "$..messages[?(@.code==\"" + code + "\")].message";
        try {
            Object messageObj = JsonPath.parse(messages).read(path);
            if (messageObj instanceof ArrayList<?> list && !list.isEmpty() && list.get(0) != null) {
                String message = String.valueOf(list.get(0));
                return StringUtils.isBlank(message) ? Optional.empty() : Optional.of(message);
            }
        } catch (Exception ex) {
            log.warn("[FAMILY-NOTIFICATION] Localization code {} was not found", code);
        }
        return Optional.empty();
    }

    private String messagesFor(NotificationContext context) {
        String locale = locale(context.getRequestInfo());
        String tenantId = localizationTenant(context.getTenantId());
        String cacheKey = tenantId + "|" + locale + "|" + settings.getLocalizationModule();
        CacheEntry cached = cache.get(cacheKey);
        if (cached != null && !cached.isExpired(settings.getLocalizationCacheTtlMillis())) {
            return cached.payload;
        }
        try {
            StringBuilder uri = new StringBuilder();
            uri.append(settings.getLocalizationHost())
                    .append(settings.getLocalizationContextPath())
                    .append(settings.getLocalizationSearchEndpoint())
                    .append("?locale=").append(locale)
                    .append("&tenantId=").append(tenantId)
                    .append("&module=").append(settings.getLocalizationModule());
            Object response = serviceRequestRepository.fetchResult(uri.toString(), context.getRequestInfo());
            if (response == null) {
                return null;
            }
            String json = objectMapper.writeValueAsString(response);
            cache.put(cacheKey, new CacheEntry(json, System.currentTimeMillis()));
            return json;
        } catch (Exception ex) {
            log.warn("[FAMILY-NOTIFICATION] Localization search failed for tenant {}: {}",
                    tenantId, ex.getMessage());
            return null;
        }
    }

    private String locale(RequestInfo requestInfo) {
        if (requestInfo != null && StringUtils.isNotBlank(requestInfo.getMsgId())) {
            String[] parts = requestInfo.getMsgId().split("\\|");
            if (parts.length >= 2 && StringUtils.isNotBlank(parts[1])) {
                return parts[1];
            }
        }
        return settings.getLocalizationLocale();
    }

    private String localizationTenant(String tenantId) {
        if (!settings.isLocalizationStateLevel() || StringUtils.isBlank(tenantId) || !tenantId.contains(".")) {
            return tenantId;
        }
        return tenantId.substring(0, tenantId.indexOf('.'));
    }

    private static final class CacheEntry {
        private final String payload;
        private final long storedAt;

        private CacheEntry(String payload, long storedAt) {
            this.payload = payload;
            this.storedAt = storedAt;
        }

        private boolean isExpired(long ttlMillis) {
            return ttlMillis >= 0 && (System.currentTimeMillis() - storedAt) > ttlMillis;
        }
    }
}
