package org.upyog.family.notification.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * One recipient paired with the message already rendered for them.
 */
@Getter
@RequiredArgsConstructor
public class RenderedNotice {

    private final NotificationRecipient recipient;
    private final String message;
}
