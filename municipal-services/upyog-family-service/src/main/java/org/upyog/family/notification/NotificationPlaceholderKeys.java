package org.upyog.family.notification;

/**
 * Localization template placeholder tokens substituted into SMS, email, and user-event messages.
 */
public final class NotificationPlaceholderKeys {

    /** Family application number shown to the citizen. */
    public static final String APPLICATION_NUMBER = "APPLICATION_NUMBER";

    /** Business family identifier. */
    public static final String FAMILY_ID = "FAMILY_ID";

    /** Persisted workflow application status after the transition. */
    public static final String STATUS = "STATUS";

    /** Workflow action that triggered the notification. */
    public static final String ACTION = "ACTION";

    /** Tenant id of the family record. */
    public static final String TENANT = "TENANT";

    /** Citizen portal URL for the family summary (from {@code egov.usr.events.view.application.link}). */
    public static final String PORTAL_LINK = "PORTAL_LINK";

    /**
     * Download URL for the approved family certificate when {@code familyCertificateId} is set on an {@code APPROVED}
     * application (resolved via egov-filestore when the id is not already an HTTP URL).
     */
    public static final String CERTIFICATE_URL = "CERTIFICATE_URL";

    private NotificationPlaceholderKeys() {
    }
}