import React from "react";
import { Card, CardHeader, CardSubHeader, CardText, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * First step of citizen GC registration.
 * Lists owner (and tenant) documents from MDMS so the owner can prepare uploads
 * before filling the form.
 */
const GCDocumentsRequired = ({ t, config, onSelect }) => {
  const stateId = Digit.ULBService.getStateId();
  const { isLoading, data } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Garbage",
    [{ name: "Documents" }, { name: "TenantRequiredDocuments" }],
    {
      select: (mdmsData) => mdmsData.Garbage,
    }
  );

  if (isLoading) {
    return <Loader />;
  }

  const ownerDocs = data.Documents.filter((doc) => doc.active !== false);
  const tenantDocs = data.TenantRequiredDocuments.filter((doc) => doc.active !== false);

  const renderDocList = (docs) =>
    docs.map((doc, index) => (
      <div className="gc-doc-req-group" key={doc.code}>
        <CardSubHeader>
          {index + 1}. {t(doc.code)}
        </CardSubHeader>
        {doc.dropdownData &&
          doc.dropdownData
            .filter((item) => item.active !== false)
            .map((item, itemIndex) => (
              <CardText className="gc-doc-req-item" key={item.code}>
                {itemIndex + 1}. {t(item.code)}
              </CardText>
            ))}
      </div>
    ));

  return (
    <Card className="gc-doc-req-card">
      <CardHeader>{t("GC_TITLE_SERVICE_REGISTRATION")}</CardHeader>
      <CardText className="gc-doc-req-lead">{t("GC_DOC_REQ_SCREEN_SUB_HEADER")}</CardText>
      <CardText className="gc-doc-req-lead">{t("GC_DOC_REQ_SCREEN_TEXT")}</CardText>
      <CardText className="gc-doc-req-lead">{t("GC_DOC_REQ_SCREEN_SUB_TEXT")}</CardText>

      <CardSubHeader className="gc-doc-req-section-title">{t("GC_DOC_REQ_SCREEN_LABEL")}</CardSubHeader>
      <CardText className="gc-doc-req-lead">{t("GC_DOC_REQ_SCREEN_LABEL_TEXT")}</CardText>
      <CardText className="gc-doc-req-note">{t("GC_DOC_REQ_CONDITIONAL_NOTE")}</CardText>

      {renderDocList(ownerDocs)}

      {tenantDocs.length > 0 && (
        <>
          <CardSubHeader className="gc-doc-req-section-title">{t("GC_DOC_REQ_TENANT_SECTION")}</CardSubHeader>
          <CardText className="gc-doc-req-lead">{t("GC_DOC_REQ_TENANT_NOTE")}</CardText>
          {renderDocList(tenantDocs)}
        </>
      )}

      <div className="gc-doc-req-actions">
        <SubmitBar label={t("COMMON_SAVE_NEXT")} onSubmit={() => onSelect(config.key, {}, false)} />
      </div>
    </Card>
  );
};

export default GCDocumentsRequired;
