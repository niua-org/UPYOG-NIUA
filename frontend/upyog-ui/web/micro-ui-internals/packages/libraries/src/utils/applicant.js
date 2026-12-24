/**
 * Checks whether the applicant's core profile fields differ from the logged-in user profile.
 * Trims values and treats `null` / `undefined` / `""` as equal so empty-value format differences
 * do not trigger the profile-update consent modal.
 *
 * @param {Object} [owner={}] Applicant form values (`applicantName`, `mobileNumber`, `emailId`).
 * @param {Object} [userInfo={}] Logged-in user profile values (`name`, `mobileNumber`, `emailId`).
 * @returns {boolean} `true` if any compared profile field changed; otherwise `false`.
 */
export const isApplicantDetailsModified = (owner = {}, userInfo = {}) => {
  const trim = (value) => (value == null ? "" : String(value).trim());
  return (
    trim(owner?.applicantName) !== trim(userInfo?.name) ||
    trim(owner?.mobileNumber) !== trim(userInfo?.mobileNumber) ||
    trim(owner?.emailId) !== trim(userInfo?.emailId) || 
    trim(owner?.alternateNumber) !== trim(userInfo?.alternateMobileNumber)
  );
};