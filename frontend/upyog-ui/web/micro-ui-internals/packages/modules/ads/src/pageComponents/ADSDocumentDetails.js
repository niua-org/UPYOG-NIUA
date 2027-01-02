import React, { useEffect, useState } from "react";
import { CardLabel, CardText, Dropdown, UploadFile, Toast, Loader, LabelFieldPair, CardSectionHeader } from "@nudmcdgnpm/digit-ui-react-components";
import ADSSectionForm from "../components/ADSSectionForm";

/**
 * Allows users to select document types and upload required proofs for an ADS application.
 *
 * @param {Object} props Component props.
 * @param {boolean} [props.embedded=false] Whether rendered inside the accordion `BookingDetails`.
 * @param {Function} props.t Translation function.
 * @param {Object} props.config Step configuration containing `key`.
 * @param {Function} props.onSelect Section submit callback.
 * @param {Object} props.formData Booking wizard session state.
 * @param {Object} [props.value] Selected advertisement cart state.
 * @returns {React.ReactElement} Document upload section.
 */
const ADSDocumentDetails = ({
  embedded = false,
  t,
  config,
  onSelect,
  formData,
  value = formData.adslist
}) => {
  const [documents, setDocuments] = useState(formData?.documents?.documents || value?.existingDataSet?.documents?.documents || []);
  const [error, setError] = useState(null);
  const [toast, setToast] = useState(null);
  const [enableSubmit, setEnableSubmit] = useState(true);
  const stateId = Digit.ULBService.getStateId();
  const {
    isLoading,
    data
  } = Digit.Hooks.ads.useADSDocumentsMDMS(stateId, "Advertisement", "Documents");
  const handleSubmit = () => {
    onSelect(config.key, { ...formData.documents, documents });
  };
  useEffect(() => {
    const requiredDocs = data?.Advertisement?.Documents?.filter((doc) => doc.required) || [];
    const missingRequired = requiredDocs.some(
      (doc) => !documents?.some((uploaded) => uploaded?.documentType?.includes(doc.code))
    );
    setEnableSubmit(missingRequired || !documents?.length);
  }, [documents, data]);
  // Omit Toast's duration prop (which adds a progress bar) and auto-dismiss after 1.5s like other ADS toasts.
  useEffect(() => {
    if (!toast) return undefined;
    const timer = setTimeout(() => setToast(null), 1500);
    return () => clearTimeout(timer);
  }, [toast]);
  return (
    <div>
      {!isLoading ? (
        <ADSSectionForm embedded={embedded} t={t} config={config} onSelect={handleSubmit} onSkip={() => onSelect()} isDisabled={enableSubmit}>
          <CardSectionHeader className="ads-documents-heading">{t("ADS_PROOF_OF_DOCUMENTS")}</CardSectionHeader>
          <CardText className="ads-document-proof-list">{t("ADS_UPLOAD_RESTRICTIONS_TYPES")}</CardText>
          <CardText className="ads-document-file-guidance">{t("ADS_UPLOAD_RESTRICTIONS_SIZE")}</CardText>
          <div className="ads-documents-grid">
            {data?.Advertisement?.Documents?.map((document, index) => (
              <ADSSelectDocument
                key={document?.code || index}
                document={document}
                t={t}
                setError={setError}
                setToast={setToast}
                setDocuments={setDocuments}
                documents={documents}
              />
            ))}
          </div>
          {error && <Toast label={error} onClose={() => setError(null)} error />}
          {toast && <Toast label={toast} onClose={() => setToast(null)} />}
        </ADSSectionForm>
      ) : (
        <Loader />
      )}
    </div>
  );
};
function ADSSelectDocument({
  t,
  document: doc,
  setDocuments,
  setError,
  setToast,
  documents,
  id
}) {
  const filteredDocument = documents?.filter(item => item?.documentType?.includes(doc?.code))[0];
  const user = Digit.UserService.getUser().info;
  const isEmployee = user?.type === "EMPLOYEE";
  const [selectedDocument, setSelectedDocument] = useState(
    filteredDocument
      ? {
          ...filteredDocument,
          active: true,
          code: filteredDocument?.documentType,
          i18nKey: "ADS_" + filteredDocument?.documentType.replaceAll(".", "_"),
        }
      : {}
  );
  const hasSelectedDocument = Boolean(selectedDocument?.code);
  const [file, setFile] = useState(null);
  const [uploadedFile, setUploadedFile] = useState(() => filteredDocument?.fileStoreId || null);
  const [isUploading, setIsUploading] = useState(false);
  function selectfile(e) {
    if (hasSelectedDocument && e.target.files[0]) setFile(e.target.files[0]);
  }
  const { dropdownData = [] } = doc;
  useEffect(() => {
    if (selectedDocument?.code) {
      setDocuments(prev => {
        const filteredDocumentsByDocumentType = prev?.filter(item => item?.documentType !== selectedDocument?.code);
        if (uploadedFile?.length === 0 || uploadedFile === null) {
          return filteredDocumentsByDocumentType;
        }
        const filteredDocumentsByFileStoreId = filteredDocumentsByDocumentType?.filter(item => item?.fileStoreId !== uploadedFile);
        return [...filteredDocumentsByFileStoreId, {
          documentType: selectedDocument?.code,
          fileStoreId: uploadedFile,
          documentUid: uploadedFile
        }];
      });
    }
  }, [uploadedFile, selectedDocument]);
  useEffect(() => {
    (async () => {
      setError(null);
      if (file) {
        if (file.size >= 5242880) {
          setError(t("CS_MAXIMUM_UPLOAD_SIZE_EXCEEDED"));
          // if (!formState.errors[config.key]) setFormError(config.key, { type: doc?.code });
        } else {
          try {
            setUploadedFile(null);
            setIsUploading(true);
            const response = await Digit.UploadServices.Filestorage("ADS", file, Digit.ULBService.getStateId());
            if (response?.data?.files?.length > 0) {
              setUploadedFile(response?.data?.files[0]?.fileStoreId);
              setError(null);
              setToast(t("CS_ACTION_FILEUPLOADED"));
            } else {
              setError(t("CS_FILE_UPLOAD_ERROR"));
            }
          } catch (err) {
            setError(t("CS_FILE_UPLOAD_ERROR"));
          } finally {
            setIsUploading(false);
          }
        }
      }
    })();
  }, [file]);
  return <div className="ads-document-group-card" data-ads-mandatory-missing={doc?.required && !uploadedFile ? "true" : undefined}>
      <LabelFieldPair>
          <CardLabel className="card-label-smaller">{t("ADS_" + doc?.code.replaceAll(".", "_"))} {doc?.required && <span className="check-page-link-button">*</span>}</CardLabel>
          <Dropdown className={`form-field ads-wizard-dropdown ${isEmployee ? "field-width--employee-50" : "field-width--full"}`} selected={selectedDocument} placeholder="Select" option={dropdownData.map(e => ({
        ...e,
        i18nKey: "ADS_" + e.code?.replaceAll(".", "_")
      }))} select={setSelectedDocument} optionKey="i18nKey" t={t} />
        </LabelFieldPair>
      <LabelFieldPair>
        <CardLabel className="card-label-smaller"></CardLabel>
        <div className="field ads-document-upload">
          <UploadFile disabled={!hasSelectedDocument} onUpload={selectfile} onDelete={() => {
          setUploadedFile(null);
        }} id={id} message={isUploading ? <div className="ads-document-details-row-center-flex">
                <Loader />
                <span>Uploading...</span>
              </div> : uploadedFile ? `1 ${t("CS_ACTION_FILEUPLOADED")}` : t("CS_ACTION_NO_FILEUPLOADED")} textStyles={{
          width: "100%"
        }} inputStyles={{
          width: "280px"
        }} accept=".pdf, .jpeg, .jpg, .png" //  to accept document of all kind
        buttonType="button" error={!uploadedFile} />
        </div>
      </LabelFieldPair>
      {/* Show the missing-file note only after a document type is chosen from MDMS, matching Family ID's upload card. */}
      {doc?.required && hasSelectedDocument && !uploadedFile && (
        <CardText className="ads-mandatory-fields-note" role="status">
          {t("PLEASE_FILL_MANDATORY_FIELDS")}
        </CardText>
      )}
    </div>;
}
export default ADSDocumentDetails;
