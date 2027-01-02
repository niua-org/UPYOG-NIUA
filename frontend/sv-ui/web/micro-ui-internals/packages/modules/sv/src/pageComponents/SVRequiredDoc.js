import { Card, CardHeader, CardSubHeader, CardText, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";
import { stringReplaceAll } from "../utils";

// First page which will render and shows the Pre-requistes to fill the application Form
const SVRequiredDoc = ({ t, onSelect, applicationWizard }) => {
  const stateId = Digit.ULBService.getStateId();
  sessionStorage.removeItem("docReqScreenByBack");


  const { isLoading, data: Documentsob = {} } = Digit.Hooks.sv.useSVDoc(stateId, "StreetVending", "Documents");
  const docs = Documentsob?.StreetVending?.Documents;

  if (applicationWizard) {
    return (
      <section className="sv-application-documents" aria-labelledby="sv-required-documents-title">
        <div className="sv-application-documents-heading">
          <h1 id="sv-required-documents-title">{t("SV_REQ_SCREEN_LABEL")}</h1>
        </div>
        <div className="sv-application-documents-panel">
          <p>{t("SV_DOC_REQ_SCREEN_LABEL_TEXT")}</p>
          <p className="sv-application-documents-format">{t("SV_DOCUMENT_ACCEPTED_PDF_JPG_PNG")}</p>
          <p className="sv-application-documents-format">
            {t("SV_DOCUMENT_MAX_FILE_SIZE")}
          </p>
          {isLoading && <Loader />}
          {Array.isArray(docs) && (
            <div className="sv-application-document-groups">
              {docs.map(({ code, dropdownData }) => (
                <section key={code}>
                  <h2>{t(stringReplaceAll(code, ".", "_"))}</h2>
                  <ul>
                    {dropdownData?.map(({ code: documentCode }) => (
                      <li key={documentCode}>{t(stringReplaceAll(documentCode, ".", "_"))}</li>
                    ))}
                  </ul>
                </section>
              ))}
            </div>
          )}
          <div className="sv-application-documents-actions">
            <small>{t("SV_DOC_REQ_SCREEN_SUB_TEXT")}</small>
            <button type="button" onClick={onSelect}>{t("COMMON_NEXT")}</button>
          </div>
        </div>
      </section>
    );
  }

  return (
    <React.Fragment>
      <Card>
        <CardHeader>{t("MODULE_SV")}</CardHeader>
        <div>
          <CardText className={"primaryColor"}>{t("SV_DOC_REQ_SCREEN_SUB_HEADER")}</CardText>
          <CardText className={"primaryColor"}>{t("SV_DOC_REQ_SCREEN_TEXT")}</CardText>
          <CardText className={"primaryColor"}>{t("SV_DOC_REQ_SCREEN_SUB_TEXT")}</CardText>
          <CardSubHeader>{t("SV_REQ_SCREEN_LABEL")}</CardSubHeader>
          <CardText className={"primaryColor"}>{t("SV_DOC_REQ_SCREEN_LABEL_TEXT")}</CardText>
          <CardText className={"primaryColor"}>{t('SV_DOCUMENT_ACCEPTED_PDF_JPG_PNG')}</CardText>
          <div>
            {isLoading && <Loader />}
            {Array.isArray(docs)
              ?
              docs.map(({ code, dropdownData }, index) => (
                <div key={index}>
                  <CardSubHeader>
                    {index + 1}. {t(stringReplaceAll(code, ".", "_"))}
                  </CardSubHeader>
                  {dropdownData.map((dropdownData, dropdownIndex) => (
                    <CardText className={"primaryColor"} key={dropdownIndex}>
                      {`${dropdownIndex + 1}`}. {t(stringReplaceAll(dropdownData?.code, ".", "_"))}
                    </CardText>
                  ))}
                </div>
              ))
              : null}
          </div>
        </div>
        <span>
          <SubmitBar label={t("COMMON_NEXT")} onSubmit={onSelect} />
        </span>
      </Card>
    </React.Fragment>
  );
};

export default SVRequiredDoc;
