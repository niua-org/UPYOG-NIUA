package org.egov.garbageservice.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.ServiceRequestRepository;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/**
 * Fetches GC SMS templates from egov-localization for the request locale (en_IN / hi_IN).
 */
@Component
@Slf4j
public class NotificationUtil {

    private final ServiceRequestRepository serviceRequestRepository;
    private final GarbageServiceConfig config;
    private final ObjectMapper objectMapper;

    public NotificationUtil(ServiceRequestRepository serviceRequestRepository,
                            GarbageServiceConfig config,
                            ObjectMapper objectMapper) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.config = config;
        this.objectMapper = objectMapper;
    }

    /**
     * Locale from RequestInfo.msgId ({@code ts|locale}). Returns null when missing.
     */
    public String resolveLocale(RequestInfo requestInfo) {
        if (requestInfo == null || StringUtils.isBlank(requestInfo.getMsgId())) {
            return null;
        }
        String[] parts = requestInfo.getMsgId().split("\\|");
        if (parts.length >= 2 && StringUtils.isNotBlank(parts[1])) {
            return parts[1].trim();
        }
        return null;
    }

    /**
     * Loads localization messages for the request locale.
     */
    public String getLocalizationMessages(String tenantId, RequestInfo requestInfo) {
        String locale = resolveLocale(requestInfo);
        if (StringUtils.isBlank(locale) || StringUtils.isBlank(tenantId) || requestInfo == null) {
            log.warn("Skipping localization fetch: locale, tenantId, or RequestInfo missing");
            return null;
        }
        Optional<Object> response = serviceRequestRepository.fetchResult(buildUri(tenantId, locale), requestInfo);
        if (response.isEmpty() || response.get() == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(response.get());
        } catch (Exception e) {
            log.warn("Failed to serialize localization response: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Returns the message for {@code code} from a localization response JSON string.
     */
    public String getMessageTemplate(String code, String localizationMessages) {
        if (StringUtils.isBlank(code) || StringUtils.isBlank(localizationMessages)) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(localizationMessages);
            JsonNode messages = root.path("messages");
            if (!messages.isArray()) {
                return null;
            }
            for (JsonNode node : messages) {
                if (code.equalsIgnoreCase(node.path("code").asText(null))) {
                    String message = node.path("message").asText(null);
                    return StringUtils.isNotBlank(message) ? message : null;
                }
            }
        } catch (Exception e) {
            log.warn("Failed to read localization code {}: {}", code, e.getMessage());
        }
        return null;
    }

    /**
     * Replaces {@code {KEY}} placeholders in the template.
     */
    public String replacePlaceholders(String template, Map<String, String> values) {
        if (StringUtils.isBlank(template) || values == null || values.isEmpty()) {
            return template;
        }
        String result = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue() != null ? entry.getValue() : "");
        }
        return result;
    }

    private StringBuilder buildUri(String tenantId, String locale) {
        String resolvedTenant = tenantId;
        if (Boolean.TRUE.equals(config.getIsLocalizationStateLevel()) && StringUtils.isNotBlank(tenantId)) {
            resolvedTenant = tenantId.split("\\.")[0];
        }
        return new StringBuilder()
                .append(config.getLocalizationHost())
                .append(config.getLocalizationContextPath())
                .append(config.getLocalizationSearchEndpoint())
                .append("?locale=").append(locale)
                .append("&tenantId=").append(resolvedTenant)
                .append("&module=").append(GrbgConstants.NOTIFICATION_MODULE);
    }
}
