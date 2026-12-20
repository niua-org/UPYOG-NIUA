package org.upyog.family.notification.policy;

import org.junit.jupiter.api.Test;
import org.upyog.family.notification.model.NotificationChannelType;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelSelectionTest {

    @Test
    void combineHandlesEmptyConfiguredSet() {
        Set<NotificationChannelType> combined = MdmsChannelCatalog.combine(
                Set.of(), ChannelSelection.unavailable(), true);
        assertTrue(combined.isEmpty());
    }

    @Test
    void selectedAcceptsEmptyImmutableSet() {
        ChannelSelection selection = ChannelSelection.selected(Set.of());
        assertTrue(selection.getChannels().isEmpty());
        assertTrue(MdmsChannelCatalog.combine(EnumSet.allOf(NotificationChannelType.class), selection, true).isEmpty());
    }
}