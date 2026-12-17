package org.upyog.family.notification.spi;

import org.upyog.family.notification.model.NotificationContext;

/**
 * Runs the trade-license notification sequence for any domain context:
 * resolve channels, render each template, then dispatch.
 */
public interface NotificationOrchestrator {

    /**
     * Sends every allowed channel. Failures in one channel are logged and do not stop the others.
     *
     * @param context transition to announce
     */
    void notify(NotificationContext context);
}
