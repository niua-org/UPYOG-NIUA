import React, { useState } from "react";
import { useTranslation } from "react-i18next";
import { Card, CardHeader, CardText, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import DocumentUploadCard from "../utils/DocumentUploadCard";
import { profileStyles } from "../utils/profileStyles";
import MandatoryFieldsNote from "../utils/MandatoryFieldsNote";

/**
 * Collects the required signed copy of the family application form. The component
 * can render as a standalone wizard step or be embedded in the unified Preview page.
 *
 * @param {Object} props
 * @param {Object} props.config - Wizard step configuration; its key identifies the upload data.
 * @param {Function} [props.onSelect] - Advances the standalone wizard step after upload.
 * @param {Function} props.onUpdate - Persists the selected self-attested file in wizard form state.
 * @param {Object} props.formData - Current wizard data, including any previously uploaded file.
 * @param {boolean} [props.embedded=false] - Renders without standalone card header and Save & Next action when true.
 * @description Shows the missing-upload reminder below the required file control and,
 * in standalone mode, the remaining mandatory-field count beside Save & Next.
 * @returns {React.ReactElement} Self-attested application form upload.
 */
const FamilySelfAttested = ({ config, onSelect, onUpdate, formData, embedded = false }) => {
  const { t } = useTranslation();
  const [certificate, setCertificate] = useState(formData?.selfAttested?.certificate || null);
  const stateId = Digit.ULBService.getStateId() || Digit.ULBService.getCurrentTenantId() || "pg";
  const mandatoryFieldsRemaining = certificate?.fileStoreId ? 0 : 1;

  const handleFileChange = (file) => {
    setCertificate(file);
    onUpdate(config.key, { certificate: file });
  };

  const content = (
    <>
      {!embedded && (
        <CardHeader>
          {t("FAMILY_UPLOAD_SIGNED_SELF_ATTESTED_FORM")}
        </CardHeader>
      )}
      <CardText className="primaryColor">{t("FAMILY_SELF_ATTESTED_UPLOAD_INSTRUCTIONS")}</CardText>
      <DocumentUploadCard
        label={t("FAMILY_SELF_ATTESTED_APPLICATION_FORM")}
        required
        showTypeSelector={false}
        file={certificate}
        onFileChange={handleFileChange}
        t={t}
        stateId={stateId}
        showMandatoryFieldsNote
      />
      {!embedded && (
        <div style={{ ...profileStyles.actions, marginTop: 24 }}>
          <SubmitBar
            label={t("COMMON_SAVE_NEXT")}
            onSubmit={() => onSelect(config.key, { certificate })}
            disabled={!certificate?.fileStoreId}
          />
          <MandatoryFieldsNote remaining={mandatoryFieldsRemaining} t={t} />
        </div>
      )}
    </>
  );

  return embedded ? (
    <div className="family-preview-embedded-card">{content}</div>
  ) : (
    <Card>
      {content}
    </Card>
  );
};

export default FamilySelfAttested;
