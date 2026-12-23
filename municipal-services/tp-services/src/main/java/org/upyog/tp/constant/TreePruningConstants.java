package org.upyog.tp.constant;

/**
 * Constants used across the Tree Pruning Services module, including workflow statuses, role codes, and response messages.
 */
public class TreePruningConstants {

    private TreePruningConstants() {
    }
    public static final String TP_BOOKING_CREATED = "Your Tree Pruning booking created successfully";

    public static final String TP_BOOKING_DETAIL_FOUND = "Your Tree Pruning booking searched successfully";

    public static final String CITIZEN = "CITIZEN";

    public static final String EMPLOYEE = "EMPLOYEE";

    public static final String SUPERUSER = "SUPERUSER";

    public static final String CITIZEN_NAME = "Citizen";

    public static final String ENCRYPTED_EMAIL_ID = "encryptedEmailId";

    public static final String ENCRYPTED_ALTERNATE_NUMBER = "encryptedAlternateNumber";

    public static final String ENCRYPTION_TYPE_NORMAL = "Normal";

    public static final String STATUS_INACTIVE = "INACTIVE";

    public static final String DUPLICATE_ADDRESS = "DUPLICATE_ADDRESS";

    public static final String UNAUTHORIZED = "UNAUTHORIZED";

    public static final String UNAUTHORIZED_ROLE = "UNAUTHORIZED_ROLE";

    public static final String UNAUTHORIZED_USER_UUID = "UNAUTHORIZED_USER_UUID";

    public static final String UNAUTHORIZED_SEARCH = "UNAUTHORIZED_SEARCH";

    public static final String UNAUTHORIZED_UPDATE = "UNAUTHORIZED_UPDATE";

    public static final String INVALID_USER_UUID = "INVALID_USER_UUID";

    public static final String INVALID_ADDRESS_ID = "INVALID_ADDRESS_ID";

    public static final String INVALID_APPLICANT = "INVALID_APPLICANT";

    public static final String INVALID_SEARCH_CRITERIA = "INVALID_SEARCH_CRITERIA";

    public static final String USER_CREATE_ERROR = "USER_CREATE_ERROR";

    public static final String ADDRESS_CREATE_ERROR = "ADDRESS_CREATE_ERROR";

    public static final String ENCRYPTION_ERROR = "ENCRYPTION_ERROR";

    public static final String DECRYPTION_ERROR = "DECRYPTION_ERROR";

    public static final String EXTERNAL_SERVICE_ERROR = "EXTERNAL_SERVICE_ERROR";

    public static final String BACKFILL_DISABLED = "BACKFILL_DISABLED";

    public static final String INVALID_DATE = "INVALID_DATE";

    public static final String INVALID_DATE_FORMAT = "INVALID_DATE_FORMAT";

    public static final String INVALID_BOOKING_CODE = "INVALID_BOOKING_CODE";

    public static final String UPDATE_FAILED = "UPDATE_FAILED";

    public static final String FEE_NOT_FOUND = "FEE_NOT_FOUND";

    public static final String FEE_NOT_AVAILABLE = "FEE_NOT_AVAILABLE";

    public static final String APPLICANT_UUID_NULL = "APPLICANT_UUID_NULL";

    public static final String ADDRESS_CREATION_FAILED = "ADDRESS_CREATION_FAILED";

    public static final String IDGEN_ERROR = "IDGEN_ERROR";

    public static final String IDGEN_ERROR_SPACE = "IDGEN ERROR";

    public static final String INVALID_USER_RESPONSE = "INVALID USER RESPONSE";

    public static final String ILLEGAL_ARGUMENT_EXCEPTION = "IllegalArgumentException";

    public static final String UG_RS_LOCALE_ERROR = "UG_RS_LOCALE_ERROR";

    public static final String RS_APPLICANT_DETAIL_ENCRYPTION_KEY = "RSApplicantDetail";

    public static final String RS_APPLICANT_DETAIL_PLAIN_DECRYPTION_KEY = "RSApplicantDetailDecrypDisabled";

    public static final String RS_APPLICANT_DETAIL_PLAIN_DECRYPTION_PURPOSE = "RSApplicantDetailDecryptionDisabled";

    public static final String APPLICATION_UPDATED = "Your Tree Pruning booking update successfully";

    public static final String ACTION_APPROVE = "APPROVE";

    public static final String MESSAGE_TEXT = "MESSAGE_TEXT";

    public static final String ACTION_PAY = "PAY";

    public static final String INVALID_APPLICATION = "INVALID APPLICATION";

    public static final String REQUEST_SERVICE_MODULE_NAME = "request-service";

    public static final String MDMS_MODULE_NAME = "Request-Service";

    public static final String MDMS_TREE_PRUNING_CALCULATION_TYPE = "TreePruningCalculationType";

    public static final String INVALID_TENANT_ID_MDMS_KEY = "INVALID TENANTID";

    public static final String INVALID_TENANT_ID_MDMS_MSG = "No data found for this tenentID";

    public static final String CHANNEL_NAME_SMS = "SMS";

    public static final String CHANNEL_NAME_EVENT = "EVENT";

    public static final String CHANNEL_NAME_EMAIL = "EMAIL";

    public static final String MODULE = "module";

    public static final String ACTION = "action";

    public static final String CHANNEL_LIST = "channelList";

    public static final String CHANNEL = "Channel";

    public static final String LOCALIZATION_CODES_JSONPATH = "$.messages.*.code";

    public static final String LOCALIZATION_MSGS_JSONPATH = "$.messages.*.message";

    public static final String USREVENTS_EVENT_TYPE = "SYSTEMGENERATED";

    public static final String USREVENTS_EVENT_NAME = "Request-Service";

    public static final String USREVENTS_EVENT_POSTEDBY = "SYSTEM-RS";

    public static final String NOTIFICATION_LOCALE = "en_IN";

    public static final String NOTIFICATION_MODULE_NAME = "rainmaker-rs";

    public static final String NOTIFICATION_OWNERNAME = "{OWNER_NAME}";

    public static final String NOTIFICATION_EMAIL = "{EMAIL_ID}";

    public static final String NOTIFICATION_STATUS = "{STATUS}";

    public static final String NOTIFICATION_APPLY = "tp.en.counter.submit";

    public static final String NOTIFICATION_VEFIFY = "tp.en.counter.verify";

    public static final String NOTIFICATION_EXECUTE = "tp.en.counter.execute";

    public static final String NOTIFICATION_REJECT = "tp.en.counter.reject";

    public static final String NOTIFICATION_APPROVED = "tp.en.counter.approved";

    public static final String NOTIFICATION_TREEPRUNINGBOOKED = "tp.en.counter.treepruningbooked";

}
