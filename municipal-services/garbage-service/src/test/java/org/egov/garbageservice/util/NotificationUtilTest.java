package org.egov.garbageservice.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.ServiceRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationUtilTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private GarbageServiceConfig config;

    private NotificationUtil notificationUtil;

    @BeforeEach
    void setUp() {
        notificationUtil = new NotificationUtil(serviceRequestRepository, config, new ObjectMapper());
    }

    @Test
    void resolveLocale_whenMsgIdHasLocale_returnsLocale() {
        RequestInfo requestInfo = RequestInfo.builder().msgId("123|hi_IN").build();

        assertThat(notificationUtil.resolveLocale(requestInfo)).isEqualTo("hi_IN");
    }

    @Test
    void resolveLocale_whenMsgIdMissing_returnsNull() {
        assertThat(notificationUtil.resolveLocale(null)).isNull();
        assertThat(notificationUtil.resolveLocale(RequestInfo.builder().msgId("123").build())).isNull();
    }

    @Test
    void getMessageTemplate_whenCodePresent_returnsMessage() {
        String localizationJson = "{\"messages\":[{\"code\":\"GC_NOTIF_APPROVE\",\"message\":\"Approved {APP_NO}\"}]}";

        String template = notificationUtil.getMessageTemplate(GrbgConstants.NOTIF_APPROVE, localizationJson);

        assertThat(template).isEqualTo("Approved {APP_NO}");
    }

    @Test
    void getMessageTemplate_whenCodeMissing_returnsNull() {
        String localizationJson = "{\"messages\":[{\"code\":\"OTHER\",\"message\":\"x\"}]}";

        assertThat(notificationUtil.getMessageTemplate(GrbgConstants.NOTIF_APPROVE, localizationJson)).isNull();
    }

    @Test
    void replacePlaceholders_replacesKnownKeys() {
        String result = notificationUtil.replacePlaceholders(
                "Dear {OWNER_NAME}, app {APP_NO}",
                Map.of(GrbgConstants.PH_OWNER_NAME, "Nikhil", GrbgConstants.PH_APP_NO, "GC-1"));

        assertThat(result).isEqualTo("Dear Nikhil, app GC-1");
    }

    @Test
    void getLocalizationMessages_whenLocalePresent_callsLocalizationWithHiIn() {
        when(config.getIsLocalizationStateLevel()).thenReturn(true);
        when(config.getLocalizationHost()).thenReturn("http://localhost:8089");
        when(config.getLocalizationContextPath()).thenReturn("/localization/messages/v1/");
        when(config.getLocalizationSearchEndpoint()).thenReturn("_search");

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("messages", List.of(Map.of("code", "GC_NOTIF_APPROVE", "message", "ok")));
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(Optional.of(response));

        RequestInfo requestInfo = RequestInfo.builder().msgId("1|hi_IN").build();
        String messages = notificationUtil.getLocalizationMessages("pg.citya", requestInfo);

        assertThat(messages).contains("GC_NOTIF_APPROVE");

        ArgumentCaptor<StringBuilder> uriCaptor = ArgumentCaptor.forClass(StringBuilder.class);
        verify(serviceRequestRepository).fetchResult(uriCaptor.capture(), eq(requestInfo));
        assertThat(uriCaptor.getValue().toString())
                .contains("locale=hi_IN")
                .contains("tenantId=pg")
                .contains("module=rainmaker-gc");
    }

    @Test
    void getLocalizationMessages_whenLocaleMissing_returnsNull() {
        assertThat(notificationUtil.getLocalizationMessages("pg.citya", RequestInfo.builder().build())).isNull();
    }
}
