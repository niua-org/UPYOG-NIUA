package org.upyog.tp.enums;

/**
 * Enumeration of lifecycle statuses for a Tree Pruning booking.
 */
@SuppressWarnings("java:S6548")
public enum TreePruningStatus {
    BOOKING_CREATED;

    String status;

    /**
     * Returns the status label associated with this enum constant.
     *
     * @return the status string
     */
    public String getStatus() {
        return status;
    }
}
