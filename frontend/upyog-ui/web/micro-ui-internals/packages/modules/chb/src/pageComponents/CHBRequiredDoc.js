import { Card, CardSubHeader, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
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
    <CardSubHeader><h3>{t("CHB_REQ_SCREEN_LABEL")}</h3></CardSubHeader>
    <div className="chb-flow-notice">{t("CHB_UPLOAD_RESTRICTIONS_TYPES")}<br />{t("CHB_UPLOAD_RESTRICTIONS_SIZE")}</div>
    {isLoading && <Loader />}
    {docs?.map(({ code, dropdownData }, index) => <div className="chb-flow-proof" key={code}>
      <strong>{index + 1}. {t("CHB_" + stringReplaceAll(code, ".", "_"))}</strong>
      <p>{dropdownData?.map((option) => t("CHB_" + stringReplaceAll(option.code, ".", "_"))).join(" · ")}</p>
    </div>)}
  </Card>;

  return (
    <Card className="chb-flow-card chb-required-documents" role="region" aria-labelledby="chb-required-documents-title">
      <div className="chb-flow-card-heading chb-flow-actions">
        <h1 id="chb-required-documents-title">{t("CHB_REQ_SCREEN_LABEL")}</h1>
        {showTimer && (
          <div className="chb-flow-timer-desktop">
            <small>{t("CS_TIME_REMAINING")}</small>
            <TimerValues timerValues={value?.existingDataSet?.timervalue?.timervalue}
              SlotSearchData={value?.searchData} draftId={value?.existingDataSet?.draftId} />
          </div>
        )}
      </div>
      <div className="chb-flow-panel">
        <p>{t("CHB_DOC_REQ_SCREEN_LABEL_TEXT")}</p>
        <p className="chb-required-documents-format">{t("CHB_UPLOAD_RESTRICTIONS_SIZE")}</p>
        {isLoading && <Loader />}
        {Array.isArray(docs) && (
          <div className="chb-required-documents-groups">
            {docs.map(({ code, dropdownData }) => (
              <section key={code}>
                <h2>{t("CHB_" + stringReplaceAll(code, ".", "_"))}</h2>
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
          <small>{t("CHB_DOC_REQ_SCREEN_SUB_TEXT")}</small>
          <SubmitBar className="chb-flow-primary" onSubmit={onSelect} label={t("CHB_COMMON_NEXT")} />
        </div>
      </div>
    </Card>
  );
};

export default CHBRequiredDoc;
