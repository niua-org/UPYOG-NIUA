package org.upyog.family.notification.spi;

import org.upyog.family.notification.model.NotificationContext;

import java.util.Optional;

/**
 * Maps a domain-specific persisted event into a {@link NotificationContext} for the generic
 * notification pipeline. Each adopting service implements this interface at a single extension point.
 *
 * @param <T> type of the Kafka payload or domain request
 */
public interface NotificationContextMapper<T> {

    /**
     * Builds a notification context when the event represents a workflow transition that should be announced.
     *
     * @param event domain event from the service topic
     * @return context when the event should trigger notifications; empty when the event is ignored
     */
    Optional<NotificationContext> map(T event);
}