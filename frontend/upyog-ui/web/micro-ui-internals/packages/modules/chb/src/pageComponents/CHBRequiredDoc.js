import { Card, CardText, CardLabel, CardSubHeader, Header, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";
import { stringReplaceAll } from "../utils";
import { TimerValues } from "../components/TimerValues";

/**
 * Displays required booking documents in the sidebar or as a wizard step.
 * @param {Object} props Document step props.
 * @param {boolean} [props.embedded=false] Displays the compact sidebar card.
 * @param {boolean} [props.showTimer=true] Shows the timer on the standalone step.
 * @param {function(string): string} props.t Translates document labels and instructions.
 * @param {Function} props.onSelect Advances the standalone step.
 * @param {Object} props.formData Booking form data containing the selected slot details.
 * @param {Object} [props.value] Slot details for the timer. Defaults to `formData.slotlist`.
 * @returns {React.ReactElement} The document requirements card or wizard step.
 */
const CHBRequiredDoc = ({ embedded = false, showTimer = true, t, onSelect, formData, value = formData.slotlist }) => {
  const stateId = Digit.ULBService.getStateId();
  // Only visiting the standalone document step resets the legacy Back flag.
  if (!embedded) sessionStorage.removeItem("docReqScreenByBack");

  const { isLoading, data: Documentsob = {}  } = Digit.Hooks.chb.useChbDocumentsMDMS(stateId, "CHB", "Documents");

  const docs = Documentsob?.CHB?.Documents;

  // The sidebar uses the same document requirements as the timed wizard step.
  if (embedded) return <Card className="chb-flow-card chb-flow-panel">
    <CardSubHeader>{t("CHB_REQ_SCREEN_LABEL")}</CardSubHeader>
    <div className="chb-flow-notice">{t("CHB_UPLOAD_RESTRICTIONS_TYPES")}<br />{t("CHB_UPLOAD_RESTRICTIONS_SIZE")}</div>
    {isLoading && <Loader />}
    {docs?.map(({ code, dropdownData }, index) => <div className="chb-flow-proof" key={code}>
      <CardText className="strong">{index + 1}. {t("CHB_" + stringReplaceAll(code, ".", "_"))}</CardText>
      <CardText className="p">{dropdownData?.map((option) => t("CHB_" + stringReplaceAll(option.code, ".", "_"))).join(" · ")}</CardText>
    </div>)}
  </section>;

  return (
    <Card className="chb-flow-card chb-required-documents" role="region">
      <div className="chb-flow-card-heading chb-flow-actions">
        <Header>{t("CHB_REQ_SCREEN_LABEL")}</Header>
        {showTimer && (
          <div className="chb-flow-timer-desktop">
            <CardText className="small">{t("CS_TIME_REMAINING")}</CardText>
            <TimerValues timerValues={value?.existingDataSet?.timervalue?.timervalue}
              SlotSearchData={value?.searchData} draftId={value?.existingDataSet?.draftId} />
          </div>
        )}
      </div>
      <div className="chb-flow-panel">
        <CardText className="p">{t("CHB_DOC_REQ_SCREEN_LABEL_TEXT")}</CardText>
        <CardText className="p">{t("CHB_UPLOAD_RESTRICTIONS_SIZE")}</CardText>
        {isLoading && <Loader />}
        {Array.isArray(docs) && (
          <div className="chb-required-documents-groups">
            {docs.map(({ code, dropdownData }) => (
              <section key={code}>
                <CardLabel className="h2">{t("CHB_" + stringReplaceAll(code, ".", "_"))}</CardLabel>
                <ul>
                  {dropdownData?.map((option) => (
                    <li key={option.code}>{t("CHB_" + stringReplaceAll(option.code, ".", "_"))}</li>
                  ))}
                </ul>
              </section>
            ))}
          </div>
        )}
        <div className="chb-flow-actions chb-flow-form-actions">
          <CardText className="small">{t("CHB_DOC_REQ_SCREEN_SUB_TEXT")}</CardText>
          <SubmitBar className="chb-flow-primary" onSubmit={onSelect} label={t("CHB_COMMON_NEXT")} />
        </div>
      </div>
    </Card>
  );
};

export default CHBRequiredDoc;
