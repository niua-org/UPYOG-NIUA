package org.egov.ptr.util;

import java.util.Set;

public class PTRConstants {

	private PTRConstants() {
	}

	public static final String PET_CONTACT_ENCRYPTION_KEY = "PTRApplicantContactInfo";
	public static final String PET_CONTACT_PLAIN_DECRYPTION_KEY = "PTRApplicantContactInfoDecrypDisabled";
	public static final String PET_CONTACT_PLAIN_DECRYPTION_PURPOSE = "PTRApplicantContactInfoDecryptionDisabled";
	public static final String PET_CONTACT_ABAC_DECRYPTION_PURPOSE = "PTRApplicantContactInfoSearch";
	public static final Set<String> PET_ADDITIONAL_INFO_FIELDS = Set.of("emailId");
	public static final int PET_MAX_EMAIL_LENGTH = 254;
	public static final int PET_MAX_ALTERNATE_MOBILE_LENGTH = 32;

	public static final String MDMS_PT_OWNERTYPE = "OwnerType";

	public static final String MDMS_PT_EGF_MASTER = "egf-master";

	public static final String MDMS_PT_FINANCIALYEAR = "FinancialYear";

	public static final String JSONPATH_FINANCIALYEAR = "$.MdmsRes.egf-master";

	public static final String BOUNDARY_HEIRARCHY_CODE = "REVENUE";

	public static final String NOTIFICATION_LOCALE = "en_IN";

//    

	public static final String ACTION_PAID = "PAID";

	// Variable names for diff

	public static final String VARIABLE_ACTION = "action";

	public static final String VARIABLE_WFDOCUMENTS = "wfDocuments";

	public static final String VARIABLE_ACTIVE = "active";

	public static final String VARIABLE_USERACTIVE = "status";

	public static final String VARIABLE_CREATEDBY = "createdBy";

	public static final String VARIABLE_LASTMODIFIEDBY = "lastModifiedBy";

	public static final String VARIABLE_CREATEDTIME = "createdTime";

	public static final String VARIABLE_LASTMODIFIEDTIME = "lastModifiedTime";

	public static final String VARIABLE_OWNER = "ownerInfo";

	public static final String CITIZEN_SENDBACK_ACTION = "SENDBACKTOCITIZEN";

	public static final String WORKFLOW_START_ACTION = "INITIATE";

	public static final String ASMT_WORKFLOW_CODE = "ASMT";

	public static final String ASMT_MODULENAME = "PT";

	public static final String CREATE_PROCESS_CONSTANT = "CREATE";

	public static final String UPDATE_PROCESS_CONSTANT = "UPDATE";

	public static final String MUTATION_PROCESS_CONSTANT = "MUTATION";

	public static final String ALTERNATE_PROCESS_CONSTANT = "ALTERNATE";

	/* notification constants */

	public static final String WF_STATUS_PAID = "PAID";

	public static final String WF_STATUS_PAYMENT_PENDING = "PAYMENT_PENDING";

	public static final String WF_STATUS_REJECTED = "REJECTED";

	public static final String WF_STATUS_FIELDVERIFIED = "FIELDVERIFIED";

	public static final String WF_STATUS_DOCVERIFIED = "DOCVERIFIED";

	public static final String WF_STATUS_CANCELLED = "CANCELLED";

	public static final String WF_STATUS_APPROVED = "APPROVED";

	public static final String WF_STATUS_OPEN = "OPEN";

	public static final String WF_NO_WORKFLOW = "NO_WORKFLOW";

	public static final String ACTION_UPDATE_MOBILE = "UPDATE_MOBILE";

	public static final String ACTION_ALTERNATE_MOBILE = "ALTERNATE_MOBILE";

	public static final String ACTION_FOR_DUES = "DUE";

	public static final String ACTION_FOR_PAYMENT_FAILURE = "FAILURE";

	public static final String WF_STATUS_OPEN_LOCALE = "PT_NOTIF_WF_STATE_LOCALE_OPEN";

	public static final String WF_STATUS_DOCVERIFIED_LOCALE = "PT_NOTIF_WF_STATE_LOCALE_DOCVERIFIED";

