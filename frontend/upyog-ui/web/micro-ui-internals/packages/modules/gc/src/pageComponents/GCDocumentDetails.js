import React, { useEffect, useState, useMemo } from "react";
import { multiUnits } from "../utils";
import {
  CardLabel,
  Dropdown,
  UploadFile,
  Toast,
  Loader,
  FormStep,
  LabelFieldPair,
  CardSubHeader,
  CardLabelDesc,
} from "@nudmcdgnpm/digit-ui-react-components";

/**
 * GCDocumentDetails Component
 * 
 * Step 3 in the GC Application Wizard as defined in UPYOG Garbage Service HLD Section 2.3:
 * Multi-Card Document Upload:
 * - Card 1: Owner Documents (Owner Name & Mobile)
 *   - Identity Proof (Aadhaar / PAN / Passport / Voter ID)
 *   - Address Proof (Electricity Bill / Water Bill / Property Tax Receipt)
 *   - Special Category Proof (if Freedom Fighter / BPL / Senior Citizen / Defence selected)
 *   - Death Certificate (if inheritance transfer selected)
 * - Card 2..N: Tenant Documents (one card per added tenant with Tenant Name & Mobile)
 *   - Tenant Identity Proof (Aadhaar / Voter ID / PAN / Passport)
 *   - Rent Agreement / Occupancy Proof
 */
