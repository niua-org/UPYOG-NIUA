package org.upyog.rs.enums;

/**
 * Enumeration of initial booking statuses used by the Request Service.
 */
@SuppressWarnings("java:S6548")
public enum RequestServiceStatus {
	/** Initial status assigned when a booking is created. */
	BOOKING_CREATED;
	
	String status;
	
	/**
	 * Returns the status string associated with this enum constant.
	 *
	 * @return status string, or {@code null} if not explicitly set
	 */
	public String getStatus() {
		return status;
	}

}
