package org.upyog.tp.service;

/**
 * Service interface for processing and dispatching Tree Pruning notifications.
 */
public interface NotificationService {

    /**
     * Processes a booking or payment event and dispatches notifications (SMS, email, user events).
     *
     * @param request the booking or payment request payload
     * @param status  the current booking status triggering the notification
     */
    public void process(Object request, String status);
}
