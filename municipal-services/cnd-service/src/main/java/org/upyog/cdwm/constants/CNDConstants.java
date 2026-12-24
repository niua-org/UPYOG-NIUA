package org.upyog.cdwm.constants;

/**
 * Shared constants, role codes, encryption types, and error codes for {@code cnd-service}.
 */
public class CNDConstants {

	private CNDConstants() {
	}

	public static final String BOOKING_CREATED = "Your Construction and Demolition application created successfully";

	public static final String BOOKING_DETAIL_FOUND = "Your Construction and Demolition application searched successfully";

	public static final String CITIZEN = "CITIZEN";
	
	public static final String CITIZEN_NAME = "Citizen";

	public static final String ENC_TYPE_NORMAL = "Normal";
	public static final String ERR_UNAUTHORIZED = "UNAUTHORIZED";
	public static final String ERR_UNAUTHORIZED_SEARCH = "UNAUTHORIZED_SEARCH";
	public static final String ERR_UNAUTHORIZED_UPDATE = "UNAUTHORIZED_UPDATE";
	public static final String ERR_UNAUTHORIZED_USER_UUID = "UNAUTHORIZED_USER_UUID";
	public static final String ERR_UNAUTHORIZED_ONBEHALF = "UNAUTHORIZED_ONBEHALF";
	public static final String ERR_INVALID_USER_UUID = "INVALID_USER_UUID";
	public static final String ERR_INVALID_ADDRESS_ID = "INVALID_ADDRESS_ID";
	public static final String ERR_INVALID_ADDRESS_OWNERSHIP = "INVALID_ADDRESS_OWNERSHIP";
	public static final String ERR_INVALID_BOOKING_CODE = "INVALID_BOOKING_CODE";
	public static final String ERR_INVALID_APPLICATION = "INVALID_APPLICATION";
	public static final String ERR_BACKFILL_DISABLED = "BACKFILL_DISABLED";
	public static final String ERR_ENCRYPTION = "ENCRYPTION_ERROR";
	public static final String ERR_DECRYPTION = "DECRYPTION_ERROR";

	public static final String APPLICATION_UPDATED = "Application Updated";

	public static final String ACTION_APPROVE = "APPROVE";
	
	public static final String ACTION_PAY = "PAY";

}
	