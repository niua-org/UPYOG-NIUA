import { Card, CardHeader, CardSubHeader, CardText, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect } from "react";
import { stringReplaceAll } from "../utils";
import { TimerValues } from "../components/TimerValues";

/**
 * CHBRequiredDoc Component
 * 
 * This component is responsible for displaying the required documents information page for booking an advertisement in the CHB module.
 * It provides details about the required documents, upload restrictions, and document requirements.
 * 
 * Props:
 * - `t`: Translation function for internationalization.
 * - `config`: Configuration object for the form step.
 * - `onSelect`: Callback function triggered when the form step is completed.
 * - `userType`: Type of the user (e.g., employee or citizen).
 * - `formData`: Existing form data to prefill the fields.
 * 
 * Variables:
 * - `tenantId`: The current tenant ID fetched using the Digit ULB Service.
 * - `stateId`: The state ID fetched using the Digit ULB Service.
 * - `Documentsob`: The fetched document metadata from MDMS for the CHB module.
 * - `docs`: The list of required documents extracted from the fetched metadata.
 * 
 * Hooks:
 * - `Digit.Hooks.chb.useChbDocumentsMDMS`: Custom hook to fetch the list of required documents from MDMS.
 * 
 * Logic:
 * - Removes the `docReqScreenByBack` session storage item to ensure a fresh state for the document requirements screen.
 * - Fetches the list of required documents from MDMS based on the state ID and module name.
 * - Displays the required document details, upload restrictions, and additional information using translated text.
 * 
 * Functions:
 * - `onSave`: Placeholder function for saving data (currently empty).
 * - `goNext`: Triggers the `onSelect` callback to proceed to the next step.
 * 
 * Returns:
 * - A React fragment containing a card component that displays the required document details, upload restrictions, and additional information.
 */
const CHBRequiredDoc = ({ embedded = false, t, onSelect, formData, value = formData.slotlist }) => {
  const stateId = Digit.ULBService.getStateId();
  // Only visiting the standalone document step resets the legacy Back flag.
  if (!embedded) sessionStorage.removeItem("docReqScreenByBack");
  
 
  const { isLoading, data: Documentsob = {}  } = Digit.Hooks.chb.useChbDocumentsMDMS(stateId, "CHB", "Documents");

  const docs = Documentsob?.CHB?.Documents;

  // The sidebar uses the same document requirements as the timed wizard step.
  if (embedded) return <section className="chb-flow-card chb-flow-panel">
    <h3>{t("CHB_REQ_SCREEN_LABEL")}</h3>
    <p>{t("CHB_REQ_SCREEN_LABEL_TEXT")}</p>
    <div className="chb-flow-notice">{t("CHB_UPLOAD_RESTRICTIONS_TYPES")}<br />{t("CHB_UPLOAD_RESTRICTIONS_SIZE")}</div>
    {isLoading && <Loader />}
    {docs?.map(({ code, dropdownData }, index) => <div className="chb-flow-proof" key={code}>
      <strong>{index + 1}. {t("CHB_" + stringReplaceAll(code, ".", "_"))}</strong>
      <p>{dropdownData?.map((option) => t("CHB_" + stringReplaceAll(option.code, ".", "_"))).join(" · ")}</p>
    </div>)}
  </section>;

  return (
    <React.Fragment>
      <Card>
      <div className="chb-chbaddress-details-fullwidth">
        <CardHeader>{t("MODULE_CHB")}</CardHeader>
        <CardSubHeader>
          <TimerValues timerValues={value?.existingDataSet?.timervalue?.timervalue} SlotSearchData={value?.searchData} draftId={value?.existingDataSet?.draftId} />
        </CardSubHeader>
      </div>
        <div>
         <CardText className={"primaryColor"}>{t("CHB_DOC_REQ_SCREEN_SUB_HEADER")}</CardText>
          <CardText className={"primaryColor"}>{t("CHB_DOC_REQ_SCREEN_TEXT")}</CardText>
          <CardText className={"primaryColor"}>{t("CHB_DOC_REQ_SCREEN_SUB_TEXT")}</CardText>
          <CardSubHeader>{t("CHB_REQ_SCREEN_LABEL")}</CardSubHeader>
          <CardText className={"primaryColor"}>{t("CHB_DOC_REQ_SCREEN_LABEL_TEXT")}</CardText>
          <CardText className={"primaryColor"}>{t('CHB_UPLOAD_RESTRICTIONS_TYPES')}</CardText>
          <CardText className={"primaryColor"}>{t('CHB_UPLOAD_RESTRICTIONS_SIZE')}</CardText>
          <div>
            {isLoading && <Loader />}
            {Array.isArray(docs)
              ? 
                docs.map(({ code, dropdownData }, index) => ( 
                    <div key={index}>
                      <CardSubHeader>
                        {index + 1}. {t("CHB_" + stringReplaceAll(code, ".", "_"))}
                      </CardSubHeader>
                      {dropdownData.map((dropdownData, dropdownIndex) => (
                        <CardText className={"primaryColor"}>
                          {`${dropdownIndex + 1}`}. {t("CHB_" + stringReplaceAll(dropdownData?.code, ".", "_"))}
                        </CardText>
                      ))}
                    </div>
                  ))
              : null}
          </div>
        </div>
        <span>
          <SubmitBar label={t("CHB_COMMON_NEXT")} onSubmit={onSelect} />
        </span>
      </Card>
    </React.Fragment>
  );
};

export default CHBRequiredDoc;