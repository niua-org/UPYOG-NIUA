package upyog.config;


import org.springframework.stereotype.Component;


/**
 * Shared constants, status values, encryption keys, and error codes for estate-management.
 */
@Component
public class ServiceConstants {

    public static final String EXTERNAL_SERVICE_EXCEPTION = "External Service threw an Exception: ";
    public static final String SEARCHER_SERVICE_EXCEPTION = "Exception while fetching from searcher: ";

    public static final String IDGEN_ERROR = "IDGEN ERROR";
    public static final String NO_IDS_FOUND_ERROR = "No ids returned from idgen Service";

    public static final String ERROR_WHILE_FETCHING_FROM_MDMS = "Exception occurred while fetching category lists from mdms: ";

    public static final String RES_MSG_ID = "uief87324";
    public static final String SUCCESSFUL = "successful";
    public static final String FAILED = "failed";

    public static final String URL = "url";
    public static final String URL_SHORTENING_ERROR_CODE = "URL_SHORTENING_ERROR";
    public static final String URL_SHORTENING_ERROR_MESSAGE = "Unable to shorten url: ";

    public static final String ILLEGAL_ARGUMENT_EXCEPTION_CODE = "IllegalArgumentException";
    public static final String OBJECTMAPPER_UNABLE_TO_CONVERT = "ObjectMapper not able to convertValue in userCall";
    public static final String INVALID_DATE_FORMAT_CODE = "INVALID_DATE_FORMAT";
    public static final String INVALID_DATE_FORMAT_MESSAGE = "Failed to parse date format in user";
    public static final String CITIZEN_UPPER = "CITIZEN";
    public static final String CITIZEN_LOWER = "Citizen";
    public static final String USER = "user";

    public static final String PARSING_ERROR = "PARSING ERROR";
    public static final String FAILED_TO_PARSE_BUSINESS_SERVICE_SEARCH = "Failed to parse response of workflow business service search";
    public static final String BUSINESS_SERVICE_NOT_FOUND = "BUSINESSSERVICE_NOT_FOUND";
    public static final String THE_BUSINESS_SERVICE = "The businessService ";
    public static final String NOT_FOUND = " is not found";
    public static final String TENANTID = "?tenantId=";
    public static final String BUSINESS_SERVICES = "&businessServices=";
    public static final String EST_BOOKING_FEE   = "EST_BOOKING_FEE";
    public static final String EST_PENALTY_FEE   = "EST_PENALTY_FEE";

    // Payment types
    public static final String PAYMENT_TYPE_MONTHLY_RENT = "MONTHLY_RENT";
    public static final String PAYMENT_TYPE_PARTIAL = "PARTIAL";
    public static final String PAYMENT_TYPE_FULL = "FULL";

    // Status
    public static final String STATUS_PENDING  = "PENDING";
    public static final String STATUS_PAID     = "PAID";
    public static final String STATUS_SYSTEM   = "system";
    public static final String STATUS_PENDING_FOR_PAYMENT = "PENDING_FOR_PAYMENT";
    public static final String STATUS_PENDING_FOR_ALLOTMENT = "PENDING_FOR_ALLOTMENT";
    public static final String STATUS_ALLOTTED = "ALLOTTED";

    // MDMS keys
    public static final String MDMS_RES               = "MdmsRes";
    public static final String MDMS_MODULE_ESTATE      = "Estate";
    public static final String MDMS_MASTER_PENALTY     = "Penalty";
    public static final String MDMS_PENALTY_RATE_KEY   = "rate";

    // Notification action codes (MDMS Notification.notificationConfig)
    public static final String NOTIFICATION_MODULE = "EstateManagement";
    public static final String NOTIFICATION_LOCALIZATION_MODULE = "rainmaker-est";
    public static final String NOTIFICATION_ACTION_ALLOTMENT_CREATED = "ALLOTMENT_CREATED";
    public static final String NOTIFICATION_ACTION_PAYMENT_SUCCESS = "PAYMENT_SUCCESS";

    // Error codes
    public static final String PARSING_ERROR_CODE = "PARSING ERROR";
    public static final String EXTERNAL_SERVICE_ERROR = "EXTERNAL_SERVICE_ERROR";

    public static final String CITIZEN = "CITIZEN";
    public static final String EMPLOYEE = "EMPLOYEE";
    public static final String SUPERUSER = "SUPERUSER";
    public static final String STATUS_INACTIVE = "INACTIVE";
    public static final String DUPLICATE_ADDRESS = "DUPLICATE_ADDRESS";

    public static final String UNAUTHORIZED = "UNAUTHORIZED";
    public static final String UNAUTHORIZED_ROLE = "UNAUTHORIZED_ROLE";
    public static final String UNAUTHORIZED_USER_UUID = "UNAUTHORIZED_USER_UUID";
    public static final String UNAUTHORIZED_SEARCH = "UNAUTHORIZED_SEARCH";
    public static final String UNAUTHORIZED_UPDATE = "UNAUTHORIZED_UPDATE";

    public static final String INVALID_USER_UUID = "INVALID_USER_UUID";
    public static final String INVALID_APPLICANT = "INVALID_APPLICANT";
    public static final String INVALID_ADDRESS_ID = "INVALID_ADDRESS_ID";
    public static final String INVALID_APPLICATION = "INVALID_APPLICATION";
    public static final String INVALID_BOOKING_CODE = "INVALID_BOOKING_CODE";

    public static final String USER_CREATE_ERROR = "USER_CREATE_ERROR";
    public static final String USER_NOT_FOUND = "USER_NOT_FOUND";
    public static final String MULTIPLE_USERS_FOUND = "MULTIPLE_USERS_FOUND";
    public static final String USER_NAME_MISMATCH = "USER_NAME_MISMATCH";
    public static final String ADDRESS_CREATE_ERROR = "ADDRESS_CREATE_ERROR";
    public static final String ENCRYPTION_ERROR = "ENCRYPTION_ERROR";
    public static final String DECRYPTION_ERROR = "DECRYPTION_ERROR";
    public static final String BACKFILL_DISABLED = "BACKFILL_DISABLED";

    public static final String ENCRYPTION_TYPE_NORMAL = "Normal";
    public static final String ENCRYPTED_EMAIL_KEY = "encryptedEmailId";
    public static final String ENCRYPTED_ALT_MOBILE_KEY = "encryptedAlternateMobileNumber";

    public static final class EstateConstants {
        public static final String INVALID_TENANT = "INVALID TENANT";
        public static final String INVALID_REQUEST = "INVALID REQUEST";
    }

}
