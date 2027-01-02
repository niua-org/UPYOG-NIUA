import ReviewFormStep from "../../../../react-components/src/molecules/FormStep";
import React, { useEffect, useId, useRef, useState } from "react";
import { CardLabel, Dropdown, UploadFile, Toast, Loader, FormStep as LegacyFormStep, LabelFieldPair } from "@nudmcdgnpm/digit-ui-react-components";
import Timeline from "../components/Timeline";


/**
 * 
 * SVDocumentsDetail component manages the document upload process for street vending applications.
 * It fetches document requirements from the server and allows users to select and upload files.
 * The component maintains state for the uploaded documents, handles file size validation, and updates the parent component with selected documents on submission.
 * The SVDocuments sub-component handles individual document selection and file uploads, displaying appropriate messages based on the upload status.
 * Error handling is implemented to inform users of any issues during file upload.
 */

const matchesDocumentGroup = (group, type) =>
  group.dropdownData?.some(({ code }) => code === type) || type === group.code || type?.startsWith(`${group.code}.`);

const SVDocumentsDetail = ({ t, config, onSelect, formData, editdata, previousData }) => {
  const FormStep = config.inAccordion ? ReviewFormStep : LegacyFormStep;
  const [documents, setDocuments] = useState(formData?.documents?.documents || []);
  const [error, setError] = useState(null);
  const [pendingUploads, setPendingUploads] = useState(0);

  const stateId = Digit.ULBService.getStateId();
  const { isLoading, data } = Digit.Hooks.sv.useSVDoc(stateId, "StreetVending", "Documents");
  const groups = data?.StreetVending?.Documents || [];
  const isIncomplete = pendingUploads > 0 || !documents.length || groups.some(
    (group) => group.required && !documents.some(({ documentType }) => matchesDocumentGroup(group, documentType))
  );


  // Utility function to transform documents array into required format
  const transformDocuments = (documents) => {
    if (!Array.isArray(documents)) return [];

    const transformedDocs = documents.map(doc => ({
      applicationId: "",
      documentType: doc.documentType,
      fileStoreId: doc.fileStoreId,
      documentDetailId: doc.documentUid,
      auditDetails: {
        createdBy: "",
        createdTime: 0,
        lastModifiedBy: "",
        lastModifiedTime: 0
      }
    }));
    return transformedDocs;
  };

  //Custom function fo rthe payload whic we can use while goint to next

  const handleSaveasDraft = () => {
    let vendordetails = [];
    let tenantId = Digit.ULBService.getCitizenCurrentTenant(true);
    const createVendorObject = (formData) => ({
      applicationId: "",
      auditDetails: {
        createdBy: "",
        createdTime: 0,
        lastModifiedBy: "",
        lastModifiedTime: 0
      },
      dob: formData?.vendorDateOfBirth,
      userCategory: formData?.userCategory?.code,
      emailId: formData?.email,
      fatherName: formData?.fatherName,
      gender: formData?.gender?.code.charAt(0),
      id: "",
      mobileNo: formData?.mobileNumber,
      name: formData?.vendorName,
      relationshipType: "VENDOR",
      vendorId: null
    });

    const createSpouseObject = (formData) => ({
      applicationId: "",
      auditDetails: {
        createdBy: "",
        createdTime: 0,
        lastModifiedBy: "",
        lastModifiedTime: 0
      },
      dob: formData?.spouseDateBirth,
      userCategory: formData?.userCategory?.code,
      emailId: "",
      isInvolved: formData?.spouseDependentChecked,
      fatherName: "",
      gender: "O",
      id: "",
      mobileNo: "",
      name: formData?.spouseName,
      relationshipType: "SPOUSE",
      vendorId: null
    });

    const createDependentObject = (dependent) => ({
      applicationId: "",
      auditDetails: {
        createdBy: "",
        createdTime: 0,
        lastModifiedBy: "",
        lastModifiedTime: 0
      },
      dob: dependent?.dependentDateBirth,
      userCategory: dependent?.userCategory?.code,
      emailId: "",
      isInvolved: formData?.dependentNameChecked,
      fatherName: "",
      gender: dependent?.dependentGender?.code?.charAt(0),
      id: "",
      mobileNo: "",
      name: dependent?.dependentName,
      relationshipType: "DEPENDENT",
      vendorId: null
    });

    // Helper function to check if a string is empty or undefined
    const isEmpty = (str) => !str || str.trim() === '';

    // Main logic
    if (!isEmpty(formData?.owner?.vendorDetails?.vendorName)) {
      const spouseName = formData?.owner?.spouseDetails?.spouseName;
      const dependentName = formData?.owner?.dependentDetails?.[0]?.dependentName;

      if (isEmpty(spouseName) && isEmpty(dependentName)) {
        // Case 1: Only vendor exists
        vendordetails = [createVendorObject(formData?.owner?.vendorDetails)];
      } else if (!isEmpty(spouseName) && isEmpty(dependentName)) {
        // Case 2: Both vendor and spouse exist
        vendordetails = [
          createVendorObject(formData?.owner?.vendorDetails),
          createSpouseObject(formData?.owner?.spouseDetails)
        ];
      } else if (!isEmpty(spouseName) && formData?.owner?.dependentDetails?.length > 0) {
        // Case 3: All three exist (vendor, spouse, and dependent)
        const validDependents = formData?.owner?.dependentDetails.filter(
          (d) => !isEmpty(d.dependentName)
        );
        const dependentPayload = validDependents.map((dep) =>
          createDependentObject(dep)
        );
        vendordetails = [
          createVendorObject(formData?.owner?.vendorDetails),
          createSpouseObject(formData?.owner?.spouseDetails),
          ...dependentPayload
        ];
      }

    }

    const daysOfOperations = formData?.businessDetails?.daysOfOperation;
    const vendingOperationTimeDetails = daysOfOperations
      .filter(day => day.isSelected) // Filter only selected days
      .map(day => ({
        applicationId: "", // Add actual applicationId if available
        auditDetails: {
          createdBy: "", // Adjust these fields based on your data
          createdTime: 0,
          lastModifiedBy: "",
          lastModifiedTime: 0,
        },
        dayOfWeek: day.name.toUpperCase(),
        fromTime: day.startTime,
        toTime: day.endTime,
        id: ""
      }));

    const api_response = sessionStorage.getItem("Response");
    const response = JSON.parse(api_response);

    let streetVendingDetail = {
      addressDetails: [
        {
          addressId: "",
          addressLine1: formData?.address?.addressline1,
          addressLine2: formData?.address?.addressline2,
          addressType: "PERMANENT",
          city: formData?.address?.city?.name,
          cityCode: formData?.address?.city?.code,
          doorNo: "",
          houseNo: formData?.address?.houseNo,
          landmark: formData?.address?.landmark,
          locality: formData?.address?.locality?.i18nKey,
          localityCode: formData?.address?.locality?.code,
          pincode: formData?.address?.pincode,
          streetName: formData?.address?.streetName ?? "",
          vendorId: ""
        },
        { // sending correspondence address here
          addressId: "",
          addressLine1: formData?.correspondenceAddress?.caddressline1,
          addressLine2: formData?.correspondenceAddress?.caddressline2,
          addressType: "CORRESPONDENCE",
          city: formData?.correspondenceAddress?.ccity?.name,
          cityCode: formData?.correspondenceAddress?.ccity?.code,
          doorNo: "",
          houseNo: formData?.correspondenceAddress?.chouseNo,
          landmark: formData?.correspondenceAddress?.clandmark,
          locality: formData?.correspondenceAddress?.clocality?.i18nKey,
          localityCode: formData?.correspondenceAddress?.clocality?.code,
          pincode: formData?.correspondenceAddress?.cpincode,
          streetName: formData?.correspondenceAddress?.cstreetName ?? "",
          vendorId: "",
          isAddressSame: formData?.correspondenceAddress?.isAddressSame
        }
      ],
      applicationDate: 0,
      applicationId: "",
      applicationNo: "",
      applicationStatus: "",
      approvalDate: 0,
      auditDetails: {
        createdBy: "",
        createdTime: 0,
        lastModifiedBy: "",
        lastModifiedTime: 0
      },
      bankDetail: {
        accountHolderName: formData?.bankDetails?.accountHolderName,
        accountNumber: formData?.bankDetails?.accountNumber,
        applicationId: "",
        bankBranchName: formData?.bankDetails?.bankBranchName,
        bankName: formData?.bankDetails?.bankName,
        id: "",
        ifscCode: formData?.bankDetails?.ifscCode,
        refundStatus: "",
        refundType: "",
        auditDetails: {
          createdBy: "",
          createdTime: 0,
          lastModifiedBy: "",
          lastModifiedTime: 0
        },
      },
      benificiaryOfSocialSchemes: [],
      applicationCreatedBy: formData?.owner?.applicationCreatedBy,
      locality: formData?.businessDetails?.vendorLocality?.code || "",
      localityValue: "",
      vendingZoneValue: "",
      vendorPaymentFrequency: formData?.businessDetails?.vendingPayment?.code,
      enrollmentId: "",
      cartLatitude: 0,
      cartLongitude: 0,
      certificateNo: null,
      disabilityStatus: "",
      draftId: previousData?.draftId || response?.SVDetail?.draftId,
      documentDetails: transformDocuments(documents),
      localAuthorityName: formData?.businessDetails?.nameOfAuthority,
      tenantId: tenantId,
      termsAndCondition: "Y",
      tradeLicenseNo: formData?.owner?.units?.[0]?.tradeNumber,
      vendingActivity: formData?.businessDetails?.vendingType?.code,
      vendingArea: formData?.businessDetails?.areaRequired || "0",
      vendingLicenseCertificateId: "",
      vendingOperationTimeDetails,
      vendingZone: formData?.businessDetails?.vendingZones?.code,
      vendorDetail: [
        ...vendordetails
      ],
      workflow: {
        action: "APPLY",
        comments: "",
        businessService: "street-vending",
        moduleName: "sv-services",
        varificationDocuments: [
          {
            additionalDetails: {},
            auditDetails: {
              createdBy: "",
              createdTime: 0,
              lastModifiedBy: "",
              lastModifiedTime: 0
            },
            documentType: "",
            documentUid: "",
            fileStoreId: "",
            id: ""
          }
        ]
      }
    };

    Digit.SVService.create({ streetVendingDetail, draftApplication: true }, tenantId)
      .then(response => {
        sessionStorage.setItem("Response", JSON.stringify(response));
      })
      .catch(error => {
        console.log("Something Went Wrong", error);
      })

  };

  /**
   * Handles the submission of the document form.
   * 
   * - Merges the current form data with the latest documents.
   * - Calls the `onSelect` callback with the updated document step.
   * - If the current URL does not include "edit", triggers saving as draft.
   *
   * @function
   * @returns {void}
   */
  const handleSubmit = () => {
    let documentStep = { ...formData.documents, documents };
    onSelect(config.key, documentStep);
    if (!config.inAccordion && !window.location.href.includes("edit")) handleSaveasDraft();
  };

  const onSkip = () => onSelect();

  // effect for toast, each toast will render for 2 seconds only
  useEffect(() => {
    if (!error) return;
    const timer = setTimeout(() => setError(null), 2000);
    return () => clearTimeout(timer);
  }, [error]);

  const FormContainer = config.inAccordion ? React.Fragment : "div";

  return (
    <FormContainer>
      {!config.inAccordion && <Timeline currentStep={5} />}
      {!isLoading ? (
        <FormStep t={t} config={config} onSelect={handleSubmit} onSkip={onSkip} isDisabled={isIncomplete}>
          {config.inAccordion && (
            <div className="sv-booking-document-guidance">
              <h3>{t("SV_BOOKING_DOCUMENT_PROOF")}</h3>
              {groups.some(({ required }) => required) && (
                <p className="sv-booking-proof-list">
                  {groups.filter(({ required }) => required).map(({ code }) => t(code.replaceAll(".", "_"))).join(", ")}
                </p>
              )}
              <p>{t("SV_BOOKING_DOCUMENT_FORMAT")}</p>
            </div>
          )}
          {groups.map((document) => (
            <SVDocuments
              key={document.code}
              document={document}
              t={t}
              setError={setError}
              setDocuments={setDocuments}
              setPendingUploads={setPendingUploads}
              documents={documents}
              editdata={editdata}
              previousData={previousData}
              inAccordion={config.inAccordion}
            />
          ))}
          {error && <Toast label={error} onClose={() => setError(null)} error />}
        </FormStep>
      ) : (
        <Loader />
      )}
    </FormContainer>
  );
};

