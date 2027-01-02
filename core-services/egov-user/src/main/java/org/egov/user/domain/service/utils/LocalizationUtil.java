package org.egov.user.domain.service.utils;

import com.jayway.jsonpath.JsonPath;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
public class LocalizationUtil {

    private final RestTemplate restTemplate;
    private final String localizationServiceHost;
    private final String localizationServiceSearchPath;
    private final String tenantId;
    private final String module;
    private final String defaultLocale;

    public LocalizationUtil(
            RestTemplate restTemplate,
            @Value("${egov.localization.host}") String localizationServiceHost,
            @Value("${egov.localization.search.endpoint}") String localizationServiceSearchPath,
            @Value("${state.level.tenant.id}") String tenantId,
            @Value("${egov.localization.module}") String module,
            @Value("${egov.localization.default.locale}") String defaultLocale) {
        this.restTemplate = restTemplate;
        this.localizationServiceHost = localizationServiceHost;
        this.localizationServiceSearchPath = localizationServiceSearchPath;
        this.tenantId = tenantId;
        this.module = module;
        this.defaultLocale = defaultLocale;
    }

    public String getLocalizedMessage(String code, String locale, RequestInfo requestInfo) {
        if(locale == null)
            locale = defaultLocale;
        String uri = getUri(locale);
        Object responseobj = restTemplate.postForObject(uri, requestInfo, Map.class);
        Object object = JsonPath.read(responseobj,
                "$.messages[?(@.code==\"" + code + "\")].message");
        List<String> messages = (ArrayList<String>) object;
        String message = messages.get(0);
        return message;
    }

    String getUri(String locale) {
        return localizationServiceHost + localizationServiceSearchPath + "?locale=" + locale + "&tenantId=" + tenantId + "&module=" + module;
    }

}