	public static final String WF_STATUS_FIELDVERIFIED_LOCALE = "PT_NOTIF_WF_STATE_LOCALE_FIELDVERIFIED";

	public static final String WF_STATUS_APPROVED_LOCALE = "PT_NOTIF_WF_STATE_LOCALE_APPROVED";

	public static final String WF_STATUS_REJECTED_LOCALE = "PT_NOTIF_WF_STATE_LOCALE_REJECTED";

	public static final String WF_STATUS_PAID_LOCALE = "PT_NOTIF_WF_STATE_LOCALE_PAID";

	public static final String NOTIFICATION_MODULENAME = "rainmaker-ptr-notification";

	public static final String WORKFLOW_SENDBACK_CITIZEN = "SENDBACKTOCITIZEN";

	public static final String BILL_AMOUNT_PATH = "/Bill/0/totalAmount";

	public static final String BILL_NO_DEMAND_ERROR_CODE = "EG_BS_BILL_NO_DEMANDS_FOUND";

	public static final String BILL_NO_PAYABLE_DEMAND_ERROR_CODE = "EG_BS_BILL_ZERO_TAX";

	// NOTIFICATION PLACEHOLDER

	public static final String NOTIFICATION_OWNERNAME = "{OWNER_NAME}";

	public static final String NOTIFICATION_EMAIL = "{EMAIL_ID}";

	public static final String NOTIFICATION_STATUS = "{STATUS}";

	public static final String NOTIFICATION_UPDATED_CREATED_REPLACE = "{updated/created}";

	public static final String CREATE_STRING = "Create";

	public static final String UPDATE_STRING = "Update";

	public static final String CREATED_STRING = "Created";

	public static final String UPDATED_STRING = "Updated";

	public static final String NOTIFICATION_APPID = "{APPID}";

	public static final String NOTIFICATION_CONSUMERCODE = "{CONSUMERCODE}";

	public static final String NOTIFICATION_TENANTID = "{TENANTID}";

	public static final String NOTIFICATION_BUSINESSSERVICE = "{BUSINESSSERVICE}";

	public static final String NOTIFICATION_PAY_LINK = "{PAYLINK}";

	public static final String NOTIFICATION_MUTATION_LINK = "{MTURL}";

	public static final String NOTIFICATION_AMOUNT = "{AMOUNT}";

	public static final String ONLINE_PAYMENT_MODE = "ONLINE";

	public static final String URL_PARAMS_SEPARATER = "?";

	public static final String TENANT_ID_FIELD_FOR_SEARCH_URL = "tenantId=";

	public static final String LIMIT_FIELD_FOR_SEARCH_URL = "limit=";

	public static final String OFFSET_FIELD_FOR_SEARCH_URL = "offset=";

	public static final String SEPARATER = "&";

	// PDF CONSUMER
	public static final String KEY_ID = "id";

	public static final String KEY_FILESTOREID = "filestoreid";

	public static final String KEY_PDF_JOBS = "jobs";

	public static final String KEY_PDF_ENTITY_ID = "entityid";

	public static final String KEY_PDF_TENANT_ID = "tenantId";

	public static final String KEY_PDF_MODULE_NAME = "moduleName";

	public static final String KEY_PDF_FILESTOREID = "filestoreids";

	public static final String KEY_PDF_DOCUMENTTYPE = "documentType";

	public static final String ASMT_USER_EVENT_PAY = "pay";

	public static final String VIEW_APPLICATION_CODE = "View Application";

	public static final String TRACK_APPLICATION_CODE = "TRACK APPLICATION";

	public static final String DOWNLOAD_CERTIFICATE_CODE = "DOWNLOAD CERTIFICATE";

	public static final String DOWNLOAD_RECEIPT_CODE = "DOWNLOAD RECEIPT";

	// Notification Enhancement
	public static final String CHANNEL_NAME_SMS = "SMS";

	public static final String CHANNEL_NAME_EVENT = "EVENT";

	public static final String CHANNEL_NAME_EMAIL = "EMAIL";

	public static final String MODULE = "module";

	public static final String ACTION = "action";

	public static final String CHANNEL_LIST = "channelList";

	public static final String CHANNEL = "Channel";

