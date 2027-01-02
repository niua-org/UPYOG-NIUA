/**
 * Checks whether the applicant's core profile fields differ from the logged-in user profile.
 *
 * @param {Object} [owner={}] Applicant form values (`applicantName`, `mobileNumber`, `emailId`, `alternateNumber`).
 * @param {Object} [userInfo={}] Logged-in user profile values (`name`, `mobileNumber`, `emailId`, `alternateMobileNumber`).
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