const GCDocumentDetails = ({ t, config, onSelect, userType, formData, renewApplication }) => {
  const user = Digit.UserService.getUser().info;
  const stateId = Digit.ULBService.getStateId();

  // MDMS Documents Fetch using useEnabledMDMS
  const { isLoading, data: { Documents: documentsMDMS = [], TenantRequiredDocuments: tenantDocumentsMDMS = [] } = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Garbage",
    [{ name: "Documents" }, { name: "TenantRequiredDocuments" }],
    {
      select: (data) => data?.["Garbage"] || {},
    }
  );

  // Retrieve Owner & Tenant context from previous steps
  const propertyLoc = formData?.gcpropertylocdetails || {};
  const ownerForm = formData?.owner || {};
  const ownerInfo = propertyLoc?.ownerInfo || {};
  const ownerName = ownerForm?.applicantName || ownerForm?.name || ownerInfo?.name || "";
  const ownerMobile = ownerForm?.mobileNumber || ownerInfo?.mobileNumber || "";

  const specifications = formData?.gcspecifications || {};
  const typeOfCollectionCode = specifications?.typeOfCollection?.code || specifications?.typeOfCollection;
  const isMultiCollection = multiUnits.includes(typeOfCollectionCode);
  const tenants = isMultiCollection && specifications?.occupancyType !== "FULL_OWNER" ? (specifications?.tenants || []) : [];
  const specialCategoryCode = specifications?.specialCategory?.code || specifications?.specialCategory || "NONE";
  const hasSpecialCategory = specialCategoryCode && specialCategoryCode !== "NONE";
  const isInheritance = specifications?.isInheritance === true || specifications?.isInheritance === "true";

  // Pre-fill existing documents if editing/navigating back
  const savedGcdocuments = formData?.[config?.key] || formData?.gcdocuments || {};
  const [ownerDocs, setOwnerDocs] = useState(savedGcdocuments?.ownerDocuments || []);
  const [tenantDocs, setTenantDocs] = useState(savedGcdocuments?.tenantDocuments || {});
  const [error, setError] = useState(null);

  // 1. Dynamic Owner Document Schema from Documents.json
  const ownerDocRequirements = useMemo(() => {
    const needsSpecialCategoryProof = hasSpecialCategory && specialCategoryCode !== "GENERAL";
    return (documentsMDMS || [])
      .filter((doc) => {
        if (doc.code?.includes("DEATHCERTIFICATE") && !isInheritance) return false;
        if (doc.code?.includes("SPECIALCATEGORYPROOF") && !needsSpecialCategoryProof) return false;
        return true;
      })
      .map((doc) => ({
        code: doc.code,
        label: t(`GC_OWNER_${doc.code.replaceAll(".", "_")}`) || t(doc.code),
        required: doc.required ?? true,
        dropdownData: doc.dropdownData?.map((d) => ({
          code: d.code,
          i18nKey: d.code,
          name: t(d.code),
        })) || [],
      }));
  }, [documentsMDMS, isInheritance, hasSpecialCategory, specialCategoryCode, t]);

  // 2. Dynamic Tenant Document Schema from TenantRequiredDocuments.json
  const tenantDocRequirements = useMemo(() => {
    return (tenantDocumentsMDMS || []).map((doc) => ({
      code: doc.code,
      label: t(`GC_TENANT_${doc.code.replaceAll(".", "_")}`) || t(doc.code),
      required: doc.required ?? true,
      dropdownData: doc.dropdownData?.map((d) => ({
        code: d.code,
        i18nKey: d.code,
        name: t(d.code),
      })) || [],
    }));
  }, [tenantDocumentsMDMS, t]);

  // Document validation check
  const isAllRequiredUploaded = useMemo(() => {
    // 1. Check Owner docs
    const ownerValid = ownerDocRequirements.every((req) => {
      if (!req.required) return true;
      return ownerDocs.some((doc) => doc?.documentType?.startsWith(req.code) && doc?.fileStoreId);
    });
    if (!ownerValid) return false;

    // 2. Check each tenant's docs
    for (const tenant of tenants) {
      const tDocs = tenantDocs[tenant.id] || [];
      const tenantValid = tenantDocRequirements.every((req) => {
        if (!req.required) return true;
        return tDocs.some((doc) => doc?.documentType?.startsWith(req.code) && doc?.fileStoreId);
      });
      if (!tenantValid) return false;
    }

    return true;
  }, [ownerDocRequirements, tenantDocRequirements, ownerDocs, tenantDocs, tenants]);

  const handleSubmit = () => {
    const flatDocs = [
      ...ownerDocs,
      ...Object.values(tenantDocs).flat(),
    ];

    const documentStep = {
      ...savedGcdocuments,
      ownerDocuments: ownerDocs,
      tenantDocuments: tenantDocs,
      documents: flatDocs,
    };

    onSelect(config.key, documentStep, false);
  };

  const onSkip = () => onSelect();

  if (isLoading) {
    return <Loader />;
  }

  return (
    <div>
      <FormStep
        t={t}
        config={config}
        onSelect={handleSubmit}
        onSkip={onSkip}
        isDisabled={!isAllRequiredUploaded}
      >
        <div>
          <CardSubHeader>{t("GC_PROOF_OF_DOCUMENTS") || "Document Upload"}</CardSubHeader>
          <CardLabelDesc>{t("GC_UPLOAD_RESTRICTIONS_TYPES") || "Supported formats: PDF, JPEG, JPG, PNG"}</CardLabelDesc>
          <CardLabelDesc>{t("GC_UPLOAD_RESTRICTIONS_SIZE") || "Maximum file size: 5 MB"}</CardLabelDesc>

          {/* Card 1: Owner Documents Card */}
          <div className="gc-doc-card-owner">
            <div className="gc-doc-card-header owner">
              <span className="gc-doc-card-title owner">
                1. {t("GC_OWNER_DOCUMENTS_TITLE") || "Card 1: Owner Documents"} ({ownerName} — {ownerMobile || "Registered Mobile"})
              </span>
              <span className="gc-doc-card-badge owner">
                {t("GC_OWNER") || "Owner"}
              </span>
            </div>

            {ownerDocRequirements.map((req, idx) => (
              <SingleDocumentUploadField
                key={`owner-${idx}`}
                cardId={`owner-${idx}`}
                requirement={req}
                t={t}
                setError={setError}
                documents={ownerDocs}
                setDocuments={setOwnerDocs}
                userType={userType}
              />
            ))}
          </div>

          {/* Cards 2..N: Tenant Document Cards (One distinct card per added tenant) */}
          {tenants.map((tenant, tIdx) => {
            const currentTenantDocs = tenantDocs[tenant.id] || [];
            const setThisTenantDocs = (updater) => {
              setTenantDocs((prev) => {
                const existing = prev[tenant.id] || [];
                const updated = typeof updater === "function" ? updater(existing) : updater;
                return { ...prev, [tenant.id]: updated };
              });
            };

            return (
              <div key={tenant.id || tIdx} className="gc-doc-card-tenant">
                <div className="gc-doc-card-header tenant">
                  <span className="gc-doc-card-title tenant">
                    {t("GC_TENANT_CARD") || `Card ${tIdx + 2}: Tenant #${tIdx + 1} Documents`} ({tenant.name || "Tenant"} — {tenant.mobileNumber || "Mobile"} | Floor: {tenant.floorNo})
                  </span>
                  <span className="gc-doc-card-badge tenant">
                    {t("GC_TENANT") || "Tenant"}
                  </span>
                </div>

                {tenantDocRequirements.map((req, reqIdx) => (
                  <SingleDocumentUploadField
                    key={`tenant-${tenant.id}-${reqIdx}`}
                    cardId={`tenant-${tenant.id}-${reqIdx}`}
                    requirement={req}
                    t={t}
                    setError={setError}
                    documents={currentTenantDocs}
                    setDocuments={setThisTenantDocs}
                    userType={userType}
                  />
                ))}
              </div>
            );
          })}

          {error && <Toast label={error} onClose={() => setError(null)} error />}
        </div>
      </FormStep>
    </div>
  );
};

