/**
 * All the Validation Fucntions for Profile Module are defined here.
 * These are shared across EditProfile, EditAddress, EditDocuments and ProfileDetails.
 * Includes:
 * - validators, validateProfile, hasErrors
 * 
 */


const NAME_REGEX = /^[a-zA-Z ]+$/;
const MOBILE_REGEX = /^[6-9]{1}[0-9]{9}$/;
const EMAIL_REGEX = /^[a-zA-Z0-9._%+-]+@[a-z.-]+\.(com|org|in)$/;
const EPIC_REGEX = /^[A-Z]{3}[0-9]{7}$/;

const mobileError = (value) => (MOBILE_REGEX.test(value) ? null : "CORE_COMMON_PROFILE_MOBILE_NUMBER_INVALID");

// Field validators: return an i18n error key, or null when the value is valid
export const validators = {
  name: (value) => (NAME_REGEX.test(value) && value.length <= 50 ? null : "CORE_COMMON_PROFILE_NAME_INVALID"),
  email: (value) => (!value || EMAIL_REGEX.test(value) ? null : "CORE_COMMON_PROFILE_EMAIL_INVALID"),
  altMobileNumber: mobileError,
  voterIdNumber: (value) => (EPIC_REGEX.test(value) ? null : "ERR_DEFAULT_INPUT_FIELD_MSG"),
};

// Validates the whole form on save, returns { field: errorKey | null }
export const validateProfile = (form, isEmployee) => {
  const errors = {
    name: validators.name(form.name),
    emailId: validators.email(form.emailId),
    altContactNumber: validators.altMobileNumber(form.altContactNumber),
  };
  if (isEmployee) {
    errors.gender = form.gender?.value ? null : "CORE_COMMON_PROFILE_GENDER_REQUIRED";
  }
  return errors;
};

export const hasErrors = (errors) => Object.values(errors).some(Boolean);