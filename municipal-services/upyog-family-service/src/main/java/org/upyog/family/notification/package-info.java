/**
 * Interface-driven notification flow for family workflow transitions.
 *
 * <p>The behaviour follows trade license: after a workflow action is persisted, the service
 * sends SMS, email, and an in-app user event. Which of those channels actually fire is the
 * intersection of configuration flags and the MDMS {@code Channel.channelList} master.</p>
 *
 * <p>Another service can reuse this package by copying everything except {@code family},
 * implementing a mapper from its own request to {@link org.upyog.family.notification.model.NotificationContext},
 * and supplying the same property keys plus MDMS and localization records.
 * Message codes are derived, not hardcoded:
 * {@code {prefix}.{action}.{status}} for SMS and user events, with {@code .email} appended for email.</p>
 */
package org.upyog.family.notification;
