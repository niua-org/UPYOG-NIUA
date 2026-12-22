import React, { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { Card, CardHeader, CardSectionHeader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import { PROFILE_ROUTES } from "../utils/constants";

/**
 * @description
 * Read-only review step before Preview in the Create Family flow or family matching
 * in the Join Family flow.
 *
 * Renders a read-only collapsible summary of the six preceding detail steps so
 * the citizen can verify every detail before continuing. Each section exposes a
 * pencil edit icon that navigates back to that specific step with the query param
 * `?returnTo=checkPage` appended, so after the citizen saves that step they are
 * returned directly here instead of continuing the normal forward flow.
 *
 * On "Next" the component calls `onSelect(config.key, {})`. Create Family continues
 * to the unified Preview step, which contains family-member review, certificate
 * preview/download, self-attested document upload, and family submission. Join
 * Family continues to `PROFILE_ROUTES.FOUND_FAMILY`.
 *
 * @section Data sources
 * All displayed data comes from `formData` which is the per-member slice of
 * `Digit.SessionStorage("Family_Details")[memberId]` passed down by FamilyCreate.
 * No API calls are made from this component.
 *
 * @section Edit navigation
 * Edit URLs are built as absolute paths using `PROFILE_ROUTES.PROFILE_CREATE_FAMILY`
 * as the base. Relative paths were intentionally avoided because React Router
 * resolves them from the matched route segment, which caused incorrect redirects
 * to `profileDetails` (the wildcard fallback) in some navigation states.
 *
 * @section Multi-member support
 * When a second member is being added (`?member=<uuid>` in the URL), `formData`
 * already contains only that member's data (FamilyCreate keys session storage by
 * memberId). The CheckPage therefore always displays the correct member's details
 * without any extra logic.
 *
 * @param {Object}   props
 * @param {Object}   props.config       - Step config object from createfamilyconfig.js.
 *                                        Used for `config.key` when calling onSelect.
 * @param {Function} props.onSelect     - Wizard callback that advances to the next step.
 * @param {Object}   props.formData     - Accumulated wizard form data for the current
 *                                        member, keyed by each step's config.key.
 *
 * @example
 * // Registered in Module.js and resolved by Digit.ComponentRegistryService:
 * import FamilyCheckPage from "./ppp/FamilyCheckPage";
 * componentsToRegister = { ..., FamilyCheckPage };
 */


const isEmpty = (v) => v === null || v === undefined || String(v).trim() === "";

const display = (v, t) => {
  if (isEmpty(v)) return t("CS_NA");
  if (typeof v === "boolean") return v ? t("YES") : t("NO");
  if (typeof v === "object") {
    // Dropdown option shape
    const label = t(v.code) || t(v.name) || t(v.code);
    return label ? t(label) : t("CS_NA");
  }
  return String(v);
};

const formatReviewDate = (value) => {
  const isoDate = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(value || ""));
  return isoDate ? `${isoDate[3]}/${isoDate[2]}/${isoDate[1]}` : value;
};

const formatCurrency = (amount) => {
  if (isEmpty(amount)) return null;
  const num = Number(amount);
  return Number.isNaN(num) ? String(amount) : `₹ ${num.toLocaleString("en-IN")}`;
};

// ── Presentational atoms ──────────────────────────────────────────────────────

/** Single key-value row inside a section */
const KVRow = ({ label, value }) => {
  const { t } = useTranslation();
  const val = isEmpty(value) ? t("CS_NA") : value;
  return (
    <div className="check-page-kv-row">
      <span className="check-page-kv-label">{t(label)}</span>
      <span className={`check-page-kv-value${val === t("CS_NA") ? " check-page-kv-na" : ""}`}>{val}</span>
    </div>
  );
};

/** Pencil SVG edit icon button */
const EditIconBtn = ({ onClick, title }) => (
  <button type="button" className="check-page-edit-btn" onClick={onClick} title={title} aria-label={title}>
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2"
      strokeLinecap="round" strokeLinejoin="round">
      <path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7" />
      <path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z" />
    </svg>
  </button>
);

/**
 * Collapsible section card with header, edit icon, and key-value grid.
 * defaultExpanded=true for first section, false for rest.
 */
const SectionCard = ({ title, onEdit, editLabel, children, defaultExpanded = false }) => {
  const { t } = useTranslation();
  const [expanded, setExpanded] = useState(defaultExpanded);

  return (
    <div className="check-page-section-card">
      <div className="check-page-section-header" onClick={() => setExpanded((p) => !p)} role="button" tabIndex={0}
        onKeyDown={(e) => e.key === "Enter" && setExpanded((p) => !p)}>
        <div className="check-page-section-header-left">
          <span className="app-details-section-accent-bar" />
          <CardSectionHeader className="check-page-section-title">{t(title)}</CardSectionHeader>
        </div>
        <div className="check-page-section-header-right">
          {onEdit && <EditIconBtn onClick={(e) => { e.stopPropagation(); onEdit(); }} title={editLabel || t("CORE_COMMON_EDIT")} />}
          <svg className={`family-member-chevron${expanded ? " expanded" : ""}`} width="16" height="16"
            viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5"
            strokeLinecap="round" strokeLinejoin="round">
            <polyline points="6 9 12 15 18 9" />
          </svg>
        </div>
      </div>

      {expanded && <div className="check-page-section-body">{children}</div>}
    </div>
  );
};

/** Small sub-heading inside a section body */
const SubHeading = ({ label }) => {
  const { t } = useTranslation();
  return <div className="check-page-sub-heading">{t(label)}</div>;
};

// ── Section renderers ─────────────────────────────────────────────────────────

const ProfileSection = ({ data, t }) => {
  if (!data) return <KVRow label="CS_NA" value={null} />;
  const name = [data.firstName, data.lastName].filter(Boolean).join(" ") || data.name;
  const rows = [
    ["CORE_COMMON_NAME", name],
    ["CORE_COMMON_PROFILE_GENDER", display(data.gender, t)],
    ["CORE_COMMON_PROFILE_DOB", data.dob],
    ["CORE_COMMON_PROFILE_MOBILE_NUMBER", data.mobileNumber],
    ["CORE_COMMON_PROFILE_EMAIL", data.emailId],
    ["PROFILE_RELATIONSHIP_WITH_HOF", display(data.relationshipWithHof, t)],
    ["PROFILE_OCCUPATION", display(data.occupation, t)],
    ["PROFILE_CASTE", display(data.caste, t)],
    ["PROFILE_IS_SPECIALLY_ABLED", display(data.speciallyAbled, t)],
    ["PROFILE_VOTER_ENROLLED", display(data.voterEnrolled, t)],
    ...(data.voterEnrolled?.code === "YES" ? [
      ["PROFILE_VOTER_ID_NUMBER", data.voterIdNumber],
    ] : []),
    ["PROFILE_BIRTH_LOCATION", display(data.birthLocation, t)],
  ];
  return (
    <div className="check-page-kv-grid">
      {rows.map(([label, value]) => <KVRow key={label} label={label} value={value} />)}
    </div>
  );
};

const FamilyDetailsSection = ({ data, t }) => {
  if (!data) return <KVRow label="CS_NA" value={null} />;

  const relativeRow = (prefix, label) => {
    const alive = data[`${prefix}Alive`];
    const first = data[`${prefix}FirstName`];
    const last = data[`${prefix}LastName`];
    const name = [first, last].filter(Boolean).join(" ");
    if (alive === null || alive === undefined || alive === "") return null;
    const isDeceased = alive === false || alive === "NO" || alive?.code === "NO";
    return (
      <React.Fragment key={prefix}>
        <SubHeading label={label} />
        <div className="check-page-kv-grid">
          <KVRow label="FAMILY_IS_ALIVE" value={display(alive, t)} />
          {name && <KVRow label="CORE_COMMON_NAME" value={name} />}
          {isDeceased && (
            <KVRow
              label="CORE_COMMON_DEATH_DATE"
              value={formatReviewDate(data[`${prefix}DeathDate`])}
            />
          )}
        </div>
      </React.Fragment>
    );
  };

  return (
    <div>
      {relativeRow("father", "CORE_COMMON_FATHER_NAME")}
      {relativeRow("mother", "CORE_COMMON_MOTHER_NAME")}
      <SubHeading label="ES_MARITAL_STATUS" />
      <div className="check-page-kv-grid">
        <KVRow label="ES_MARITAL_STATUS" value={display(data.maritalStatus, t)} />
      </div>
      {data.maritalStatus?.code === "MARRIED" && relativeRow("spouse", "CORE_COMMON_SPOUSENAME")}
      {data.addressHouseNo && (
        <>
          <SubHeading label="FAMILY_ADDRESS_DETAILS_HEADER" />
          <div className="check-page-kv-grid">
            <KVRow label="HOUSE_NO" value={data.addressHouseNo} />
            <KVRow label="STREET_NAME" value={data.addressStreetName} />
            <KVRow label="ADDRESS_LINE1" value={data.addressLine1} />
            <KVRow label="ADDRESS_LINE2" value={data.addressLine2} />
            <KVRow label="LANDMARK" value={data.addressLandmark} />
            <KVRow label="CITY" value={display(data.addressCity, t)} />
            <KVRow label="LOCALITY" value={display(data.addressLocality, t)} />
            <KVRow label="PINCODE" value={data.addressPincode} />
          </div>
        </>
      )}
      {data.electricityConsumerNo && (
        <>
          <SubHeading label="FAMILY_ELECTRICITY_DETAILS_HEADER" />
          <div className="check-page-kv-grid">
            <KVRow label="FAMILY_ELECTRICITY_CONSUMER_NO" value={data.electricityConsumerNo} />
            <KVRow label="FAMILY_ELECTRICITY_PROVIDER" value={data.electricityProvider} />
            <KVRow label="FAMILY_PROPERTY_OWNERSHIP" value={data.propertyOwnership?.name} />
          </div>
        </>
      )}
    </div>
  );
};

const PropertySection = ({ data, t }) => {
  if (!data) return <KVRow label="CS_NA" value={null} />;
  const portfolio = Array.isArray(data.propertiesPortfolio) ? data.propertiesPortfolio : [];
  if (data.noProperty) {
    return <KVRow label="PROFILE_NO_PROPERTY" value={t("YES")} />;
  }
  if (!portfolio.length) return <KVRow label="CS_NA" value={null} />;
  return (
    <div>
      {portfolio.map((prop, idx) => (
        <div key={idx}>
          {portfolio.length > 1 && <SubHeading label={`${t("ES_PROPERTY")} ${idx + 1}`} />}
          <div className="check-page-kv-grid">
            <KVRow label="ES_LOCALITY_TYPE" value={display(prop.localityType, t)} />
            <KVRow label="ES_OWNERSHIP_TYPE" value={display(prop.ownershipType, t)} />
            <KVRow label="ES_PROPERTY_ID" value={prop.upyogPropertyId || prop.propertyId || prop.ruralPropertyId} />
            <KVRow label="PROFILE_PROPERTY_ADDRESS" value={prop.propertyAddress || t("PROFILE_NOT_APPLICABLE")} />
          </div>
        </div>
      ))}
    </div>
  );
};

const IncomeSection = ({ data, t }) => {
  if (!data) return <KVRow label="CS_NA" value={null} />;
  if (data.hasIncomeSource === "No") return <KVRow label="PROFILE_HAS_INCOME_SOURCE" value={t("NO")} />;
  const list = Array.isArray(data.incomeList) ? data.incomeList : [];
  if (!list.length) return <KVRow label="CS_NA" value={null} />;
  return (
    <div>
      {list.map((inc, idx) => (
        <div key={inc.id || idx}>
          {list.length > 1 && <SubHeading label={`${t("PROFILE_INCOME")} ${idx + 1}`} />}
          <div className="check-page-kv-grid">
            <KVRow label="PROFILE_INCOME_SOURCE" value={display(inc.incomeSource, t)} />
            <KVRow label="PROFILE_ANNUAL_INCOME" value={formatCurrency(inc.annualIncome)} />
            <KVRow label="PROFILE_HAS_TAX_ID" value={inc.hasTaxId ? t(inc.hasTaxId === "Yes" ? "YES" : "NO") : null} />
            {inc.hasTaxId === "Yes" && inc.taxIdType && (
              <KVRow label={display(inc.taxIdType, t)} value={inc.taxIdNumber} />
            )}
          </div>
        </div>
      ))}
    </div>
  );
};

const VehicleSection = ({ data, t }) => {
  if (!data) return <KVRow label="CS_NA" value={null} />;
  if (data.hasVehicle === "No") return <KVRow label="PROFILE_DO_YOU_HAVE_VEHICLE" value={t("NO")} />;
  const list = Array.isArray(data.vehicleList) ? data.vehicleList : [];
  if (!list.length) return <KVRow label="CS_NA" value={null} />;
  return (
    <div>
      {list.map((veh, idx) => (
        <div key={veh.id || idx}>
          {list.length > 1 && <SubHeading label={`${t("PROFILE_VEHICLE")} ${idx + 1}`} />}
          <div className="check-page-kv-grid">
            <KVRow label="PROFILE_VEHICLE_TYPE" value={display(veh.vehicleType, t)} />
            <KVRow label="PROFILE_VEHICLE_CATEGORY" value={display(veh.vehicleCategory, t)} />
            <KVRow label="PROFILE_VEHICLE_FUEL_TYPE" value={display(veh.fuelType, t)} />
            <KVRow label="PROFILE_VEHICLE_NO" value={veh.vehicleNo} />
            <KVRow label="PROFILE_VEHICLE_PURCHASE_YEAR" value={veh.purchaseYear} />
          </div>
        </div>
      ))}
    </div>
  );
};

const OtherDetailsSection = ({ data, t }) => {
  if (!data) return <KVRow label="CS_NA" value={null} />;
  const landList = Array.isArray(data.agricultureList) ? data.agricultureList : [];
  return (
    <div>
      <SubHeading label="PROFILE_EDUCATION_DETAILS" />
      <div className="check-page-kv-grid">
        <KVRow label="PROFILE_HIGHEST_EDUCATION" value={display(data.highestEducation, t)} />
        {data.highestEducation?.code !== "BELOW_10TH" && (
          <KVRow label="PROFILE_EDUCATION_PASSING_YEAR" value={display(data.passingYear, t)} />
        )}
        <KVRow label="PROFILE_HAS_BANK_ACCOUNT" value={display(data.hasBankAccount, t)} />
        {data.hasBankAccount?.code === "YES" && (
          <>
            <KVRow label="PROFILE_BANK_NAME" value={data.bankName} />
            <KVRow label="PROFILE_BRANCH_NAME" value={data.branchName} />
            <KVRow label="PROFILE_IFSC_CODE" value={data.ifscCode} />
            <KVRow label="PROFILE_ACCOUNT_HOLDER_NAME" value={data.accountHolderName} />
            <KVRow label="PROFILE_BANK_ACCOUNT_NUMBER" value={data.bankAccountNumber} />
          </>
        )}
      </div>

      <SubHeading label="PROFILE_AGRICULTURE_PROPERTY_DETAILS" />
      <div className="check-page-kv-grid">
        <KVRow label="PROFILE_OWN_AGRICULTURAL_LAND" value={display(data.ownsAgriculturalLand, t)} />
      </div>
      {data.ownsAgriculturalLand?.code === "YES" && landList.map((land, idx) => (
        <div key={land.id || idx}>
          {landList.length > 1 && <SubHeading label={`${t("PROFILE_AGRICULTURE_LAND")} ${idx + 1}`} />}
          <div className="check-page-kv-grid">
            <KVRow label="AGRICULTURE_LAND_PLACE" value={display(land.localityType, t)} />
            <KVRow label="PROFILE_AGRICULTURAL_LAND_IN_STATE" value={display(land.landLocatedInState, t)} />
            {land.landLocatedInState?.code === "YES" && (
              <>
                <KVRow label="PROFILE_DISTRICT" value={display(land.district, t)} />
                <KVRow label="PROFILE_WARD_VILLAGE" value={display(land.wardVillage, t)} />
                <KVRow label="PROFILE_UNIT_OF_LAND" value={display(land.landUnit, t)} />
                <KVRow label="PROFILE_LAND_AREA" value={land.landArea} />
              </>
            )}
          </div>
        </div>
      ))}
    </div>
  );
};

/**
 * Renders the complete family-details review as collapsible, editable sections.
 *
 * @param {Object} props
 * @param {Object} props.formData - Accumulated wizard data for the current member.
 * @param {string} [props.title="ES_TITLE_CHECK_YOUR_DETAILS"] - Translation key for the summary heading.
 * @param {Function} [props.onEditStep] - Callback invoked with the step key when a section's edit action is selected.
 * @returns {React.ReactElement} Summary heading and family-details section cards.
 */
export const FamilyDetailsSummary = ({ formData, title = "ES_TITLE_CHECK_YOUR_DETAILS", onEditStep }) => {
  const { t } = useTranslation();
  const profileData = formData?.profileDetails;
  const familyData = formData?.allFamilyDetails;
  const propertyData = formData?.property;
  const incomeData = formData?.income;
  const vehicleData = formData?.vehicles;
  const otherData = formData?.otherDetails;

  return (
    <>
      <CardHeader>{t(title, { defaultValue: title })}</CardHeader>
      <SectionCard title="ES_TITLE_PROFILE_DETAILS" onEdit={onEditStep ? () => onEditStep("profileDetails") : null} defaultExpanded={true}>
        <ProfileSection data={profileData} t={t} />
      </SectionCard>
      <SectionCard title="ES_TITLE_FAMILY_DETAILS" onEdit={onEditStep ? () => onEditStep("familyDetails") : null}>
        <FamilyDetailsSection data={familyData} t={t} />
      </SectionCard>
      <SectionCard title="ES_TITILE_PROPERTY_DETAILS" onEdit={onEditStep ? () => onEditStep("propertyDetails") : null}>
        <PropertySection data={propertyData} t={t} />
      </SectionCard>
      <SectionCard title="ES_TITLE_INCOME_DETAILS" onEdit={onEditStep ? () => onEditStep("incomeDetails") : null}>
        <IncomeSection data={incomeData} t={t} />
      </SectionCard>
      <SectionCard title="ES_TITLE_VEHICLE_DETAILS" onEdit={onEditStep ? () => onEditStep("vehicles") : null}>
        <VehicleSection data={vehicleData} t={t} />
      </SectionCard>
      <SectionCard title="ES_TITLE_OTHER_DETAILS" onEdit={onEditStep ? () => onEditStep("otherDetails") : null}>
        <OtherDetailsSection data={otherData} t={t} />
      </SectionCard>
    </>
  );
};

/**
 * Renders the family details as read-only content without collapsible cards or
 * edit actions.
 *
 * @param {Object} props
 * @param {Object} props.formData - Accumulated wizard data for the current member.
 * @returns {React.ReactElement} Read-only content for each family-details section.
 */
export const FamilyMemberDetailsContent = ({ formData }) => {
  const { t } = useTranslation();
  const profileData = formData?.profileDetails;
  const familyData = formData?.allFamilyDetails;
  const propertyData = formData?.property;
  const incomeData = formData?.income;
  const vehicleData = formData?.vehicles;
  const otherData = formData?.otherDetails;

  return (
    <>
      <SubHeading label="ES_TITLE_PROFILE_DETAILS" />
      <ProfileSection data={profileData} t={t} />
      <SubHeading label="ES_TITLE_FAMILY_DETAILS" />
      <FamilyDetailsSection data={familyData} t={t} />
      <SubHeading label="ES_TITILE_PROPERTY_DETAILS" />
      <PropertySection data={propertyData} t={t} />
      <SubHeading label="ES_TITLE_INCOME_DETAILS" />
      <IncomeSection data={incomeData} t={t} />
      <SubHeading label="ES_TITLE_VEHICLE_DETAILS" />
      <VehicleSection data={vehicleData} t={t} />
      <SubHeading label="ES_TITLE_OTHER_DETAILS" />
      <OtherDetailsSection data={otherData} t={t} />
    </>
  );
};

/**
 * FamilyCheckPage — Final review before the unified Preview step in Create Family
 * or the family-matching step in Join Family.
 *
 * Orchestrates six `SectionCard` instances (one per preceding step) and a
 * a Next SubmitBar. Each section card is independently collapsible and carries
 * an edit icon that navigates to the corresponding step with `returnTo=checkPage`
 * so the citizen is returned here after saving.
 *
 * @param {Object}   props
 * @param {Object}   props.config    - Step config from createfamilyconfig.js.
 *                                     `config.key` is passed to onSelect on submit.
 * @param {Function} props.onSelect  - Wizard advancement callback provided by FamilyCreate.
 *                                     Called as `onSelect(config.key, {})` on submit.
 * @param {Object}   props.formData  - Per-member wizard data slice from FamilyCreate.
 *                                     Keys: profileDetails, allFamilyDetails, property,
 *                                     income, vehicles, and otherDetails.
 * @returns {React.ReactElement}
 */

const FamilyCheckPage = ({ config, onSelect, formData }) => {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const navigate = Digit.Hooks.useCustomNavigate();

  // Preserve ?member= and ?flow= when navigating to edit steps
  const memberParam = searchParams.get("member");
  const flowParam = searchParams.get("flow");

  const FAMILY_CREATE_BASE = PROFILE_ROUTES.PROFILE_CREATE_FAMILY;
  const buildEditUrl = (route) => {
    const params = new URLSearchParams();
    if (memberParam) params.set("member", memberParam);
    if (flowParam) params.set("flow", flowParam);
    params.set("returnTo", "checkPage");
    return `${FAMILY_CREATE_BASE}/${route}?${params.toString()}`;
  };

  const goToStep = (route) => navigate(buildEditUrl(route));

  return (
    <React.Fragment>
      <Card>
        <FamilyDetailsSummary formData={formData} onEditStep={goToStep} />

        <SubmitBar label={t("COMMON_SAVE_NEXT")} onSubmit={() => onSelect(config.key, {})} />
      </Card>
    </React.Fragment>
  );
};

export default FamilyCheckPage;