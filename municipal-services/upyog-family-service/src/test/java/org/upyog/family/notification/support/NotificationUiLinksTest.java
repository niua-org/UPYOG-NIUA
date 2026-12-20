package org.upyog.family.notification.support;

import org.junit.jupiter.api.Test;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class NotificationUiLinksTest {

    @Test
    void buildsFamilySummaryLinkWithoutMobileToken() {
        NotificationSettings settings = new NotificationSettings();
        settings.setUiHost("https://staging.example.org/");
        settings.setViewApplicationLink("upyog-ui/citizen/family/family-summary/$familyId");

        NotificationContext context = NotificationContext.builder()
                .referenceId("FAM-42")
                .applicationNumber("APP-1")
                .tenantId("pg.citya")
                .build();

        String link = NotificationUiLinks.resolveViewLink(settings, settings.getViewApplicationLink(), context);
        assertEquals("https://staging.example.org/upyog-ui/citizen/family/family-summary/FAM-42", link);
        assertFalse(link.contains("mobile"));
    }
}