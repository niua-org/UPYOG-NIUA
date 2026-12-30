import CHBSectionForm from "../components/CHBSectionForm";
import React, { useEffect, useState } from "react";
import { TextInput, CardLabel, MobileNumber } from "@nudmcdgnpm/digit-ui-react-components";



/**
 * Renders the applicant contact fields in the Booking Details accordion.
 * @param {Object} props Section form props.
 * @param {function(string): string} props.t Translates field labels.
 * @param {Object} props.config Section configuration containing the draft key.
 * @param {Function} props.onSelect Sends submitted section values to the booking wizard.
 * @param {string} [props.userType] Selects the role-specific submission format.
 * @param {Object} props.formData Saved booking draft used to prefill the section.
 * @param {Object} [props.value] Selected venue and reused booking data. Defaults to formData.slotlist.
 * @returns {React.ReactElement} The embedded section form.
 */
const CHBCitizenDetails
 = ({ t, config, onSelect, userType, formData,value=formData.slotlist}) => {
  let index =window.location.href.charAt(window.location.href.length - 1);
  
  let validation = {};
  const user = Digit.UserService.getUser().info;
  const [applicantName, setName] = useState((formData.ownerss && formData.ownerss[index] && formData.ownerss[index].applicantName) || formData?.ownerss?.applicantName || value?.existingDataSet?.ownerss?.applicantName ||"");
  const [emailId, setEmail] = useState((formData.ownerss && formData.ownerss[index] && formData.ownerss[index].emailId) || formData?.ownerss?.emailId || value?.existingDataSet?.ownerss?.emailId || "");
  const [mobileNumber, setMobileNumber] = useState(
    (formData.ownerss && formData.ownerss[index] && formData.ownerss[index].mobileNumber) || formData?.ownerss?.mobileNumber || value?.existingDataSet?.ownerss?.mobileNumber || user?.mobileNumber
  );
  const [alternateNumber, setAltMobileNumber] = useState(
    (formData.ownerss && formData.ownerss[index] && formData.ownerss[index].alternateNumber) || formData?.ownerss?.alternateNumber || value?.existingDataSet?.ownerss?.alternateNumber || ""
  );
  function setOwnerName(e) {
    const input = e.target.value.replace(/[^a-zA-Z\s]/g, ''); // Remove non-alphabetic characters and non-space characters
  setName(input);
  }
  function setOwnerEmail(e) {
    setEmail(e.target.value);
  }
  

  function setMobileNo(e) {
    setMobileNumber(e.target.value);
  }
  
  function setAltMobileNo(e) {
    setAltMobileNumber(e.target.value);
  }
  

  const goNext = () => {
    let owner = formData.ownerss && formData.ownerss[index];
    let ownerStep;
    if (userType === "citizen") {
      ownerStep = { ...owner, applicantName, mobileNumber,alternateNumber, emailId};
      onSelect(config.key, { ...formData[config.key], ...ownerStep }, false, index);
    } else {
      
      ownerStep = { ...owner, applicantName,  mobileNumber,alternateNumber,emailId };
      onSelect(config.key, ownerStep, false,index);
    }

  };

  // The standalone FormStep exposed Skip. The wizard validates the accordion with the other sections.

  
  

  useEffect(() => {
    if (userType === "citizen") {
      goNext();
    }
  }, []);


  return (
   
    <React.Fragment>
      
    <CHBSectionForm embedded
      config={config}
      onSelect={goNext}
      t={t}
      isDisabled={!applicantName || !mobileNumber || !emailId}
    >
      
      <div className="chb-detail-fields">

        <div>
        {/* The applicant name and primary mobile share the first row. */}
        <CardLabel>{`${t("CHB_APPLICANT_NAME")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput
          t={t}
          type={"text"}
          isMandatory={false}
          optionKey="i18nKey"
          name="applicantName"
          placeholder={"Enter Applicant Name"}
          value={applicantName}
          onChange={setOwnerName}
          className={user.type === "EMPLOYEE" ? "form-field-width--employee-51-6" : ""}
          ValidationRequired = {true}
          {...(validation = {
            // isRequired: true,
            pattern: "^[a-zA-Z ]+$",
            type: "tel",
            title: t("CHB_NAME_ERROR_MESSAGE"),
          })}
       
         
        />
        </div>

        <div>
        {/* The primary mobile occupies its own column alongside the applicant name. */}
        <CardLabel>{`${t("CHB_MOBILE_NUMBER")}`} <span className="check-page-link-button">*</span></CardLabel>
        <MobileNumber
          value={mobileNumber}
          name="mobileNumber"
          className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : ""}
          placeholder={"Enter Applicant Register Mobile Number"}
          onChange={(value) => setMobileNo({ target: { value } })}
          {...{ pattern: "[6-9]{1}[0-9]{9}", type: "tel", title: t("CORE_COMMON_APPLICANT_MOBILE_NUMBER_INVALID") }}
        />
        </div>

        <div>
        {/* The optional alternate number starts the second row. */}
        <CardLabel>{`${t("CHB_ALT_MOBILE_NUMBER")}`}</CardLabel>
          <MobileNumber
            value={alternateNumber}
            name="alternateNumber"
            className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : ""}
            placeholder={"Enter Alternate Mobile Number"}
            onChange={(value) => setAltMobileNo({ target: { value } })}
            {...{ required: false, pattern: "[6-9]{1}[0-9]{9}", type: "tel", title: t("CORE_COMMON_APPLICANT_MOBILE_NUMBER_INVALID") }}
          />
        </div>

        <div>
        {/* The email field completes the contact grid. */}
        <CardLabel>{`${t("CHB_EMAIL_ID")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput
          t={t}
          type={"email"}
          isMandatory={false}
          optionKey="i18nKey"
          name="emailId"
          value={emailId}
          placeholder={"Enter Applicant Email Id"}
          className={user.type === "EMPLOYEE" ? "form-field-width--employee-51-6" : ""}
          onChange={setOwnerEmail}
          ValidationRequired = {true}
          {...(validation = {
           required: true, 
           pattern: "[A-Za-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,4}$", 
           type: "email",
           title: t("CHB_NAME_ERROR_MESSAGE"),
          })}
        />
        </div>
      </div>
    </CHBSectionForm>
    </React.Fragment>
  );
};

export default CHBCitizenDetails;