/**
 * Renders the document type selector and upload controls for one group.
 *
 * @param {Object} props Document group settings and state.
 * @param {Function} props.t Translates document labels and messages.
 * @param {Object} props.document Document group definition, including its code and allowed types.
 * @param {Function} props.setDocuments Updates the collected document records.
 * @param {Function} props.setPendingUploads Tracks uploads in progress.
 * @param {Function} props.setError Reports upload or validation errors.
 * @param {Object[]} props.documents Document records selected in the current form.
 * @param {Object} [props.editdata] Existing application used to prefill documents.
 * @param {Object} [props.previousData] Draft application used to prefill documents.
 * @param {boolean} [props.inAccordion] Whether to use the accordion upload controls.
 * @returns {React.ReactElement} Document group fields.
 */
function SVDocuments({ t, document: doc, setDocuments, setPendingUploads, setError, documents, editdata, previousData, inAccordion }) {
  const id = useId();
  const user = Digit.UserService.getUser().info;
  const options = (doc.dropdownData || []).map((option) => ({
    ...option,
    i18nKey: option.code?.replaceAll(".", "_"),
  }));
  const groupLabel = t(doc.code.replaceAll(".", "_"));
  const familyPhoto = doc.code.replaceAll(".", "_") === "FAMILY_PHOTO";
  const savedDocument = [documents, previousData?.documentDetails, editdata?.documentDetails]
    .map((records) => records?.find(({ documentType }) => matchesDocumentGroup(doc, documentType)))
    .find(Boolean);
  const savedType = savedDocument?.documentType;
  const savedFile = savedDocument?.fileStoreId;
  const [selectedDocument, setSelectedDocument] = useState(() =>
    options.find(({ code }) => code === savedType) || (options.length === 1 ? options[0] : null)
  );
  const [uploadedFile, setUploadedFile] = useState(savedFile || null);
  const [isUploading, setIsUploading] = useState(false);
  const touched = useRef(false);
  const uploadInProgress = useRef(false);

  const updateDocument = (code, fileStoreId) => {
    setUploadedFile(fileStoreId);
    setDocuments((current) => {
      const otherDocuments = current.filter(({ documentType }) => !matchesDocumentGroup(doc, documentType));
      return fileStoreId ? [...otherDocuments, { documentType: code, fileStoreId, documentUid: fileStoreId }] : otherDocuments;
    });
  };

  useEffect(() => {
    if (touched.current || !savedType || !savedFile) return;
    const option = options.find(({ code }) => code === savedType);
    if (!option) return;

    setSelectedDocument(option);
    setUploadedFile(savedFile);
    setDocuments((current) => current.some(({ documentType }) => matchesDocumentGroup(doc, documentType))
      ? current
      : [...current, { documentType: savedType, fileStoreId: savedFile, documentUid: savedFile }]);
  }, [savedType, savedFile]);

  const selectDocument = (option) => {
    if (uploadInProgress.current || selectedDocument?.code === option?.code) return;
    touched.current = true;
    setSelectedDocument(option);
    updateDocument(option?.code, null);
  };

  const handleFileUpload = async (event) => {
    const file = event.target.files?.[0];
    if (!file || !selectedDocument?.code || uploadInProgress.current) return;
    const allowedFile = familyPhoto ? /\.(?:jpe?g|png)$/i : /\.(?:pdf|jpe?g|png)$/i;
    if (!allowedFile.test(file.name)) {
      setError(t(familyPhoto ? "SV_ONLY_JPEG_PNG_ALLOWED" : "SV_DOCUMENT_ACCEPTED_PDF_JPG_PNG"));
      return;
    }
    if (file.size >= 5242880) {
      setError(t("CS_MAXIMUM_UPLOAD_SIZE_EXCEEDED"));
      return;
    }

    touched.current = true;
    uploadInProgress.current = true;
    setIsUploading(true);
    setPendingUploads((count) => count + 1);
    setError(null);
    const code = selectedDocument.code;
    try {
      const response = await Digit.UploadServices.Filestorage("StreetVending", file, Digit.ULBService.getStateId());
      const fileStoreId = response?.data?.files?.[0]?.fileStoreId;
      if (fileStoreId) updateDocument(code, fileStoreId);
      else setError(t("CS_FILE_UPLOAD_ERROR"));
    } catch {
      setError(t("CS_FILE_UPLOAD_ERROR"));
    } finally {
      uploadInProgress.current = false;
      setIsUploading(false);
      setPendingUploads((count) => count - 1);
    }
  };

  const canUpload = !!selectedDocument?.code && !isUploading;
  const accept = familyPhoto ? ".jpeg,.jpg,.png" : ".pdf,.jpeg,.jpg,.png";
  const uploadStatus = isUploading ? t("SV_BOOKING_DOCUMENT_UPLOADING")
    : uploadedFile ? `1 ${t("CS_ACTION_FILEUPLOADED")}` : t("CS_ACTION_NO_FILEUPLOADED");
  const clearUpload = () => {
    if (uploadInProgress.current) return;
    touched.current = true;
    updateDocument(selectedDocument?.code, null);
  };

  return (
    <div className={`sv-booking-document sv-document-field${!inAccordion && user?.type === "EMPLOYEE" ? " sv-document-field-employee" : ""}`}>
      <LabelFieldPair>
        <CardLabel className="card-label-smaller sv-document-label">
          {groupLabel} {doc.required && <span className="astericColor">*</span>}
          {familyPhoto && <small className="sv-booking-document-note">{t("SV_ONLY_JPEG_PNG_ALLOWED")}</small>}
        </CardLabel>
        <Dropdown
          className="form-field sv-document-select"
          selected={selectedDocument}
          select={selectDocument}
          disable={isUploading}
          option={options}
          optionKey="i18nKey"
          t={t}
          placeholder={inAccordion ? t("SV_BOOKING_SELECT_DOCUMENT", { document: groupLabel }) : "Select"}
        />
      </LabelFieldPair>
      <LabelFieldPair>
        <div className="field sv-booking-document-upload">
          {inAccordion ? (
            <div className="sv-booking-upload-control" data-disabled={!canUpload}>
              {canUpload && (
                <label className="sv-booking-choose-file">
                  <span>{t("SV_BOOKING_CHOOSE_FILE")}</span>
                  <input
                    key={`${selectedDocument.code}-${uploadedFile || "empty"}`}
                    id={id}
                    type="file"
                    accept={accept}
                    aria-label={`${t("SV_BOOKING_CHOOSE_FILE")}: ${groupLabel}`}
                    onChange={handleFileUpload}
                    onClick={(event) => { event.currentTarget.value = ""; }}
                  />
                </label>
              )}
              <span className="sv-booking-upload-status" role="status">{uploadStatus}</span>
              {uploadedFile && !isUploading && (
                <button type="button" className="sv-booking-document-remove" onClick={clearUpload}>
                  {t("SV_BOOKING_REMOVE")}
                </button>
              )}
            </div>
          ) : (
            <UploadFile
              key={`${selectedDocument?.code || "unselected"}-${uploadedFile || "empty"}`}
              disabled={!canUpload}
              onUpload={handleFileUpload}
              onDelete={clearUpload}
              id={id}
              message={uploadStatus}
              accept={accept}
              buttonType="button"
              error={!uploadedFile || isUploading}
            />
          )}
        </div>
      </LabelFieldPair>
    </div>
  );
}

export default SVDocumentsDetail;
