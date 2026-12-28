package org.upyog.family.notification.policy;

import org.junit.jupiter.api.Test;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.persistence.repository.ServiceRequestRepository;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MdmsChannelCatalogTest {

    @Test
    void fallsBackToConfigWhenMasterIsMissing() {
        Set<NotificationChannelType> configured = EnumSet.of(NotificationChannelType.SMS, NotificationChannelType.EMAIL);
        Set<NotificationChannelType> combined = MdmsChannelCatalog.combine(
                configured, ChannelSelection.unavailable(), true);
        assertEquals(configured, combined);
    }

    @Test
    void sendsNothingWhenModuleIsConfiguredButActionIsNotListed() {
        Set<NotificationChannelType> configured = EnumSet.allOf(NotificationChannelType.class);
        ChannelSelection selection = ChannelSelection.selected(EnumSet.noneOf(NotificationChannelType.class));
        Set<NotificationChannelType> combined = MdmsChannelCatalog.combine(configured, selection, true);
        assertTrue(combined.isEmpty());
    }

    @Test
    void intersectsConfigFlagsWithMdmsChannels() {
        Set<NotificationChannelType> configured = EnumSet.of(NotificationChannelType.SMS, NotificationChannelType.EVENT);
        ChannelSelection selection = ChannelSelection.selected(
                EnumSet.of(NotificationChannelType.SMS, NotificationChannelType.EMAIL));
        Set<NotificationChannelType> combined = MdmsChannelCatalog.combine(configured, selection, false);
        assertEquals(EnumSet.of(NotificationChannelType.SMS), combined);
    }

    @Test
    void readsChannelListForModuleAndAction() {
        ServiceRequestRepository repository = mock(ServiceRequestRepository.class);
        NotificationSettings settings = settings();
        Map<String, Object> response = Map.of(
                "MdmsRes", Map.of(
                        "Channel", Map.of(
                                "channelList", List.of(
                                        Map.of(
                                                "module", "family-service",
                                                "businessService", "family-service",
                                                "action", "APPLY",
                                                "channelNames", List.of("SMS", "EMAIL", "USEREVENT")),
                                        Map.of(
                                                "module", "tl-services",
                                                "action", "APPLY",
                                                "channelNames", List.of("SMS"))))));
        when(repository.fetchResult(contains("/egov-mdms-service/v1/_search"), any())).thenReturn(response);

        MdmsChannelCatalog catalog = new MdmsChannelCatalog(repository, settings);
        ChannelSelection selection = catalog.select(NotificationContext.builder()
                .tenantId("pg.citya")
                .moduleCode("family-service")
                .businessService("family-service")
                .action("APPLY")
                .build());

        assertTrue(selection.isMasterAvailable());
        assertTrue(selection.isModuleConfigured());
        assertEquals(EnumSet.of(NotificationChannelType.SMS, NotificationChannelType.EMAIL, NotificationChannelType.EVENT),
                selection.getChannels());
    }

    @Test
    void moduleAbsentWhenOnlyOtherModulesArePresent() {
        ServiceRequestRepository repository = mock(ServiceRequestRepository.class);
        when(repository.fetchResult(anyString(), any())).thenReturn(Map.of(
                "MdmsRes", Map.of(
                        "Channel", Map.of(
                                "channelList", List.of(
                                        Map.of("module", "tl-services", "action", "APPLY",
                                                "channelNames", List.of("SMS")))))));

        ChannelSelection selection = new MdmsChannelCatalog(repository, settings()).select(NotificationContext.builder()
                .tenantId("pg")
                .moduleCode("family-service")
                .action("APPLY")
                .build());

        assertTrue(selection.isMasterAvailable());
        assertFalse(selection.isModuleConfigured());
    }

    private static NotificationSettings settings() {
        NotificationSettings settings = new NotificationSettings();
        settings.setMdmsHost("http://localhost:8084");
        settings.setMdmsSearchPath("/egov-mdms-service/v1/_search");
        settings.setMdmsChannelModule("Channel");
        settings.setMdmsChannelMaster("channelList");
        settings.setMdmsCacheTtlMillis(300000);
        return settings;
    }
}
