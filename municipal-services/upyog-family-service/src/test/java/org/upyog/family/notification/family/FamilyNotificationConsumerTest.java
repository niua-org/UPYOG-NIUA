package org.upyog.family.notification.family;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.spi.NotificationOrchestrator;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyRequest;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FamilyNotificationConsumerTest {

    @Test
    void notifiesWhenMapperProducesAContext() throws Exception {
        FamilyNotificationMapper mapper = mock(FamilyNotificationMapper.class);
        NotificationOrchestrator orchestrator = mock(NotificationOrchestrator.class);
        NotificationSettings settings = new NotificationSettings();
        NotificationContext context = NotificationContext.builder().applicationNumber("FAM-APP-1").build();
        when(mapper.map(any(FamilyRequest.class))).thenReturn(Optional.of(context));

        FamilyNotificationConsumer consumer = new FamilyNotificationConsumer(
                new ObjectMapper(), mapper, orchestrator, settings);
        String payload = new ObjectMapper().writeValueAsString(FamilyRequest.builder()
                .family(Family.builder().familyId("FAM-1").tenantId("pg.citya").build())
                .build());

        consumer.onMessage(payload);

        verify(orchestrator).notify(context);
    }

    @Test
    void ignoresPayloadsThatAreNotWorkflowTransitions() {
        FamilyNotificationMapper mapper = mock(FamilyNotificationMapper.class);
        NotificationOrchestrator orchestrator = mock(NotificationOrchestrator.class);
        NotificationSettings settings = new NotificationSettings();
        when(mapper.map(any())).thenReturn(Optional.empty());

        FamilyNotificationConsumer consumer = new FamilyNotificationConsumer(
                new ObjectMapper(), mapper, orchestrator, settings);
        consumer.onMessage("{\"Family\":{\"familyId\":\"FAM-1\",\"tenantId\":\"pg.citya\"}}");

        verify(orchestrator, never()).notify(any());
    }
}