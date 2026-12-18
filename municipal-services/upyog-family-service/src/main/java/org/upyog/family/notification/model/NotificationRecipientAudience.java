package org.upyog.family.notification.model;

/**
 * Whether a notification recipient is a citizen (family member) or an employee (for example a workflow assignee).
 */
public enum NotificationRecipientAudience {

    /** Citizen or family member receiving the notice. */
    CITIZEN,

    /** Employee user (approver, assignee, or other back-office actor). */
    EMPLOYEE
}