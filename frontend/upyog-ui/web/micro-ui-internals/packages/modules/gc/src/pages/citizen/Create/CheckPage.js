import React, { useState } from "react";
import {
  Card,
  CardHeader,
  CardSectionHeader,
  CheckBox,
  SubmitBar,
} from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { multiUnits } from "../../../utils";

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
  const [collapsedTenants, setCollapsedTenants] = useState({});

  const location = value?.gcpropertylocdetails || {};
  const address = value?.address || {};
  const specifications = value?.gcspecifications || {};
  const gcdocuments = value?.gcdocuments || {};
  const ownerDocs = gcdocuments?.ownerDocuments || [];
  const tenantDocsMap = gcdocuments?.tenantDocuments || {};

  const ownerForm = value?.owner || {};
  const ownerInfo = location?.ownerInfo || {};
  const ownerName = ownerForm?.applicantName || ownerInfo?.name || t("CS_NA");
  const ownerMobile = ownerForm?.mobileNumber || ownerInfo?.mobileNumber || t("CS_NA");
  const ownerEmail = ownerForm?.emailId || ownerInfo?.emailId || t("CS_NA");
  const ownerGender =
    (typeof ownerForm?.gender === "object" ? ownerForm?.gender?.code : ownerForm?.gender) ||
    ownerInfo?.gender ||
    "";
  const ownerGuardian = ownerForm?.guardianName || ownerInfo?.fatherOrHusbandName || "";
  const ownerRelationship =
    (typeof ownerForm?.relationShipType === "object"
      ? ownerForm?.relationShipType?.name || ownerForm?.relationShipType?.code
      : ownerForm?.relationShipType) || "";
  const ownerAltMobile = ownerForm?.alternateNumber || "";

  const typeCode = specifications?.typeOfCollection?.code || specifications?.typeOfCollection;
  const isMulti = multiUnits.includes(typeCode);
  const tenants =
    isMulti && specifications?.occupancyType !== "FULL_OWNER"
      ? specifications?.tenants || []
      : [];

  const formatSingleFloor = (val) => {
    const str = String(val).trim();
    if (str === "0") return t("GC_FLOOR_GROUND");
    if (str === "0-B") return t("GC_FLOOR_0_UNIT_2");
    const num = Number(str);
    if (!Number.isNaN(num) && String(num) === str) {
      const suffix = num === 1 ? "st" : num === 2 ? "nd" : num === 3 ? "rd" : "th";
      return `${num}${suffix} Floor (${num})`;
    }
    return str;
  };

  const formatFloor = (floorNo) => {
    if (floorNo === null || floorNo === undefined || floorNo === "") return t("CS_NA");
    return String(floorNo)
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean)
      .map(formatSingleFloor)
      .join(", ");
  };

  const GCDocuments = Digit?.ComponentRegistryService?.getComponent("GCDocuments");

  const getTranslatedValue = (val) => {
    if (!val) return t("CS_NA");
    if (typeof val === "object") {
      return (
        val?.name ||
        (val?.label && val?.label !== "Locality" ? val.label : null) ||
        (val?.i18nKey ? t(val.i18nKey) : val?.code) ||
        t("CS_NA")
      );
    }
    return t(String(val));
  };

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
              <span>{getTranslatedValue(specifications.typeOfCollection)}</span>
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
          <KVCell labelKey="GC_HOUSE_NO" value={location?.houseNo} />
          <KVCell labelKey="GC_HOUSE_NAME" value={location?.houseName} />
          <KVCell labelKey="GC_STREET_NAME" value={location?.streetName} />
          <KVCell labelKey="GC_ADDRESS_LINE1" value={location?.addressline1} />
          {location?.addressline2 && <KVCell labelKey="GC_ADDRESS_LINE2" value={location.addressline2} />}
          <KVCell labelKey="GC_LANDMARK" value={location?.landmark} />
          <KVCell labelKey="GC_CITY" value={location?.city ? getTranslatedValue(location.city) : null} />
          <KVCell labelKey="GC_LOCALITY" value={location?.locality ? getTranslatedValue(location.locality) : null} />
          <KVCell labelKey="GC_ADDRESS_PINCODE" value={location?.pincode} />
        </div>
      </SectionCard>

      {/* 2. Owner Details */}
      <SectionCard
        title={t("ES_TITILE_OWNER_DETAILS")}
        jumpTo="applicant-details"
        editTitle={t("CORE_COMMON_EDIT")}
      >
        <div className="gc-details-kv-grid">
          <KVCell labelKey="GC_APPLICANT_NAME" value={ownerName} />
          <KVCell labelKey="GC_MOBILE_NUMBER" value={ownerMobile} />
          <KVCell labelKey="GC_EMAIL" value={ownerEmail} />
          {ownerAltMobile && <KVCell labelKey="GC_ALT_MOBILE_NUMBER" value={ownerAltMobile} />}
          {ownerGender && <KVCell labelKey="GC_GENDER" value={t(ownerGender)} />}
          {ownerGuardian && <KVCell labelKey="PT_FORM3_GUARDIAN_NAME" value={ownerGuardian} />}
          {ownerRelationship && <KVCell labelKey="PT_FORM3_RELATIONSHIP" value={t(ownerRelationship)} />}
        </div>
      </SectionCard>

      {/* 3. Property Address */}
      <SectionCard
        title={t("PT_PROPERTY_ADDRESS_SUB_HEADER")}
        jumpTo="address-details"
        editTitle={t("CORE_COMMON_EDIT")}
      >
        <div className="gc-details-kv-grid">
          {address?.addressType && (
            <KVCell labelKey="COMMON_ADDRESS_TYPE" value={getTranslatedValue(address.addressType)} />
          )}
          <KVCell labelKey="GC_HOUSE_NO" value={address?.houseNo} />
          <KVCell labelKey="GC_STREET_NAME" value={address?.streetName} />
          <KVCell labelKey="GC_ADDRESS_LINE1" value={address?.addressLine1} />
          {address?.addressLine2 && <KVCell labelKey="GC_ADDRESS_LINE2" value={address.addressLine2} />}
          {address?.landmark && <KVCell labelKey="GC_LANDMARK" value={address.landmark} />}
          <KVCell labelKey="GC_CITY" value={address?.city ? getTranslatedValue(address.city) : null} />
          <KVCell labelKey="GC_LOCALITY" value={address?.locality ? getTranslatedValue(address.locality) : null} />
          <KVCell labelKey="GC_ADDRESS_PINCODE" value={address?.pincode} />
        </div>
      </SectionCard>

      {/* 4. Collection Specifications */}
      <SectionCard
        title={t("GC_GARBAGE_SPECIFICATIONS")}
        jumpTo="garbage-specifications"
        editTitle={t("CORE_COMMON_EDIT")}
      >
        <div className="gc-details-kv-grid">
          <KVCell labelKey="GC_TYPE_OF_COLLECTION" value={getTranslatedValue(specifications?.typeOfCollection)} />
          <KVCell labelKey="GC_CATEGORY" value={getTranslatedValue(specifications?.category)} />
          <KVCell labelKey="GC_SUB_CATEGORY" value={getTranslatedValue(specifications?.subCategory)} />
          <KVCell labelKey="GC_SUB_CATEGORY_TYPE" value={getTranslatedValue(specifications?.subCategoryType)} />
          <KVCell labelKey="GC_SPECIAL_CATEGORY" value={getTranslatedValue(specifications?.specialCategory)} />
          {specifications?.oldGarbageId && <KVCell labelKey="GC_OLD_GARBAGE_ID" value={specifications.oldGarbageId} />}
          <KVCell labelKey="GC_IS_INHERITANCE" value={specifications?.isInheritance ? t("YES") : t("NO")} />
          {isMulti && <KVCell labelKey="GC_BUILDING_OCCUPANCY" value={getOccupancyLabel()} />}
          {isMulti && specifications?.occupancyType !== "FULLY_RENTED" && specifications?.ownerFloor !== "NONE" && (
            <KVCell
              labelKey="GC_OWNER_OCCUPIED_FLOOR"
              value={formatFloor(specifications?.ownerFloor ?? "0")}
            />
          )}
          {isMulti && <KVCell labelKey="GC_NO_OF_UNITS" value={String(specifications?.no_of_units || 1)} />}
        </div>
      </SectionCard>

      {/* 5. Owner Uploaded Documents */}
      <SectionCard
        title={`${t("GC_OWNER_DOCUMENTS")} (${ownerDocs.length})`}
        jumpTo="garbage-documents"
        editTitle={t("CORE_COMMON_EDIT")}
      >
        {ownerDocs.length > 0 ? (
          <Card className="chb-doc-card">
            {ownerDocs.map((doc, index) => (
              <div key={`owner-doc-${index}`} className="chb-doc-item">
                <CardSectionHeader>{t("GC_" + doc?.documentType?.replaceAll(".", "_"))}</CardSectionHeader>
                {GCDocuments ? (
                  <GCDocuments value={ownerDocs} Code={doc?.documentType} index={index} />
                ) : (
                  <span>{doc?.documentType}</span>
                )}
              </div>
            ))}
          </Card>
        ) : (
          <p className="gc-check-empty-text">{t("CS_NA")}</p>
        )}
      </SectionCard>

      {/* 6. Collapsible Tenant Cards & Documents (matching Member cards in Family Application Details) */}
      {tenants.map((tenant, idx) => {
        const thisTenantDocs = tenantDocsMap[tenant.id] || [];
        const floorLabel = formatFloor(tenant.floorNo);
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
                </div>

                {thisTenantDocs.length > 0 && (
                  <div className="gc-collapsible-subsection">
                    <div className="app-details-section-header-wrap">
                      <CardSectionHeader className="gc-collapsible-subsection-title">
                        {`${t("GC_TENANT_DOCS")} (${thisTenantDocs.length})`}
                      </CardSectionHeader>
                      <EditStepBtn jumpTo="garbage-documents" title={t("CORE_COMMON_EDIT")} />
                    </div>
                    <Card className="chb-doc-card">
                      {thisTenantDocs.map((doc, dIdx) => (
                        <div key={`tdoc-${dIdx}`} className="chb-doc-item">
                          <CardSectionHeader>{t("GC_" + doc?.documentType?.replaceAll(".", "_"))}</CardSectionHeader>
                          {GCDocuments ? (
                            <GCDocuments value={thisTenantDocs} Code={doc?.documentType} index={dIdx} />
                          ) : (
                            <span>{doc?.documentType}</span>
                          )}
                        </div>
                      ))}
                    </Card>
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
          onSubmit={onSubmit}
          disabled={!agree}
        />
      </div>
      </div>
    </div>
  );
};

export default GCCheckPage;