/**
 * Reusable single document selector + uploader with type dropdown and file validation
 */
function SingleDocumentUploadField({ requirement: req, cardId, t, setError, documents, setDocuments, userType }) {
  const user = Digit.UserService.getUser().info;
  const filteredDoc = documents?.find((item) => item?.documentType?.startsWith(req.code));

  const dropDownData = useMemo(() => {
    return (
      req.dropdownData?.map((item) => ({
        ...item,
        i18nKey: item.i18nKey || "GC_" + item.code?.replaceAll(".", "_"),
      })) || []
    );
  }, [req.dropdownData]);

  const [selectedSubtype, setSelectedSubtype] = useState(() => {
    if (filteredDoc && dropDownData.length > 0) {
      const match = dropDownData.find((d) => d.code === filteredDoc.documentType);
      return match || dropDownData[0];
    }
    return dropDownData[0] || {};
  });

  const [file, setFile] = useState(null);
  const [uploadedFile, setUploadedFile] = useState(() => filteredDoc?.fileStoreId || null);
  const [isUploading, setIsUploading] = useState(false);

  useEffect(() => {
    const currentCode = selectedSubtype?.code || req.code;
    setDocuments((prevDocs = []) => {
      const withoutThis = prevDocs.filter((d) => !d?.documentType?.startsWith(req.code));
      if (!uploadedFile) {
        return withoutThis;
      }
      return [
        ...withoutThis,
        {
          uuid: user?.uuid,
          documentType: currentCode,
          fileStoreId: uploadedFile,
          documentUid: uploadedFile,
        },
      ];
    });
  }, [uploadedFile, selectedSubtype]);

  useEffect(() => {
    (async () => {
      setError(null);
      if (file) {
        const validTypes = ["application/pdf", "image/jpeg", "image/png", "image/jpg"];
        if (!validTypes.includes(file.type)) {
          setError(t("CS_INVALID_FILE_TYPE") || "Invalid file format. Upload PDF, JPEG, JPG, or PNG.");
          return;
        }
        if (file.size >= 5242880) {
          setError(t("CS_MAXIMUM_UPLOAD_SIZE_EXCEEDED") || "File exceeds maximum size of 5 MB.");
          return;
        }

        try {
          setUploadedFile(null);
          setIsUploading(true);
          const response = await Digit.UploadServices.Filestorage("GC", file, Digit.ULBService.getStateId());
          if (response?.data?.files?.length > 0) {
            setUploadedFile(response.data.files[0]?.fileStoreId);
          } else {
            setError(t("CS_FILE_UPLOAD_ERROR") || "File upload failed.");
          }
        } catch (err) {
          setError(t("CS_FILE_UPLOAD_ERROR") || "File upload failed.");
        } finally {
          setIsUploading(false);
        }
      }
    })();
  }, [file]);

  return (
    <div className="pt-select-documents-mb-md gc-doc-field-card">
      <LabelFieldPair>
        <CardLabel className="card-label-smaller">
          {req.label} {req.required ? <span className="check-page-link-button">*</span> : null}
        </CardLabel>
        {dropDownData.length > 0 && (
          <Dropdown
            className={`form-field ${user?.type === "EMPLOYEE" ? "field-width--employee-50" : "field-width--full"}`}
            selected={selectedSubtype}
            placeholder={`Select ${req.label}`}
            option={dropDownData}
            select={(val) => setSelectedSubtype(val)}
            optionKey="name"
            t={t}
          />
        )}
      </LabelFieldPair>

      <LabelFieldPair>
        <CardLabel className="card-label-smaller" />
        <div className="field">
          <UploadFile
            onUpload={(e) => {
              const selectedFile = e?.target?.files?.[0];
              if (selectedFile) setFile(selectedFile);
            }}
            onDelete={() => {
              setUploadedFile(null);
              setFile(null);
            }}
            id={`file-upload-${cardId}-${req.code}`}
            message={
              isUploading ? (
                <div className="gc-doc-uploading-inline">
                  <Loader inline />
                  <span>Uploading...</span>
                </div>
              ) : uploadedFile ? (
                "✓ 1 File Uploaded"
              ) : (
                "No File Uploaded"
              )
            }
            textStyles={{ width: "100%" }}
            inputStyles={{ width: "280px" }}
            accept=".pdf, .jpeg, .jpg, .png"
            buttonType="button"
            error={!uploadedFile && req.required}
          />
        </div>
      </LabelFieldPair>
    </div>
  );
}

export default GCDocumentDetails;