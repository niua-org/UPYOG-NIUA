package org.upyog.family.notification.spi;

import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.RenderedNotice;

import java.util.List;

/**
 * Publishes already-rendered notices for a single channel.
 */
public interface NotificationChannel {

    /**
     * @return channel this implementation handles
     */
    NotificationChannelType type();

    /**
     * Publishes every notice that has the address this channel needs.
     *
     * @param context transition metadata (tenant, request info, links)
     * @param notices rendered recipient messages; never {@code null}
     */
    void dispatch(NotificationContext context, List<RenderedNotice> notices);
}
