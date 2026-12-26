import CHBSectionForm from "../components/CHBSectionForm";
import React, { useEffect, useState } from "react";
import { TextInput, CardLabel, Toast, CardText } from "@nudmcdgnpm/digit-ui-react-components";
import { useLocation } from "react-router-dom";
// import Timeline from "../components/CHBTimeline";
// import ChbCancellationPolicy from "../components/ChbCancellationPolicy";
// import { TimerValues } from "../components/TimerValues";


/**
 * Renders the refund bank account fields in the Booking Details accordion.
 * @param {Object} props Section form props.
 * @param {function(string): string} props.t Translates field labels.
 * @param {Object} props.config Section configuration containing the draft key.
 * @param {Function} props.onSelect Sends submitted section values to the booking wizard.
 * @param {string} [props.userType] Selects the role-specific submission format.
 * @param {Object} props.formData Saved booking draft used to prefill the section.
 * @param {Object} [props.value] Selected venue and reused booking data. Defaults to formData.slotlist.
 * @returns {React.ReactElement} The embedded section form.
 */
const CHBBankDetails 
 = ({ t, config, onSelect, userType, formData, ownerIndex,searchParams,value=formData.slotlist}) => {
  const { pathname: url } = useLocation();

  let index =window.location.href.charAt(window.location.href.length - 1);
  
   
  let validation = {};
  const user = Digit.UserService.getUser().info;
  const [accountNumber , setAccountNumber ] = useState((formData.bankdetails && formData.bankdetails[index] && formData.bankdetails[index].accountNumber) || formData?.bankdetails?.accountNumber || value?.existingDataSet?.bankdetails?.accountNumber  || "");
  const [confirmAccountNumber , setConfirmAccountNumber ] = useState((formData.bankdetails && formData.bankdetails[index] && formData.bankdetails[index].confirmAccountNumber) || formData?.bankdetails?.confirmAccountNumber || value?.existingDataSet?.bankdetails?.confirmAccountNumber  || "");
  const [ifscCode , setIfscCode ] = useState((formData.bankdetails && formData.bankdetails[index] && formData.bankdetails[index].ifscCode) || formData?.bankdetails?.ifscCode || value?.existingDataSet?.bankdetails?.ifscCode  || "");
  const [bankName , setBankName ] = useState((formData.bankdetails && formData.bankdetails[index] && formData.bankdetails[index].bankName) || formData?.bankdetails?.bankName || value?.existingDataSet?.bankdetails?.bankName  || "");
  const [bankBranchName , setBankBranchName ] = useState((formData.bankdetails && formData.bankdetails[index] && formData.bankdetails[index].bankBranchName) || formData?.bankdetails?.bankBranchName || value?.existingDataSet?.bankdetails?.bankBranchName  || "");
  const [accountHolderName , setAccountHolderName ] = useState((formData.bankdetails && formData.bankdetails[index] && formData.bankdetails[index].accountHolderName) || formData?.bankdetails?.accountHolderName || value?.existingDataSet?.bankdetails?.accountHolderName  || "");

  const tenantId = Digit.ULBService.getCurrentTenantId();
  const stateId = Digit.ULBService.getStateId();
  const [showToast, setShowToast] = useState(null);

  useEffect(() => {
    if (ifscCode.length === 11 && !bankName && !bankBranchName) {
      fetch(`https://ifsc.razorpay.com/${ifscCode}`)
        .then(response => response.json())
        .then(data => {
          if (data && data.BANK && data.BRANCH) {
            setBankName(data.BANK);
            setBankBranchName(data.BRANCH);
            setShowToast({ error: false, label: t("CHB_IFSC_CODE_VALID") });
          } else {
            setShowToast({ error: true, label: t("CHB_IFSC_CODE_INVALID") });
          }
        })
        .catch(() => {
          setShowToast({ error: true, label: t("CHB_IFSC_CODE_INVALID") });
        });
      }
    else {
      if(ifscCode.length === 11 && bankName && bankBranchName){
        setBankName(bankName);
        setBankBranchName(bankBranchName);
      }
      else{
      setBankName("");
      setBankBranchName("");
      }
    }
  }, [ifscCode]);

  useEffect(() => {
    if (accountNumber && confirmAccountNumber && accountNumber === confirmAccountNumber) {
      setShowToast({ error: false, label: t("CHB_ACCOUNT_NUMBERS_MATCH") });
    }
  }, [accountNumber, confirmAccountNumber, t]);
  function setApplicantAccountNumber(e) {
    const input = e.target.value.replace(/\D/g, ''); // Replace non-digit characters
    if (input.length <= 16) {
      setAccountNumber(input);
    }
  }
  function setApplicantConfirmAccountNumber(e) {
    const input = e.target.value.replace(/\D/g, ''); // Replace non-digit characters
    if (input.length <= 16) {
      setConfirmAccountNumber(input);
    }
  }
  function setApplicantIfscCode(e) {
    const input = e.target.value.replace(/[^a-zA-Z0-9]/g, ''); // Remove non-alphanumeric characters
    if (input.length <= 11) {
      setIfscCode(input);
    }
  }
  function setApplicantBankName(e) {
    setBankName(e.target.value);
  }
  function setApplicantBankBranchName(e) {
    setBankBranchName(e.target.value);
  }
  function setApplicantAccountHolderName(e) {
    const input = e.target.value.replace(/[^a-zA-Z\s]/g, '');
    setAccountHolderName(input);
  }
  
  

  const goNext = () => {
    if (accountNumber !== confirmAccountNumber) {
      setShowToast({ error: true, label: t("CHB_ACCOUNT_NUMBERS_DO_NOT_MATCH") });
      return;
    }
    let owner = formData.bankdetails && formData.bankdetails[index];
    let ownerStep;
    if (userType === "citizen") {
      ownerStep = { ...owner,accountNumber ,confirmAccountNumber,ifscCode,bankName,bankBranchName,accountHolderName};
      onSelect(config.key, { ...formData[config.key], ...ownerStep }, false, index);
    } else {
      
      ownerStep = { ...owner,accountNumber ,confirmAccountNumber,ifscCode,bankName,bankBranchName,accountHolderName };
      onSelect(config.key, ownerStep, false,index);
    }

  };

  // The accordion is validated with the other sections, so the standalone Skip action is inactive.
  // const onSkip = () => onSelect();

  
  useEffect(() => {
    if (showToast) {
      const timer = setTimeout(() => {
        setShowToast(null);
      }, 1000); // Close toast after 1 seconds

      return () => clearTimeout(timer); // Clear timer on cleanup
    }
  }, [showToast]);

  useEffect(() => {
    if (userType === "citizen") {
      goNext();
    }
  }, []);
  // Date summary used by the inactive standalone header.
  // const formatSlotDetails = (slots) => {
  //   const sortedSlots = slots.sort((a, b) => new Date(a.bookingDate) - new Date(b.bookingDate));
  //   const firstDate = sortedSlots[0]?.bookingDate;
  //   const lastDate = sortedSlots[sortedSlots.length - 1]?.bookingDate;
  //   if(firstDate===lastDate){
  //     return `${sortedSlots[0]?.name} (${firstDate})`;
  //   }
  //   else{
  //   return `${sortedSlots[0]?.name} (${firstDate} - ${lastDate})`;
  //   }
  // };

  return (
   
    <React.Fragment>
      
    {/* Standalone header is inactive. The wizard supplies the timeline, reservation timer, and policy.
    {!embedded && <>
{
      window.location.href.includes("/citizen") ?
 <Timeline currentStep={4} />
    : <Timeline currentStep={4} />
    }
   <Card>
        <CardSubHeader>
        <div className="chb-chbaddress-details-fullwidth">
          {value?.bookingSlotDetails && value.bookingSlotDetails.length > 0
            ? formatSlotDetails(value.bookingSlotDetails)
            : null}
            <TimerValues timerValues={value?.existingDataSet?.timervalue?.timervalue} SlotSearchData={value?.searchData} draftId={value?.existingDataSet?.draftId} />
          </div>
        </CardSubHeader>
        <ChbCancellationPolicy slotDetail={value?.bookingSlotDetails} SlotSearchData={value}/>
      </Card>
      </>}
      */}
  
    <CHBSectionForm embedded
      config={config}
      onSelect={goNext}

      t={t}
      isDisabled={!accountNumber || !confirmAccountNumber || !ifscCode || !bankName || !bankBranchName || !accountHolderName || accountNumber !== confirmAccountNumber }
    >
      
      <div className="chb-detail-fields">
        {/* Keep the refund heading above both bank-detail columns. */}
        <div className="chb-flow-wide">
          <CardText className="chb-bank-refund-heading">{t("CHB_BANK_DETAILS_FOR_REFUND")}</CardText>
            {/* Standalone heading retained for reference. <CardSubHeader>{t("CHB_BANK_DETAILS_FOR_REFUND")}</CardSubHeader> */}
        </div>
        <div>
        {/* The account number sits beside its confirmation so both are visible together. */}
        <CardLabel>{`${t("CHB_ACCOUNT_NUMBER")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput
          t={t}
          type={"text"}
          isMandatory={false}
          optionKey="i18nKey"
          name="accountNumber"
          value={accountNumber}
          onChange={setApplicantAccountNumber}
          minLength={8}
          maxLength={16}
          className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : ""}
          placeholder={"Enter Account Number"}
          ValidationRequired = {true}
          {...(validation = {
            // isRequired: true,
            pattern:  "[0-9]{8,16}",
            type: "text",
            title: t("CHB_INVALID_ACCOUNT_NUMBER"),
          })}
         
        />
        </div>

        <div>
        {/* The confirmation field completes the account-number row. */}
        <CardLabel>{`${t("CHB_CONFIRM_ACCOUNT_NUMBER")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput
          t={t}
          type={"text"}
          isMandatory={false}
          optionKey="i18nKey"
          name="confirmAccountNumber"
          value={confirmAccountNumber}
          className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : ""}
          placeholder={"Enter Confirm Account Number"}
          onChange={setApplicantConfirmAccountNumber}
          minLength={8}
          maxLength={16}
          ValidationRequired = {true}
          {...(validation = {
            // isRequired: true,
            pattern: "[0-9]{8,16}",
            type: "text",
            title: t("CHB_INVALID_CONFIRM_ACCOUNT_NUMBER"),
          })}
         
        />
        </div>

        <div>
        {/* The IFSC field starts the row with the bank name. */}
        <CardLabel>{`${t("CHB_IFSC_CODE")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput
            t={t}
            type={"text"}
            isMandatory={false}
            optionKey="i18nKey"
            name="ifscCode"
            value={ifscCode}
            placeholder={"Enter IFSC Code"}
            className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : ""}
            onChange={setApplicantIfscCode}
            maxLength={11}
            ValidationRequired={true}
            {...(validation = {
              pattern: "[a-zA-Z0-9]{11}",
              type: "text",
              title: t("CHB_INVALID_IFSC_CODE"),
            })}
          />
        </div>

        <div>
        {/* Bank name sits with its IFSC, including lookup results. */}
        <CardLabel>{`${t("CHB_BANK_NAME")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput
            t={t}
            type={"text"}
            isMandatory={false}
            optionKey="i18nKey"
            name="bankName"
            placeholder={"Bank Name Auto Select"}
            className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : ""}
            value={bankName}
            onChange={setApplicantBankName}
            disabled={true}
          />
        </div>

        <div className="chb-flow-wide">
        {/* Branch name spans the row to accommodate longer names. */}
        <CardLabel>{`${t("CHB_BANK_BRANCH_NAME")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput
            t={t}
            type={"text"}
            isMandatory={false}
            optionKey="i18nKey"
            name="bankBranchName"
            value={bankBranchName}
            className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : ""}
            placeholder={"Bank Branch Name Auto Select"}
            onChange={setApplicantBankBranchName}
            disabled={true}
          />
        </div>
        <div className="chb-flow-wide">
        {/* The account-holder field uses the final full-width row. */}
        <CardLabel>{`${t("CHB_ACCOUNT_HOLDER_NAME")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput
          t={t}
          type={"text"}
          isMandatory={false}
          optionKey="i18nKey"
          name="accountHolderName"
          value={accountHolderName}
          className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : ""}
          placeholder={"Enter Account Holder Name"}
          onChange={setApplicantAccountHolderName}
          ValidationRequired = {true}
          {...(validation = {
            // isRequired: true,
            pattern: "^[a-zA-Z ]+$",
            type: "text",
            title: t("CHB_INVALID_ACCOUNT_HOLDER_NAME"),
          })}
         
        />
        </div>
      </div>
    </CHBSectionForm>
    {showToast && (
        <Toast
          error={showToast.error}
          warning={showToast.warning}
          label={t(showToast.label)}
          onClose={() => {
            setShowToast(null);
          }}
        />
      )}
    </React.Fragment>
  );
};

export default CHBBankDetails ;
