import { Loader, SubmitBar, CardHeader, CardSubHeader, CardSectionHeader, CardText } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";
import { stringReplaceAll } from "../utils";
import { TimerValues } from "../components/TimerValues";

/**
 * Displays the list of required documents and upload restrictions either as a standalone wizard step
 * or embedded inside the booking sidebar.
 *
 * @param {Object} props Component props.
 * @param {boolean} [props.embedded=false] Whether rendered inside `BookingSidebar`.
 * @param {boolean} [props.showTimer=true] Whether to display the reservation timer in standalone mode.
 * @param {Function} props.t Translation function.
 * @param {Function} [props.onSelect] Callback to advance to the booking details step.
 * @param {Object} [props.formData={}] Booking wizard session state.
 * @param {Object} [props.value] Selected advertisement cart state.
 * @returns {React.ReactElement} Required documents section.
 */
const ADSRequiredDoc = ({
  embedded = false,
  showTimer = true,
  t,
  onSelect,
  formData,
  value = formData.adslist,
}) => {
  const stateId = Digit.ULBService.getStateId();
  if (!embedded) sessionStorage.removeItem("docReqScreenByBack");

  const { isLoading, data: Documentsob = {} } = Digit.Hooks.ads.useADSDocumentsMDMS(stateId, "Advertisement", "Documents");
  const docs = Documentsob?.Advertisement?.Documents;

  // Strip redundant category prefixes ("Address Proof - ", "Identity Proof - ") since each group heading already states it.
  const formatDocOption = (optionCode) =>
    t("ADS_" + stringReplaceAll(optionCode, ".", "_")).replace(/^(Address Proof|Identity Proof)\s*[-–—:]\s*/i, "");

  // Embedded mode renders a compact proof checklist in BookingSidebar; standalone mode renders the full wizard step.
  if (embedded) {
    return (
      <section className="ads-flow-card ads-flow-panel">
        <CardSubHeader>{t("ADS_REQ_SCREEN_LABEL")}</CardSubHeader>
        <div className="ads-flow-notice">
          {t("ADS_UPLOAD_RESTRICTIONS_TYPES")}
          <br />
          {t("ADS_UPLOAD_RESTRICTIONS_SIZE")}
        </div>
        {isLoading && <Loader />}
        {docs?.map(({ code, dropdownData }, index) => (
          <div className="ads-flow-proof" key={code}>
            <strong>
              {index + 1}. {t("ADS_" + stringReplaceAll(code, ".", "_"))}
            </strong>
            <ul>
              {dropdownData?.map((option, optIdx) => (
                <li key={option?.code || optIdx}>{formatDocOption(option.code)}</li>
              ))}
            </ul>
          </div>
        ))}
      </section>
    );
  }

  return (
    <section className="ads-flow-card ads-required-documents" aria-labelledby="ads-required-documents-title">
      <div className="ads-flow-card-heading ads-flow-actions">
        <CardHeader>{t("ADS_REQ_SCREEN_LABEL")}</CardHeader>
        {showTimer && (
          <div className="ads-flow-timer-desktop">
            <small>{t("CS_TIME_REMAINING")}</small>
            <TimerValues
              timerValues={value?.existingDataSet?.timervalue?.timervalue}
              SlotSearchData={value?.cartDetails}
              draftId={value?.existingDataSet?.draftId}
            />
          </div>
        )}
      </div>
      <div className="ads-flow-panel">
        <CardText>{t("ADS_DOC_REQ_SCREEN_SUB_HEADER")}</CardText>
        <CardText className="ads-required-documents-format">{t("ADS_DOC_REQ_SCREEN_LABEL_TEXT")}</CardText>
        <CardText className="ads-required-documents-format">
          {t("ADS_UPLOAD_RESTRICTIONS_TYPES")} · {t("ADS_UPLOAD_RESTRICTIONS_SIZE")}
        </CardText>
        {isLoading && <Loader />}
        {Array.isArray(docs) && (
          <div className="ads-required-documents-groups">
            {docs.map(({ code, dropdownData }) => (
              <section key={code}>
                <CardSectionHeader>{t("ADS_" + stringReplaceAll(code, ".", "_"))}</CardSectionHeader>
                <ul>
                  {dropdownData?.map((option, dropdownIndex) => (
                    <li key={option?.code || dropdownIndex}>{formatDocOption(option?.code)}</li>
                  ))}
                </ul>
              </section>
            ))}
          </div>
        )}
        <div className="ads-flow-actions ads-flow-form-actions">
          <small>{t("ADS_DOC_REQ_SCREEN_SUB_TEXT")}</small>
          <SubmitBar label={t("ADS_COMMON_NEXT")} className="ads-flow-primary" onSubmit={onSelect} />
        </div>
      </div>
    </section>
  );
};

export default ADSRequiredDoc;
