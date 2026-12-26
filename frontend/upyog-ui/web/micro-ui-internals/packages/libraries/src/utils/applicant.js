export const isApplicantDetailsModified = (owner = {}, userInfo = {}) => {
  const trim = (value) => (value == null ? "" : String(value).trim());
  return (
    trim(owner?.applicantName) !== trim(userInfo?.name) ||
    trim(owner?.mobileNumber) !== trim(userInfo?.mobileNumber) ||
    trim(owner?.emailId) !== trim(userInfo?.emailId) ||
    trim(owner?.alternateNumber) !== trim(userInfo?.alternateMobileNumber)
  );
};
