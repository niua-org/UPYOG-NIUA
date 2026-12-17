import React, { useState } from "react";
import {
  CardHeader,
  CardSectionHeader,
  CheckBox,
  CloseSvg,
  Modal,
  SubmitBar,
} from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import PropertyDocuments from "../../../../../templates/ApplicationDetails/components/PropertyDocuments";
import { multiUnits, formatFloor, formatDobDisplay, updateOwnerProfile } from "../../../utils";

/** Edit button that jumps back to one wizard step. */
const EditStepBtn = ({ jumpTo, title }) => {
  const navigate = Digit.Hooks.useCustomNavigate();
  const { pathname } = useLocation();

  const routeTo = (e) => {
    e.stopPropagation();
    const wizardPath = pathname.replace(/\/check(?:\/.*)?$/, "");
    navigate(`${wizardPath}/${jumpTo}`);
  };

  return (
    <button
      type="button"
      className="gc-check-edit-btn"
      onClick={routeTo}
      title={title}
      aria-label={title}
    >
      <svg
        width="16"
        height="16"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth="2.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      >
        <path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7" />
        <path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z" />
      </svg>
    </button>
  );
};

/** Label and value cell used on the check page. */
const KVCell = ({ labelKey, value }) => {
  const { t } = useTranslation();
  const na = t("CS_NA");
  const displayVal = value === null || value === undefined || value === "" ? na : value;
  const isMuted = displayVal === na;
  return (
    <div className="app-details-kv-cell">
      <p className="app-details-kv-label">{t(labelKey)}</p>
      <p className={`app-details-kv-value ${isMuted ? "muted" : ""}`}>{displayVal}</p>
    </div>
  );
};

/** Check-page section with a title, optional badge, and edit action. */
const SectionCard = ({ title, badge, jumpTo, editTitle, children }) => (
  <div className="app-details-section-card">
    <div className="app-details-section-header-wrap">
      <div className="app-details-section-title-wrap">
        <span className="app-details-section-accent-bar" />
        <CardSectionHeader className="app-details-section-title">{title}</CardSectionHeader>
        {badge && <span className="gc-role-pill neutral">{badge}</span>}
      </div>
      {jumpTo && <EditStepBtn jumpTo={jumpTo} title={editTitle} />}
    </div>
    {children}
  </div>
);

/**
 * GCCheckPage Component
 *
 * Step 6 (Application Summary) in the GC Application Wizard:
 * Renders a stacked card-grid preview matching Application Details:
 * - Hero summary header card with Property ID and Collection Type badge
 * - 4-column detail cards with red accent bars and step Edit buttons
 * - Collapsible Tenant cards with documents
 * - Declaration & Submit bar
 */
