import "../../css/ndc.css";
import React from "react";
import { SubmitBar, CheckBox } from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";
import NDCDocument from "../components/NDCDocument";

/**
 * Renders the Step 3 NDC application summary screen with inline edit triggers
 * for Applicant/Application Details and Supporting Documents.
 *
 * @param {Object} props - Component props.
 * @param {Object} props.formData - Accumulated Redux form data across all NDC steps.
 * @param {Function} props.goNext - Callback invoked to submit the application from the summary step.
 * @param {Function} props.onGoBack - Fallback callback to navigate to the previous step.
 * @param {Function} [props.onEditStep] - Direct step-jump handler invoked by section edit buttons.
 * @returns {JSX.Element} Summary view and confirmation actions.
 */
const NDCSummary = ({ formData, goNext, onGoBack, onEditStep }) => {
  const { t } = useTranslation();

  /*
   * =========================================================
   * FORM DATA
   * =========================================================
   */

  const propertyDetails = formData?.NDCDetails?.PropertyDetails || {};

  const ndcReasonData = formData?.NDCDetails?.NDCReason;

  const docs = formData?.DocummentDetails?.documents?.documents || [];

  /*
   * =========================================================
   * APPLICANT DETAILS
   * =========================================================
   */

  const fullName = propertyDetails?.firstName || "NA";

  const mobileNumber = propertyDetails?.mobileNumber || "NA";

  const email = propertyDetails?.email || "NA";

  /*
   * =========================================================
   * APPLICATION DETAILS
   * =========================================================
   */

  const address = propertyDetails?.address || "NA";

  const remarks = propertyDetails?.remarks || "NA";

  const propertyId = formData?.NDCDetails?.cpt?.id || formData?.NDCDetails?.cpt?.details?.propertyId || "NA";

  const waterConnection = propertyDetails?.waterConnection || [];

  const sewerageConnection = propertyDetails?.sewerageConnection || [];

  const tradeLicense = propertyDetails?.tradeLicense || [];

  /*
   * =========================================================
   * NDC REASON
   * =========================================================
   */

  const ndcReason = ndcReasonData?.i18nKey === "OTHERS" ? t(ndcReasonData?.reason || "") : ndcReasonData?.i18nKey ? t(ndcReasonData.i18nKey) : "NA";

  /*
   * =========================================================
   * CONNECTION DISPLAY
   * =========================================================
   */

  const waterConnectionValue =
    waterConnection?.length > 0
      ? waterConnection
          .map((item) => item?.connectionNo)
          .filter(Boolean)
          .join(", ") || "NA"
      : "NA";

  const sewerageConnectionValue =
    sewerageConnection?.length > 0
      ? sewerageConnection
          .map((item) => item?.connectionNo)
          .filter(Boolean)
          .join(", ") || "NA"
      : "NA";

  const tradeLicenseValue =
    tradeLicense?.length > 0
      ? tradeLicense
          .map((item) => item?.connectionNo)
          .filter(Boolean)
          .join(", ") || "NA"
      : propertyDetails?.tlNumber || "NA";

  /*
   * =========================================================
   * PAGE STYLES
   * =========================================================
   */

  /*
   * =========================================================
   * SUMMARY CARD
   * =========================================================
   */

  /*
   * =========================================================
   * TITLE
   * =========================================================
   */

  /*
   * =========================================================
   * SECTION STYLES
   * =========================================================
   */

  /*
   * =========================================================
   * ROW STYLES
   * =========================================================
   */

  /*
   * =========================================================
   * DOCUMENT STYLES
   * =========================================================
   */

  /*
   * =========================================================
   * DECLARATION
   * =========================================================
   */

  /*
   * =========================================================
   * SUBMIT
   * =========================================================
   */

  /*
   * =========================================================
   * HELPERS
   * =========================================================
   */

  const renderValue = (value) => {
    if (value === undefined || value === null || value === "") {
      return "NA";
    }

    return value;
  };

  const renderLabel = (label, value) => (
    <div className="ndc-summary-row">
      <div className="ndc-summary-label">{label}</div>

      <div className="ndc-summary-value">{renderValue(value)}</div>
    </div>
  );

  const renderSectionHeader = (title, onEdit) => (
    <div className="ndc-summary-section-header">
      <div className="ndc-summary-section-title">{title}</div>

      <button className="ndc-summary-edit-button" type="button" title={t("Edit")} onClick={onEdit}>
        ✎
      </button>
    </div>
  );

  /*
   * =========================================================
   * EDIT
   * =========================================================
   */

  /**
   * Navigates back to a specific step when triggered from a section edit button,
   * or falls back to `onGoBack` for the bottom Back button.
   *
   * @param {number} [targetStep] - Optional stepper step index (`1` for application details, `2` for documents).
   * @returns {void}
   */
  const handleEdit = (targetStep) => {
    if (targetStep && typeof onEditStep === "function") {
      onEditStep(targetStep);
      return;
    }
    if (typeof onGoBack === "function") {
      onGoBack();
    }
  };

  /*
   * =========================================================
   * SUBMIT
   * =========================================================
   */

  const handleSubmit = () => {
    if (typeof goNext === "function") {
      goNext();
    }
  };

  /*
   * =========================================================
   * RENDER
   * =========================================================
   */

  return (
    <div className="ndc-summary-page">
      {/* ===================================================
          SUMMARY CARD
          Back button intentionally removed
      ==================================================== */}

      <div className="ndc-summary-card">
        {/* =================================================
            HEADER
        ================================================== */}

        <h2 className="ndc-summary-title">{t("Summary")}</h2>

        <div className="ndc-summary-subtitle">{t("Check Your Details")}</div>

        {/* =================================================
            APPLICANT DETAILS
        ================================================== */}

        <div className="ndc-summary-section">
          {renderSectionHeader(t("Applicant Details"), () => handleEdit(1))}

          {renderLabel(t("Full Name"), fullName)}

          {renderLabel(t("Mobile Number"), mobileNumber)}

          {renderLabel(t("Email ID"), email)}
        </div>

        {/* =================================================
            APPLICATION DETAILS
        ================================================== */}

        <div className="ndc-summary-section">
          {renderSectionHeader(t("Application Details"), () => handleEdit(1))}

          {renderLabel(t("Address"), address)}

          {renderLabel(t("NDC Reason"), ndcReason)}

          {renderLabel(t("Remarks"), remarks)}

          {renderLabel(t("Water Connection"), waterConnectionValue)}

          {renderLabel(t("Sewerage Connection"), sewerageConnectionValue)}

          {renderLabel(t("Trade License"), tradeLicenseValue)}

          {renderLabel(t("Property ID"), propertyId)}
        </div>

        {/* =================================================
            DOCUMENTS
        ================================================== */}

        <div className="ndc-summary-section">
          {renderSectionHeader(t("Documents"), () => handleEdit(2))}

          {docs?.length > 0 ? (
            <div className="ndc-document-list">
              {docs.map((doc, index) => (
                <div className="ndc-document-item" key={`${doc?.documentType || "document"}-${index}`}>
                  <NDCDocument value={docs} Code={doc?.documentType} index={index} formData={formData} />
                </div>
              ))}
            </div>
          ) : (
            <div className="ndc-summary-document-label">{t("TL_NO_DOCUMENTS_MSG")}</div>
          )}
        </div>

        {/* =================================================
            DECLARATION
        ================================================== */}

        <div className="citizen-ndc-declaration-wrap">
          <CheckBox label={t("NDC_FINAL_DECLARATION_MESSAGE")} styles={{ height: "auto" }} />
        </div>

        {/* =================================================
            SUBMIT BUTTON
        ================================================== */}

        <div className="ndc-summary-actions">
          {typeof onGoBack === "function" && (
            <button type="button" className="citizen-ndc-back-action-btn" onClick={() => handleEdit()}>
              {t("CS_COMMON_BACK") !== "CS_COMMON_BACK" ? t("CS_COMMON_BACK") : "Back"}
            </button>
          )}
          <SubmitBar label={t("Submit")} onSubmit={handleSubmit} />
        </div>
      </div>
    </div>
  );
};

export default NDCSummary;
