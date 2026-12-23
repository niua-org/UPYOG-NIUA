package org.egov.user.persistence.repository;

/** SQL named-parameter keys shared across user repository update statements. */
final class UserRepositoryParameterNames {

    static final String ID = "id";
    static final String UUID = "uuid";
    static final String USERNAME = "username";
    static final String TYPE = "type";
    static final String TENANT_ID = "tenantid";
    static final String AADHAAR_NUMBER = "AadhaarNumber";
    static final String ACCOUNT_LOCKED = "AccountLocked";
    static final String ACCOUNT_LOCKED_DATE = "AccountLockedDate";
    static final String ACTIVE = "Active";
    static final String ALT_CONTACT_NUMBER = "AltContactNumber";
    static final String BLOOD_GROUP = "BloodGroup";
    static final String DOB = "Dob";
    static final String EMAIL_ID = "EmailId";
    static final String GENDER = "Gender";
    static final String GUARDIAN = "Guardian";
    static final String GUARDIAN_RELATION = "GuardianRelation";
    static final String IDENTIFICATION_MARK = "IdentificationMark";
    static final String LOCALE = "Locale";
    static final String MOBILE_NUMBER = "MobileNumber";
    static final String NAME = "Name";
    static final String PAN = "Pan";
    static final String PASSWORD = "Password";
    static final String PHOTO = "Photo";
    static final String PASSWORD_EXPIRY_DATE = "PasswordExpiryDate";
    static final String SALUTATION = "Salutation";
    static final String SIGNATURE = "Signature";
    static final String TITLE = "Title";
    static final String DIGILOCKER_ID = "DigilockerID";
    static final String USER_TYPE = "Type";
    static final String ALTERNATE_MOBILE = "alternatemobilenumber";
    static final String FATHER_NAME = "FatherName";
    static final String MOTHER_NAME = "MotherName";
    static final String SPOUSE_NAME = "SpouseName";
    static final String CASTE = "Caste";
    static final String IS_SPECIALLY_ABLED = "IsSpeciallyAbled";
    static final String IS_IDENTITY_VERIFIED = "IsIdentityVerified";
    static final String IDENTITY_VERIFIED_DATE = "IdentityVerifiedDate";
    static final String IDENTITY_VERIFIED_SOURCE = "IdentityVerifiedSource";
    static final String LAST_RESYNC_DATE = "LastResyncDate";
    static final String EDITED_COUNT = "EdittedCount";
    static final String LAST_LOGIN_METHOD = "LastLoginMethod";
    static final String LAST_MODIFIED_DATE = "LastModifiedDate";
    static final String LAST_MODIFIED_BY = "LastModifiedBy";
    static final String USER_UUID = "user_uuid";

    private UserRepositoryParameterNames() {
    }
}