const GCCheckPage = ({ onSubmit, value = {} }) => {
  const { t } = useTranslation();
  const [agree, setAgree] = useState(false);
  const [showOwnerUpdate, setShowOwnerUpdate] = useState(false);
  const [updatingProfile, setUpdatingProfile] = useState(false);
  const [popupError, setPopupError] = useState(null);
  const [collapsedTenants, setCollapsedTenants] = useState({});

  const location = value?.gcpropertylocdetails || {};
  const address = value?.address || {};
  const specifications = value?.gcspecifications || {};
  const gcdocuments = value?.gcdocuments || {};
  const ownerDocs = gcdocuments?.ownerDocuments || [];
  const tenantDocsMap = gcdocuments?.tenantDocuments || {};

  const ownerForm = value?.owner || {};
  const ownerInfo = location?.ownerInfo || {};
  const ownerName = ownerForm?.applicantName || t("CS_NA");
  const ownerMobile = ownerForm?.mobileNumber || ownerInfo?.mobileNumber || t("CS_NA");
  const ownerEmail = ownerForm?.emailId || ownerInfo?.emailId || t("CS_NA");
  const ownerGender = typeof ownerForm?.gender === "object" ? ownerForm?.gender?.code : ownerForm?.gender;
  const ownerGuardian = ownerForm?.guardianName || "";
  const ownerRelationship =
    typeof ownerForm?.relationShipType === "object"
      ? ownerForm?.relationShipType?.code
      : ownerForm?.relationShipType;
  const ownerAltMobile = ownerForm?.alternateNumber || "";
  const ownerDob = formatDobDisplay(ownerForm?.dateOfBirth || ownerInfo?.dateOfBirth || ownerInfo?.dob);
  const ownerAddress = ownerInfo?.permanentAddress || address?.fullAddress || "";

  const submitApplication = () => {
    setShowOwnerUpdate(false);
    onSubmit();
  };

  const confirmOwnerProfileUpdate = async () => {
    if (updatingProfile) return;
    setUpdatingProfile(true);
    try {
      await updateOwnerProfile(ownerForm);
      submitApplication();
    } catch (error) {
      setPopupError(t(error?.message || "CORE_COMMON_PROFILE_UPDATE_ERROR"));
    } finally {
      setUpdatingProfile(false);
    }
  };

  const typeCode = specifications?.typeOfCollection?.code || specifications?.typeOfCollection;
  const isMulti = multiUnits.includes(typeCode);
  const tenants =
    isMulti && specifications?.occupancyType !== "FULL_OWNER"
      ? specifications?.tenants || []
      : [];

  const formatFloorLabel = (floorNo) => formatFloor(floorNo, t);
  const toDocumentCards = (docs) => [
    {
      values: (docs || [])
        .filter((doc) => doc?.fileStoreId)
        .map((doc) => ({
          title: doc.documentType,
          documentType: doc.documentType,
          documentUid: doc.documentUid,
          fileStoreId: doc.fileStoreId,
        })),
    },
  ];

  const getOccupancyLabel = () => {
    if (specifications?.occupancyType === "FULL_OWNER") {
      return t("GC_OCCUPANCY_FULL_OWNER");
    }
    if (specifications?.occupancyType === "FULLY_RENTED" || specifications?.ownerFloor === "NONE") {
      return t("GC_OCCUPANCY_FULLY_RENTED");
    }
    return t("GC_OCCUPANCY_OWNER_AND_TENANTS");
  };

  const toggleTenant = (idx) => {
    setCollapsedTenants((prev) => ({ ...prev, [idx]: !prev[idx] }));
  };


  return (
    <div className="gc-check-wrapper">
      <div className="gc-check-page-header-row">
        <CardHeader>{t("COMMON_SUMMARY")}</CardHeader>
      </div>

      <div className="gc-details-surface">
        {/* Hero Summary Card (matching Family Application Details header card) */}
      <div className="app-details-header-card">
        <div className="app-details-header-top-bar">
          <div className="app-details-service-tag">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
              <polyline points="14 2 14 8 20 8" />
            </svg>
            <span>{t("GC_MODULE_NAME")}</span>
          </div>

          <div className="app-details-header-quick-links">
            <span className="gc-role-pill primary">
              {t("GC_DETECTED_FLOORS")}: {location?.detectedFloorCount ? String(location.detectedFloorCount) : "1"}
            </span>
            {tenants.length > 0 && (
              <span className="gc-role-pill success">
                {t("GC_TENANT")}: {tenants.length}
              </span>
            )}
          </div>
        </div>

        <div className="app-details-header-main">
          <div className="app-details-header-left">
            <span className="app-details-header-label">{t("GC_PROPERTY_ID")}</span>
            <div className="app-details-header-app-no-wrap">
              <span className="app-details-header-app-no">{location?.propertyId || t("CS_NA")}</span>
            </div>
            <div className="app-details-header-meta">
              <span>{t("GC_CHECK_YOUR_DETAILS")}</span>
            </div>
          </div>

          {specifications?.typeOfCollection && (
            <div className="app-details-status-badge status-badge-info">
              <span className="app-details-status-dot" />
              <span>{t(specifications.typeOfCollection?.code)}</span>
            </div>
          )}
        </div>
      </div>

      {/* 1. Property Location Details */}
      <SectionCard
        title={t("GC_PROPERTY_LOCATION_DETAILS")}
        jumpTo="garbage-propertyLocation"
        editTitle={t("CORE_COMMON_EDIT")}
      >
        <div className="gc-details-kv-grid">
          <KVCell labelKey="GC_PROPERTY_ID" value={location?.propertyId} />
          <KVCell
            labelKey="GC_DETECTED_FLOORS"
            value={location?.detectedFloorCount ? String(location.detectedFloorCount) : "1"}
          />
        </div>
      </SectionCard>

      {/* 2. Owner Details */}
      <SectionCard
        title={t("GC_OWNER_DETAILS")}
        jumpTo="applicant-details"
        editTitle={t("CORE_COMMON_EDIT")}
      >
        <div className="gc-details-kv-grid">
          <KVCell labelKey="GC_OWNER_NAME" value={ownerName} />
          <KVCell labelKey="GC_MOBILE_NUMBER" value={ownerMobile} />
          <KVCell labelKey="GC_EMAIL" value={ownerEmail} />
          {ownerAltMobile && <KVCell labelKey="GC_ALT_MOBILE_NUMBER" value={ownerAltMobile} />}
          {ownerGender && <KVCell labelKey="GC_GENDER" value={t(`COMMON_GENDER_${ownerGender}`)} />}
          <KVCell labelKey="GC_DOB" value={ownerDob} />
          {ownerGuardian && <KVCell labelKey="GC_GUARDIAN_NAME" value={ownerGuardian} />}
          {ownerRelationship && <KVCell labelKey="GC_RELATIONSHIP" value={t(`GC_RELATION_${ownerRelationship}`)} />}
          <KVCell labelKey="GC_ADDRESS" value={ownerAddress} />
        </div>
      </SectionCard>

      {/* 4. Collection Specifications */}
      <SectionCard
        title={t("GC_GARBAGE_SPECIFICATIONS")}
        jumpTo="garbage-specifications"
        editTitle={t("CORE_COMMON_EDIT")}
      >
        <div className="gc-details-kv-grid">
          <KVCell labelKey="GC_TYPE_OF_COLLECTION" value={specifications?.typeOfCollection?.code ? t(specifications.typeOfCollection.code) : null} />
          <KVCell labelKey="GC_CATEGORY" value={specifications?.category?.code ? t(specifications.category.code) : null} />
          <KVCell labelKey="GC_SUB_CATEGORY" value={specifications?.subCategory?.code ? t(specifications.subCategory.code) : null} />
          <KVCell labelKey="GC_SUB_CATEGORY_TYPE" value={specifications?.subCategoryType?.code ? t(specifications.subCategoryType.code) : null} />
          <KVCell labelKey="GC_SPECIAL_CATEGORY" value={specifications?.specialCategory?.code ? t(specifications.specialCategory.code) : null} />
          {specifications?.oldGarbageId && <KVCell labelKey="GC_OLD_GARBAGE_ID" value={specifications.oldGarbageId} />}
          <KVCell labelKey="GC_IS_INHERITANCE" value={specifications?.isInheritance ? t("YES") : t("NO")} />
          {isMulti && <KVCell labelKey="GC_BUILDING_OCCUPANCY" value={getOccupancyLabel()} />}
          {isMulti && specifications?.occupancyType !== "FULLY_RENTED" && specifications?.ownerFloor !== "NONE" && (
            <KVCell
              labelKey="GC_OWNER_OCCUPIED_FLOOR"
              value={formatFloorLabel(specifications?.ownerFloor)}
            />
          )}
          {isMulti && <KVCell labelKey="GC_NO_OF_UNITS" value={specifications?.no_of_units ? String(specifications.no_of_units) : t("CS_NA")} />}
        </div>
      </SectionCard>

      {/* 5. Owner Uploaded Documents */}
      <SectionCard
        title={`${t("GC_OWNER_DOCUMENTS")} (${ownerDocs.length})`}
        jumpTo="garbage-documents"
        editTitle={t("CORE_COMMON_EDIT")}
      >
        {ownerDocs.length > 0 ? (
          <PropertyDocuments documents={toDocumentCards(ownerDocs)} />
        ) : (
          <p className="gc-check-empty-text">{t("CS_NA")}</p>
        )}
      </SectionCard>

      {/* 6. Collapsible Tenant Cards & Documents (matching Member cards in Family Application Details) */}
      {tenants.map((tenant, idx) => {
        const thisTenantDocs = tenantDocsMap[tenant.id] || [];
        const floorLabel = formatFloorLabel(tenant.floorNo);
        const isExpanded = !collapsedTenants[idx];

        return (
          <div key={tenant.id || idx} className="app-details-section-card gc-collapsible-card">
            <div
              className="gc-collapsible-header"
              role="button"
              tabIndex={0}
              onClick={() => toggleTenant(idx)}
              onKeyDown={(e) => e.key === "Enter" && toggleTenant(idx)}
            >
              <div className="gc-collapsible-header-left">
                <span className="app-details-section-accent-bar" />
                <CardSectionHeader className="app-details-section-title">
                  {`${t("GC_TENANT")} ${idx + 1} - ${tenant.name || t("CS_NA")}`}
                </CardSectionHeader>
                <span className="gc-role-pill">{floorLabel}</span>
              </div>

              <div className="gc-collapsible-header-right">
                <EditStepBtn jumpTo="garbage-specifications" title={t("CORE_COMMON_EDIT")} />
                <svg
                  className={`gc-collapsible-chevron ${isExpanded ? "expanded" : ""}`}
                  width="18"
                  height="18"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2.5"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                >
                  <polyline points="6 9 12 15 18 9" />
                </svg>
              </div>
            </div>

            {isExpanded && (
              <div className="gc-collapsible-body">
                <div className="gc-details-kv-grid">
                  <KVCell labelKey="GC_FLOOR_UNIT" value={floorLabel} />
                  <KVCell labelKey="GC_TENANT_NAME" value={tenant.name} />
                  <KVCell labelKey="GC_TENANT_MOBILE_NO" value={tenant.mobileNumber} />
                  <KVCell labelKey="GC_TENANT_EMAIL_ID" value={tenant.email} />
                  <KVCell labelKey="GC_DOB" value={formatDobDisplay(tenant.dateOfBirth)} />
                  <KVCell
                    labelKey="GC_GENDER"
                    value={tenant.gender ? t(`COMMON_GENDER_${typeof tenant.gender === "object" ? tenant.gender.code : tenant.gender}`) : ""}
                  />
                  <KVCell labelKey="GC_GUARDIAN_NAME" value={tenant.guardianName} />
                  <KVCell
                    labelKey="GC_RELATIONSHIP"
                    value={tenant.relationShipType ? t(`GC_RELATION_${typeof tenant.relationShipType === "object" ? tenant.relationShipType.code : tenant.relationShipType}`) : ""}
                  />
                  <KVCell labelKey="GC_ADDRESS" value={tenant.address} />
                </div>

                {thisTenantDocs.length > 0 && (
                  <div className="gc-collapsible-subsection">
                    <div className="app-details-section-header-wrap">
                      <CardSectionHeader className="gc-collapsible-subsection-title">
                        {`${t("GC_TENANT_DOCS")} (${thisTenantDocs.length})`}
                      </CardSectionHeader>
                      <EditStepBtn jumpTo="garbage-documents" title={t("CORE_COMMON_EDIT")} />
                    </div>
                    <PropertyDocuments documents={toDocumentCards(thisTenantDocs)} />
                  </div>
                )}
              </div>
            )}
          </div>
        );
      })}

      {/* 7. Declaration & Submit */}
      <div className="app-details-section-card gc-check-submit-card">
        <CheckBox
          label={t("GC_FINAL_DECLARATION_MESSAGE")}
          onChange={() => setAgree(!agree)}
          checked={agree}
          styles={{ height: "auto" }}
        />
        <SubmitBar
          label={t("GC_COMMON_BUTTON_SUBMIT")}
          onSubmit={() => setShowOwnerUpdate(true)}
          disabled={!agree || updatingProfile}
        />
      </div>
      </div>
      {showOwnerUpdate && (
        <Modal
          headerBarMain={t("GC_OWNER_DETAILS")}
          headerBarEnd={
            <div
              className="gc-cursor-pointer"
              onClick={() => {
                if (updatingProfile) return;
                setPopupError(null);
                setShowOwnerUpdate(false);
              }}
            >
              <CloseSvg />
            </div>
          }
          actionCancelLabel={t("CS_COMMON_NO")}
          actionCancelOnSubmit={submitApplication}
          actionSaveLabel={t("CS_COMMON_YES")}
          actionSaveOnSubmit={confirmOwnerProfileUpdate}
          isDisabled={updatingProfile}
          error={popupError}
          setError={setPopupError}
        >
          <p>{t("GC_UPDATE_OWNER_DETAILS_CONFIRM")}</p>
        </Modal>
      )}
    </div>
  );
};

export default GCCheckPage;