	public static final String LOCALIZATION_CODES_JSONPATH = "$.messages.*.code";

	public static final String LOCALIZATION_MSGS_JSONPATH = "$.messages.*.message";

	// EVENT PAY
	public static final String EVENT_PAY_TENANTID = "$tenantId";

	public static final String EVENT_PAY_BUSINESSSERVICE = "$businessService";

	public static final String TRACK_APPLICATION_STRING = "You can track your application on the link given below - {PTURL} Thank you";

	public static final String PAY_ONLINE_STRING = "Click on the URL to view the details and pay online {PAYMENT_LINK}";

	public static final String PAYLINK_STRING = "You can pay your application fee on the below link - {PAYLINK} or visit your ULB to pay your dues. Thank you";

	public static final String CERTIFICATE_STRING = "You can download your certificate on the below link - {PTRURL} Thank you";

	public static final String RECEIPT_STRING = "You can download your receipt on the below link - {PTRURL} Thank you";

	public static final String NOTIFICATION_VERIFY = "ptr.en.counter.verify";

	public static final String NOTIFICATION_APPLY = "ptr.en.counter.submit";

	public static final String NOTIFICATION_APPROVE = "ptr.en.counter.approve";

	public static final String NOTIFICATION_REJECT = "ptr.en.counter.reject";
	
	public static final String NOTIFICATION_EXPIRE = "ptr.en.counter.expire";
	
	public static final String NOTIFICATION_ABOUT_TO_EXPIRE = "ptr.en.counter.aboutto.expire";

	public static final String USREVENTS_EVENT_TYPE = "SYSTEMGENERATED";

	public static final String USREVENTS_EVENT_NAME = "PTR";

	public static final String USREVENTS_EVENT_POSTEDBY = "SYSTEM-PTR";

	public static final String PET_BUSINESS_SERVICE = "ptr";
	
	public static final String PET_MODULE_NAME = "pet-services";

	public static final String STATUS_APPLIED = "Applied";

	public static final String STATUS_DOCVERIFIED = "Documents Verified";

	public static final String STATUS_APPROVED = "Approved";

	public static final String STATUS_REGISTRATIONCOMPLETED = "Registration Completed";

	public static final String STATUS_EXPIRED = "Expired";

	public static final String STATUS_REJECTED = "Rejected";

	public static final String ACTION_APPROVE = "APPROVE";

	public static final String ACTION_APPLY = "APPLY";

	public static final String ACTION_VERIFY = "VERIFY";

	public static final String ACTION_REJECT = "REJECT";

	public static final String ACTION_PAY = "PAY";
	
	public static final String ACTION_EXPIRE = "EXPIRE";
	
	public static final String ACTION_ABOUT_TO_EXPIRE = "ABOUTTOEXPIRE";

	public static final String NEW_PET_APPLICATION = "NEWAPPLICATION";

	public static final String RENEW_PET_APPLICATION = "RENEWAPPLICATION";

	public static final String PET_REGISTRATION_FEE = "PET_REGISTRATION_FEE";

	public static final String PET_MASTER_MODULE_NAME = "PetService";
	
	public static final String PET_MASTER_PET_TYPE = "PetType";
	
	public static final String PET_MASTER_BREED_TYPE = "BreedType";

	public static final String BILLING_SERVICE = "BillingService";

	public static final String CALCULATION_TYPE = "CalculationType";
	
	public static final String JSONPATH_PETSERVICE_RESPONSE = "$.MdmsRes.PetService";
	
	public static final String PET_TAX_MASTER_CODE= "PET_REGISTRATION_FEE";
	
