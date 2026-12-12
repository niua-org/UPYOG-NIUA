import React, { useState } from "react";
import { useTranslation } from "react-i18next";
import { Card, CardHeader, CardText, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import DocumentUploadCard from "../utils/DocumentUploadCard";
import { profileStyles } from "../utils/profileStyles";

/**
 * Collects the applicant's uploaded, self-attested family certificate.
 *
 * @param {Object} props
 * @param {Object} props.config - Wizard step configuration.
 * @param {Function} props.onSelect - Advances the wizard with the uploaded certificate.
 * @param {Function} props.onUpdate - Persists certificate data in the wizard form state.
 * @param {Object} props.formData - Current wizard data, including any previously uploaded certificate.
 * @returns {React.ReactElement} Self-attested document upload step.
 */
const FamilySelfAttested = ({ config, onSelect, onUpdate, formData }) => {
  const { t } = useTranslation();
  const [certificate, setCertificate] = useState(formData?.selfAttested?.certificate || null);
  const stateId = Digit.ULBService.getStateId() || Digit.ULBService.getCurrentTenantId() || "pg";

  const handleFileChange = (file) => {
    setCertificate(file);
    onUpdate(config.key, { certificate: file });
  };

  return (
    <Card>
      <CardHeader>{t("Self Attested")}</CardHeader>
      <CardText className="primaryColor">
        {t("FAMILY_SELF_ATTESTED_INSTRUCTIONS", { defaultValue: "Upload the signed, self-attested family certificate." })}
      </CardText>
      <DocumentUploadCard
        label={t("FAMILY_SELF_ATTESTED_DOCUMENT", { defaultValue: "Self-attested certificate" })}
        required
        showTypeSelector={false}
        file={certificate}
        onFileChange={handleFileChange}
        t={t}
        stateId={stateId}
      />
      <div style={{ ...profileStyles.actions, marginTop: 24 }}>
        <SubmitBar
          label={t("COMMON_SAVE_NEXT")}
          onSubmit={() => onSelect(config.key, { certificate })}
          disabled={!certificate?.fileStoreId}
        />
      </div>
    </Card>
  );
};

export default FamilySelfAttested;
