import React, { useState } from "react";
import { TextInput, CardLabel, CardText, MobileNumber, EmployeeCitizenVerification } from "@nudmcdgnpm/digit-ui-react-components";
import ADSSectionForm from "../components/ADSSectionForm";

/**
 * Gathers and validates applicant information (name, mobile number, alternate number, email ID)
 * and handles employee-side citizen OTP verification.
 *
 * @param {Object} props Component props.
 * @param {boolean} [props.embedded=false] Whether rendered inside the accordion `BookingDetails`.
 * @param {Function} [props.onCitizenUpdate] Notifies parent when employee verifies or resets the citizen.
 * @param {Function} props.t Translation function.
 * @param {Object} props.config Step configuration containing `key`.
 * @param {Function} props.onSelect Section submit callback.
 * @param {Object} props.formData Booking wizard session state.
 * @param {Object} [props.value] Selected advertisement cart state.
 * @returns {React.ReactElement} Applicant details form section.
 */

const ADSCitizenDetails = ({
  embedded = false,
  onCitizenUpdate,
  t,
  config,
  onSelect,
  formData,
  value = formData.adslist
}) => {
  const user = Digit.UserService.getUser().info;
  const isEmployee = user?.type === "EMPLOYEE";
  const [applicantName, setName] = useState(formData?.applicant?.applicantName || value?.existingDataSet?.applicant?.applicantName || (!isEmployee ? user?.name : "") || "");
  const [emailId, setEmail] = useState(formData?.applicant?.emailId || value?.existingDataSet?.applicant?.emailId || (!isEmployee ? user?.emailId : "") || "");
  const [mobileNumber, setMobileNumber] = useState(value?.existingDataSet?.applicant?.mobileNumber || formData?.applicant?.mobileNumber || (!isEmployee ? user?.mobileNumber : "") || "");
  const [alternateNumber, setAltMobileNumber] = useState(formData?.applicant?.alternateNumber || value?.existingDataSet?.applicant?.alternateNumber || "");
  const [citizenUuid, setCitizenUuid] = useState(formData?.applicant?.userUuid || (!isEmployee ? user?.uuid : null));
  const [citizenUserInfo, setCitizenUserInfo] = useState(formData?.applicant?.userInfo || (!isEmployee ? user : null));
  const [citizenAccessToken, setCitizenAccessToken] = useState(formData?.applicant?.accessToken || null);
  const [originalEmailId, setOriginalEmailId] = useState(formData?.applicant?.originalEmailId ?? (!isEmployee ? user?.emailId : ""));
  const [isCitizenVerified, setIsCitizenVerified] = useState(Boolean(formData?.applicant?.isCitizenVerified));
  function setApplicantName(e) {
    setName(e.target.value.replace(/[^a-zA-Z\s]/g, ""));
  }
  const goNext = () => {
    const draftId = formData?.applicant?.draftId || value?.existingDataSet?.draftId || "";
    onSelect(config.key, {
      ...formData[config.key],
      applicantName,
      mobileNumber,
      alternateNumber,
      emailId,
      userUuid: citizenUuid,
      userInfo: citizenUserInfo,
      accessToken: citizenAccessToken,
      originalEmailId,
      isCitizenVerified,
      draftId,
    });
  };
  return <React.Fragment>
      <ADSSectionForm embedded={embedded} config={config} onSelect={goNext} onSkip={() => onSelect()} t={t} isDisabled={!applicantName || !mobileNumber || !emailId || (isEmployee && !isCitizenVerified)}>
        <div className={embedded ? "ads-detail-fields" : undefined}>
          {/* Employee flow requires verifying the citizen via OTP before unlocking address lookup. */}
          {isEmployee && (
            <div className="ads-flow-wide">
              <EmployeeCitizenVerification
                t={t}
                mobileNumber={mobileNumber}
                isVerified={isCitizenVerified}
                onMobileChange={(val) => {
                  setMobileNumber(val);
                  setIsCitizenVerified(false);
                  setCitizenUuid(null);
                  setCitizenUserInfo(null);
                  setCitizenAccessToken(null);
                }}
                onReset={() => {
                  setMobileNumber("");
                  setName("");
                  setEmail("");
                  setOriginalEmailId("");
                  setCitizenUuid(null);
                  setCitizenUserInfo(null);
                  setCitizenAccessToken(null);
                  setIsCitizenVerified(false);
                  onCitizenUpdate?.({
                    applicantName: "",
                    mobileNumber: "",
                    emailId: "",
                    originalEmailId: "",
                    userUuid: null,
                    userInfo: null,
                    accessToken: null,
                    isCitizenVerified: false,
                  });
                }}
                onCitizenVerified={(citizen) => {
                  setName(citizen?.name || "");
                  setMobileNumber(citizen?.mobileNumber || mobileNumber);
                  setEmail(citizen?.emailId || "");
                  setOriginalEmailId(citizen?.emailId || "");
                  setCitizenUuid(citizen?.uuid || null);
                  setCitizenUserInfo(citizen?.userInfo || null);
                  setCitizenAccessToken(citizen?.accessToken || null);
                  setIsCitizenVerified(true);
                  onCitizenUpdate?.({
                    applicantName: citizen?.name || "",
                    mobileNumber: citizen?.mobileNumber || mobileNumber,
                    emailId: citizen?.emailId || "",
                    originalEmailId: citizen?.emailId || "",
                    userUuid: citizen?.uuid || null,
                    userInfo: citizen?.userInfo || null,
                    accessToken: citizen?.accessToken || null,
                    isCitizenVerified: true,
                  });
                }}
              />
              {!isCitizenVerified && (
                <CardText className="ads-mandatory-fields-note" data-ads-mandatory-missing="true" role="status">
                  {t("PLEASE_FILL_MANDATORY_FIELDS")}
                </CardText>
              )}
            </div>
          )}
          <div>
            <CardLabel>
              {`${t("ADS_APPLICANT_NAME")}`} <span className="check-page-link-button">*</span>
            </CardLabel>
            <TextInput
              t={t}
              type={"text"}
              isMandatory={false}
              optionKey="i18nKey"
              name="applicantName"
              placeholder={t("ADS_ENTER_APPLICANT_NAME")}
              value={applicantName}
              onChange={setApplicantName}
              disable={!isEmployee || isCitizenVerified}
              className={isEmployee ? "form-field-width--employee-51-6" : ""}
              ValidationRequired={true}
              pattern="^[a-zA-Z ]+$"
              title={t("ADS_NAME_ERROR_MESSAGE")}
            />
            {/* Render inline mandatory-field notes (with data-ads-mandatory-missing) so ReviewApplicationButton can count missing fields. */}
            {!applicantName?.trim() && (
              <CardText className="ads-mandatory-fields-note" data-ads-mandatory-missing="true" role="status">
                {t("PLEASE_FILL_MANDATORY_FIELDS")}
              </CardText>
            )}
          </div>

          {!isEmployee && (
            <div>
              <CardLabel>
                {`${t("ADS_MOBILE_NUMBER")}`} <span className="check-page-link-button">*</span>
              </CardLabel>
              <MobileNumber
                value={mobileNumber}
                name="mobileNumber"
                disable={!isEmployee}
                placeholder={t("ADS_ENTER_MOBILE_NUMBER")}
                onChange={setMobileNumber}
                pattern="[6-9]{1}[0-9]{9}"
                type="tel"
                title={t("CORE_COMMON_APPLICANT_MOBILE_NUMBER_INVALID")}
              />
              {!mobileNumber && (
                <CardText className="ads-mandatory-fields-note" data-ads-mandatory-missing="true" role="status">
                  {t("PLEASE_FILL_MANDATORY_FIELDS")}
                </CardText>
              )}
            </div>
          )}

          <div>
            <CardLabel>{`${t("ADS_ALT_MOBILE_NUMBER")}`}</CardLabel>
            <MobileNumber
              value={alternateNumber}
              name="alternateNumber"
              className={isEmployee ? "form-field-width--employee-50" : ""}
              placeholder={t("ADS_ENTER_ALT_MOBILE_NUMBER")}
              onChange={setAltMobileNumber}
              required={false}
              pattern="[6-9]{1}[0-9]{9}"
              type="tel"
              title={t("CORE_COMMON_APPLICANT_MOBILE_NUMBER_INVALID")}
            />
          </div>

          <div>
            <CardLabel>
              {`${t("ADS_EMAIL_ID")}`} <span className="check-page-link-button">*</span>
            </CardLabel>
            <TextInput
              t={t}
              type={"email"}
              isMandatory={false}
              optionKey="i18nKey"
              name="emailId"
              value={emailId}
              placeholder={t("ADS_ENTER_EMAIL_ID")}
              className={isEmployee ? "form-field-width--employee-51-6" : ""}
              onChange={(e) => setEmail(e.target.value)}
              ValidationRequired={true}
              required={true}
              pattern="^[^\s@]+@[^\s@]+\.[^\s@]+$"
              title={t("ADS_EMAIL_ERROR_MESSAGE")}
            />
            {!emailId?.trim() && (
              <CardText className="ads-mandatory-fields-note" data-ads-mandatory-missing="true" role="status">
                {t("PLEASE_FILL_MANDATORY_FIELDS")}
              </CardText>
            )}
          </div>
        </div>
      </ADSSectionForm>
    </React.Fragment>;
};
export default ADSCitizenDetails;