	// egov-user identity references
	public static final String CITIZEN = "CITIZEN";
	public static final String CITIZEN_ROLE_NAME = "Citizen";
	public static final String USER_UUID_REQUIRED = "USER_UUID_REQUIRED";
	public static final String USER_UUID_REQUIRED_MESSAGE =
			"Applicant mobile number and tenant are required to resolve the citizen in egov-user";
	public static final String USER_CREATE_FAILED = "USER_CREATE_FAILED";
	public static final String USER_CREATE_FAILED_MESSAGE = "Failed to create citizen user in egov-user";
	public static final String APPLICANT_DOB_REQUIRED = "APPLICANT_DOB_REQUIRED";
	public static final String APPLICANT_DOB_REQUIRED_MESSAGE = "Applicant date of birth is required";
	public static final String INVALID_APPLICANT_DOB = "INVALID_APPLICANT_DOB";
	public static final String INVALID_APPLICANT_DOB_MESSAGE =
			"Applicant date of birth must be a valid yyyy-MM-dd date that is not in the future";
	public static final String USER_IDENTITY_CONFLICT = "USER_IDENTITY_CONFLICT";
	public static final String USER_IDENTITY_CONFLICT_MESSAGE =
			"The mobile number is already registered to a citizen with a different name";
	public static final String USER_TENANT_MISMATCH = "USER_TENANT_MISMATCH";
	public static final String USER_TENANT_MISMATCH_MESSAGE =
			"The mobile number is registered to a citizen under a different tenant";
	public static final String INVALID_USER_UUID = "INVALID_USER_UUID";
	public static final String INVALID_USER_UUID_MESSAGE = "userUuid does not identify an active citizen in the tenant";
	public static final String ADDRESS_ID_REQUIRED = "ADDRESS_ID_REQUIRED";
	public static final String ADDRESS_ID_REQUIRED_MESSAGE =
			"addressId is required when automatic address creation is disabled";
	public static final String ADDRESS_CREATE_FAILED = "ADDRESS_CREATE_FAILED";
	public static final String ADDRESS_CREATE_FAILED_MESSAGE = "Failed to create address in egov-user";
	public static final String INVALID_ADDRESS_ID = "INVALID_ADDRESS_ID";
	public static final String INVALID_ADDRESS_ID_MESSAGE = "addressId does not belong to the resolved user";
	public static final String ADDRESS_TYPE_OTHER = "OTHER";
	public static final String DUPLICATE_ADDRESS = "DUPLICATE_ADDRESS";
	public static final String PET_DETAIL_SEARCH_KEY_REQUIRED = "INVALID_SEARCH";
	public static final String PET_DETAIL_SEARCH_KEY_REQUIRED_MESSAGE =
			"applicationNumber, listOfApplicationNumbers or ids is required for detail search";
	public static final String PET_SEARCH_TENANT_REQUIRED = "INVALID_TENANT";
	public static final String PET_SEARCH_TENANT_REQUIRED_MESSAGE = "tenantId is required for pet application search";
	public static final String USER_ENRICHMENT_FAILED = "USER_ENRICHMENT_FAILED";
	public static final String USER_ENRICHMENT_FAILED_MESSAGE =
			"Applicant details could not be loaded from egov-user for demand creation";
	public static final String INVALID_ADDITIONAL_INFO = "INVALID_ADDITIONAL_INFO";
	public static final String INVALID_ADDITIONAL_INFO_MESSAGE =
			"additionalInfo may contain only an emailId string value";
	public static final String INVALID_ALTERNATE_MOBILE_NO = "INVALID_ALTERNATE_MOBILE_NO";
	public static final String INVALID_ALTERNATE_MOBILE_NO_MESSAGE =
			"alternateMobileNo must not exceed 32 characters";
	public static final String PET_CONTACT_ENCRYPTION_FAILED = "PET_CONTACT_ENCRYPTION_FAILED";
	public static final String PET_CONTACT_ENCRYPTION_FAILED_MESSAGE =
			"Failed to encrypt additional contact details";
	public static final String PET_CONTACT_DECRYPTION_FAILED = "PET_CONTACT_DECRYPTION_FAILED";
	public static final String PET_CONTACT_DECRYPTION_FAILED_MESSAGE =
			"Failed to decrypt additional contact details";
	public static final String BACKFILL_DISABLED = "BACKFILL_DISABLED";
	public static final String INVALID_BACKFILL_BATCH_SIZE = "INVALID_BACKFILL_BATCH_SIZE";
	public static final String UNAUTHORIZED_BACKFILL = "UNAUTHORIZED_BACKFILL";
	public static final String BACKFILL_EMPLOYEE_ROLE = "PTR_APPROVER";

}
