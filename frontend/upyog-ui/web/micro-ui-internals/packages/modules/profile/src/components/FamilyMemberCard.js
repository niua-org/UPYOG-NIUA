import React, { useState } from "react";
import { useTranslation } from "react-i18next";
import { CardSectionHeader } from "@nudmcdgnpm/digit-ui-react-components";
import PropertyDocuments from "../../../templates/ApplicationDetails/components/PropertyDocuments";

const isEmpty = (val) => val === null || val === undefined || val === "";

/**
 * Formats an epoch timestamp or date string into DD/MM/YYYY for presentation.
 * Handles epoch numbers, ISO date strings (YYYY-MM-DD) and plain strings.
 *
 * @param {number|string} val - Timestamp epoch or date string.
 * @param {Function} t - Localization function.
 * @returns {string} Formatted date string or NA label.
 */
export const formatFamilyDate = (val, t) => {
  if (isEmpty(val) || val === 0) return t("CS_NA");
  if (typeof val === "number") {
    const converted = Digit.DateUtils?.ConvertEpochToDate?.(val);
    return converted ? converted : t("CS_NA");
  }
  const iso = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(val));
  if (iso) return `${iso[3]}/${iso[2]}/${iso[1]}`;
  return String(val);
};

/**
 * Formats a numeric monetary value in INR format, preserving 0 values.
 *
 * @param {number|string} amount - Annual income or currency amount.
 * @param {Function} t - Localization function.
 * @returns {string} Formatted INR string or NA label.
 */
export const formatFamilyCurrency = (amount, t) => {
  if (isEmpty(amount)) return t("CS_NA");
  const num = Number(amount);
  if (Number.isNaN(num)) return String(amount);
  return `₹ ${num.toLocaleString("en-IN")}`;
};

/**
 * Formats a boolean flag into localized YES / NO, or NA when absent.
 *
 * @param {boolean|undefined|null} flag - Boolean indicator.
 * @param {Function} t - Localization function.
 * @returns {string} Translated YES, NO, or NA.
 */
export const formatFamilyBoolean = (flag, t) => {
  if (flag === null || flag === undefined) return t("CS_NA");
  return flag ? t("YES") : t("NO");
};

/**
 * Masks an identifier (e.g. Aadhaar), showing only the last 4 characters.
 *
 * @param {string|number} val - Raw identifier.
 * @param {Function} t - Localization function.
 * @returns {string} Masked identifier or NA label.
 */
export const maskFamilyIdentifier = (val, t) => {
  if (isEmpty(val)) return t("CS_NA");
  const str = String(val);
  return str.length <= 4 ? str : `XXXX XXXX ${str.slice(-4)}`;
};

/**
 * Renders a reusable key-value grid using the template's native styling.
 *
 * @param {Object} props - Component props.
 * @param {Array<Object>} props.items - Array of { title, value } pairs.
 * @returns {React.ReactElement} Key-value grid element.
 */
const KeyValueGrid = ({ items }) => {
  const { t } = useTranslation();
  return (
    <div className="app-details-kv-grid">
      {items.map((item, idx) => {
        const displayVal = isEmpty(item.value) ? t("CS_NA") : item.value;
        const isMuted = displayVal === t("CS_NA");
        return (
          <div className="app-details-kv-cell" key={`${item.title}-${idx}`}>
            <p className="app-details-kv-label">{t(item.title)}</p>
            <div className={`app-details-kv-value ${isMuted ? "muted" : ""}`}>{displayVal}</div>
          </div>
        );
      })}
    </div>
  );
};

/**
 * Generic table using the template's native table styling.
 *
 * @param {Object} props - Component props.
 * @param {Array<{header: string, render: Function}>} props.columns - Column definitions.
 * @param {Array<Object>} props.rows - Row data.
 * @returns {React.ReactElement} Table element.
 */
const DataTable = ({ columns, rows }) => {
  const { t } = useTranslation();
  return (
    <div className="app-details-table-wrapper">
      <table className="app-details-modern-table">
        <thead>
          <tr>
            {columns.map((c) => (
              <th key={c.header}>{t(c.header)}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row, rIdx) => (
            <tr key={row?.id ? row.id : rIdx}>
              {columns.map((c) => {
                const val = c.render(row, t);
                return <td key={c.header}>{isEmpty(val) ? t("CS_NA") : val}</td>;
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
};

/**
 * Sub-section wrapper: title + table (or NA when there are no rows).
 */
const SubSection = ({ title, columns, rows }) => {
  const { t } = useTranslation();
  return (
    <div className="family-member-subsection">
      <h4 className="family-member-subsection-title">{t(title)}</h4>
      {rows.length > 0 ? <DataTable columns={columns} rows={rows} /> : <p className="family-member-empty-text">{t("CS_NA")}</p>}
    </div>
  );
};

const asArray = (v) => (Array.isArray(v) ? v : []);

/**
 * Returns "First Last" for a given relation type from relationDetails.
 */
const getRelationName = (relations, type) => {
  const rel = relations.find((r) => r?.relationType === type);
  if (!rel) return null;
  const name = [rel.firstName, rel.lastName].filter(Boolean).join(" ");
  return name ? name : null;
};

/**
 * Collapsible card displaying a single family member's complete profile,
 * verification, voter/divyang info, relations, bank, land, education, place of birth,
 * income, vehicles, properties, and uploaded documents.
 *
 * @param {Object} props - Component props.
 * @param {Object} props.member - Family member object from family search response.
 * @param {number} props.index - Zero-based member index.
 * @param {boolean} [props.defaultExpanded=false] - Whether section starts expanded.
 * @returns {React.ReactElement} Collapsible member section.
 */
const FamilyMemberCard = ({ member, index, defaultExpanded = false }) => {
  const { t } = useTranslation();
  const [isExpanded, setIsExpanded] = useState(defaultExpanded);

  const citizen = member?.citizenDetails;
  const memberName = member?.name ? member.name : t("CS_NA");
  const memberStatus = !isEmpty(member?.active) ? (member.active ? t("ACTIVE") : t("INACTIVE")) : t("CS_NA");

  const incomes = asArray(member?.incomes);
  const vehicles = asArray(member?.vehicles);
  const properties = asArray(member?.properties);
  const relations = asArray(member?.relationDetails);
  const bankDetails = asArray(member?.bankDetails);
  const landDetails = asArray(member?.agricultureLandDetails);
  const educationDetails = asArray(member?.educationalDetails);
  const pobDetails = asArray(member?.pobDetails);

  // Divyang info lives on the member root (citizenDetails.isSpeciallyAbled is not reliable)
  const isDivyang = !isEmpty(member?.isDivyang) ? member.isDivyang : citizen?.isSpeciallyAbled;

  const profileItems = [
    { title: "CORE_COMMON_NAME", value: member?.name },
    { title: "ES_MEMBER_ID", value: member?.memberId },
    { title: "CORE_COMMON_MOBILE_NUMBER", value: member?.mobileNumber },
    { title: "CORE_COMMON_PROFILE_EMAIL", value: citizen?.emailId },
    { title: "CORE_COMMON_GENDER", value: member?.gender ? t(member.gender) : null },
    { title: "CORE_COMMON_PROFILE_DOB", value: formatFamilyDate(member?.dob, t) },
    { title: "RELATIONSHIP_WITH_HEAD", value: member?.relationshipWithHead ? t(member.relationshipWithHead) : null },
    { title: "CS_INBOX_STATUS_FILTER", value: memberStatus },
    { title: "ES_MARITAL_STATUS", value: member?.maritalStatus ? t(member.maritalStatus) : null },
    { title: "ES_RESIDING_IN_INDIA", value: formatFamilyBoolean(member?.residingInIndia, t) },
    { title: "ES_MEMBER_VERIFIED", value: formatFamilyBoolean(member?.isVerified, t) },
    { title: "ES_IDENTITY_VERIFIED", value: formatFamilyBoolean(citizen?.isIdentityVerified, t) },
    ...(citizen?.isIdentityVerified
      ? [
          { title: "ES_IDENTITY_VERIFIED_SOURCE", value: citizen?.identityVerifiedSource ? t(citizen.identityVerifiedSource) : null },
          { title: "ES_IDENTITY_VERIFIED_DATE", value: formatFamilyDate(citizen?.identityVerifiedDate, t) },
        ]
      : []),
    { title: "CORE_COMMON_FATHER_NAME", value: citizen?.fatherName || getRelationName(relations, "FATHER") },
    { title: "CORE_COMMON_MOTHER_NAME", value: citizen?.motherName || getRelationName(relations, "MOTHER") },
    { title: "CORE_COMMON_SPOUSENAME", value: citizen?.spouseName || getRelationName(relations, "SPOUSE") },
    { title: "PROFILE_CASTE", value: citizen?.caste },
    { title: "PROFILE_SPECIALLY_ABLED", value: formatFamilyBoolean(isDivyang, t) },
    ...(isDivyang
      ? [
          { title: "PROFILE_DISABILITY_TYPE", value: member?.divyangType ? t(member.divyangType) : null },
          {
            title: "PROFILE_DISABILITY_PERCENTAGE",
            value: !isEmpty(member?.divyangPercentage) ? `${member.divyangPercentage}%` : null,
          },
          {
            title: "ES_DIVYANG_CERT_ISSUED_BY",
            value: member?.divyangCertificateIssuedBy ? t(member.divyangCertificateIssuedBy) : null,
          },
          { title: "ES_DIVYANG_CERT_VALIDITY", value: formatFamilyDate(member?.divyangCertificateValidity, t) },
        ]
      : []),
    { title: "ES_VOTER_IN_STATE", value: formatFamilyBoolean(member?.isVoterInState, t) },
    ...(member?.isVoterInState
      ? [
          { title: "ES_VOTER_ID_NUMBER", value: member?.voterIdNumber },
          { title: "ES_VOTER_ID_ISSUE_DATE", value: formatFamilyDate(member?.voterIdIssueDate, t) },
          { title: "ES_VOTER_ERO", value: member?.voterElectoralRegistrationOfficer },
        ]
      : []),
  ];

  // ---------- Documents (deduped by filestoreId) ----------
  const docValues = [];
  const seenFileStoreIds = new Set();
  const addDocPreview = (label, fileStoreId, documentType, refId) => {
    if (!fileStoreId || seenFileStoreIds.has(fileStoreId)) return;
    seenFileStoreIds.add(fileStoreId);
    docValues.push({
      title: refId ? `${label} (${refId})` : label,
      fileStoreId,
      documentType,
    });
  };

  asArray(citizen?.documents).forEach((doc) => {
    addDocPreview(doc?.documentType ? t(doc.documentType) : t("ES_DOCUMENT"), doc?.filestoreId, doc?.documentType);
  });

  incomes.forEach((inc) => {
    const sal = inc?.salaryProofDocument;
    if (sal?.filestoreId) {
      addDocPreview(sal.documentType ? t(sal.documentType) : t("ES_SALARY_PROOF"), sal.filestoreId, sal.documentType, inc?.identifierValue);
    }
    const tax = inc?.taxProofDocument;
    if (tax?.filestoreId) {
      addDocPreview(tax.documentType ? t(tax.documentType) : t("ES_TAX_PROOF"), tax.filestoreId, tax.documentType, inc?.identifierValue);
    }
  });

  vehicles.forEach((v) => {
    const rc = v?.rcDocument;
    if (rc?.filestoreId) {
      addDocPreview(rc.documentType ? t(rc.documentType) : t("ES_VEHICLE_RC"), rc.filestoreId, rc.documentType, v?.vehicleNumber);
    }
  });

  properties.forEach((p) => {
    const doc = p?.document;
    if (doc?.filestoreId) {
      addDocPreview(
        doc.documentType ? t(doc.documentType) : t("ES_PROPERTY_DOCUMENT"),
        doc.filestoreId,
        doc.documentType,
        p?.urbanPropertyDetail?.upyogPropertyId || p?.propertyId
      );
    }
  });

  // Member-level documents (DOB proof, identity proof, disability, voter etc.)
  asArray(member?.documents).forEach((doc) => {
    if (doc?.active === false) return;
    addDocPreview(doc?.ownerType ? t(doc.ownerType) : t("ES_DOCUMENT"), doc?.filestoreId, doc?.documentType);
  });

  // Fallbacks in case the file ids exist only on the member root
  addDocPreview(t("ES_VOTER_ID_DOCUMENT"), member?.voterIdDocFilestoreId, "VOTER_ID");
  addDocPreview(t("ES_DIVYANG_CERT_DOCUMENT"), member?.divyangDocFilestoreId, "DIVYANG_CERT");
  addDocPreview(t("ES_MEMBER_PHOTO"), member?.photo, "PHOTO");

  return (
    <div className="family-member-collapsible">
      <button
        type="button"
        className="family-member-header"
        onClick={() => setIsExpanded((prev) => !prev)}
        aria-expanded={isExpanded}
      >
        <div className="family-member-header-left">
          <span className="app-details-section-accent-bar" />
          <CardSectionHeader className="app-details-section-title">
            {`${t("MEMBER")} ${index + 1} - ${memberName}`}
          </CardSectionHeader>
          {member?.isHead ? <span className="family-hof-badge">{t("HEAD_OF_FAMILY")}</span> : null}
          {!member?.isHead && member?.relationshipWithHead ? (
            <span className="family-relation-badge">{t(member.relationshipWithHead)}</span>
          ) : null}
        </div>
        <span className="family-member-toggle">
          <svg
            className={`family-member-chevron ${isExpanded ? "expanded" : ""}`}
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
        </span>
      </button>

      {isExpanded && (
        <div className="family-member-body">
          <KeyValueGrid items={profileItems} />

          <SubSection
            title="ES_FAMILY_RELATION_DETAILS"
            rows={relations}
            columns={[
              { header: "ES_RELATION_TYPE", render: (r, tt) => (r?.relationType ? tt(r.relationType) : null) },
              { header: "CORE_COMMON_NAME", render: (r) => [r?.firstName, r?.lastName].filter(Boolean).join(" ") },
              { header: "ES_IS_ALIVE", render: (r, tt) => formatFamilyBoolean(r?.isAlive, tt) },
              { header: "ES_AADHAAR_NUMBER", render: (r, tt) => maskFamilyIdentifier(r?.aadhaarNumber, tt) },
              { header: "ES_DEATH_DATE", render: (r, tt) => (r?.isAlive === false ? formatFamilyDate(r?.deathDate, tt) : null) },
            ]}
          />

          <SubSection
            title="ES_FAMILY_INCOME_DETAILS"
            rows={incomes}
            columns={[
              { header: "ES_OCCUPATION", render: (i, tt) => (i?.sourceOfIncome ? tt(i.sourceOfIncome) : null) },
              { header: "ES_ANNUAL_INCOME", render: (i, tt) => formatFamilyCurrency(i?.annualIncome, tt) },
              {
                header: "ES_IDENTIFIER",
                render: (i) => (i?.identifierType && i?.identifierValue ? `${i.identifierType} (${i.identifierValue})` : null),
              },
              { header: "ES_HAS_PAN_CARD", render: (i, tt) => formatFamilyBoolean(i?.hasPanCard, tt) },
              { header: "ES_VERIFIED", render: (i, tt) => formatFamilyBoolean(i?.isVerified, tt) },
            ]}
          />

          <SubSection
            title="ES_FAMILY_VEHICLE_DETAILS"
            rows={vehicles}
            columns={[
              { header: "ES_VEHICLE_NUMBER", render: (v) => v?.vehicleNumber },
              { header: "ES_VEHICLE_TYPE", render: (v, tt) => (v?.vehicleType ? tt(v.vehicleType) : null) },
              { header: "ES_VEHICLE_CATEGORY", render: (v, tt) => (v?.category ? tt(v.category) : null) },
              { header: "ES_FUEL_TYPE", render: (v, tt) => (v?.fuelType ? tt(v.fuelType) : null) },
              { header: "ES_PURCHASE_DATE", render: (v, tt) => formatFamilyDate(v?.purchaseDate, tt) }
            ]}
          />

          <SubSection
            title="ES_FAMILY_PROPERTY_DETAILS"
            rows={properties}
            columns={[
              { header: "ES_PROPERTY_ID", render: (p) => p?.urbanPropertyDetail?.upyogPropertyId || p?.propertyId },
              { header: "ES_LOCALITY_TYPE", render: (p, tt) => (p?.localityType ? tt(p.localityType) : null) },
              { header: "ES_OWNERSHIP_TYPE", render: (p, tt) => (p?.ownershipType ? tt(p.ownershipType) : null) },
              {
                header: "CORE_COMMON_ADDRESS",
                render: (p) => {
                  if (p?.urbanPropertyDetail?.urbanAddress) return p.urbanPropertyDetail.urbanAddress;
                  const r = p?.ruralPropertyDetail;
                  const addr = [r?.propertyAddress, r?.villageName, r?.gramPanchayat, r?.wardNumber].filter(Boolean).join(", ");
                  return addr ? addr : null;
                },
              },
              { header: "ES_PROPERTY_TYPE", render: (p, tt) => (p?.ruralPropertyDetail?.propertyType ? tt(p.ruralPropertyDetail.propertyType) : null) },
              { header: "ES_PROPERTY_USAGE", render: (p, tt) => (p?.ruralPropertyDetail?.propertyUsage ? tt(p.ruralPropertyDetail.propertyUsage) : null) },
              { header: "ES_SURVEY_NUMBER", render: (p) => p?.ruralPropertyDetail?.surveyNumber },
              { header: "ES_PROPERTY_TAX_AMOUNT", render: (p, tt) => formatFamilyCurrency(p?.urbanPropertyDetail?.propertyTaxAmount, tt) },
              { header: "ES_DECLARATION_CONFIRMED", render: (p, tt) => formatFamilyBoolean(p?.declarationConfirmed, tt) },
            ]}
          />

          <SubSection
            title="ES_FAMILY_AGRICULTURE_DETAILS"
            rows={landDetails}
            columns={[
              { header: "ES_OWNS_AGRI_LAND", render: (l, tt) => formatFamilyBoolean(l?.ownsAgriculturalLand, tt) },
              { header: "ES_LOCATED_IN_STATE", render: (l, tt) => formatFamilyBoolean(l?.locatedInState, tt) },
              { header: "ES_DISTRICT", render: (l, tt) => (l?.district ? tt(l.district) : null) },
              { header: "ES_WARD_VILLAGE", render: (l, tt) => (l?.wardVillage ? tt(l.wardVillage) : null) },
              { header: "ES_LAND_AREA", render: (l, tt) => (l?.landValue ? `${l.landValue} ${l?.landUnit ? tt(l.landUnit) : ""}`.trim() : null) },
            ]}
          />

          <SubSection
            title="ES_FAMILY_BANK_DETAILS"
            rows={bankDetails}
            columns={[
              { header: "ES_BANK_NAME", render: (b) => b?.bankName },
              { header: "ES_BANK_BRANCH", render: (b) => b?.bankBranchName },
              { header: "ES_ACCOUNT_HOLDER_NAME", render: (b) => b?.accountHolderName },
              { header: "ES_ACCOUNT_NUMBER", render: (b) => b?.accountNo },
              { header: "ES_IFSC_CODE", render: (b) => b?.ifscCode },
            ]}
          />

          <SubSection
            title="ES_FAMILY_EDUCATION_DETAILS"
            rows={educationDetails}
            columns={[
              { header: "ES_EDUCATION_QUALIFICATION", render: (e, tt) => (e?.educationQualification ? tt(e.educationQualification) : null) },
              { header: "ES_PASSING_YEAR", render: (e) => e?.passingYear }
            ]}
          />

          <SubSection
            title="ES_FAMILY_POB_DETAILS"
            rows={pobDetails}
            columns={[
              { header: "ES_AREA_TYPE", render: (p, tt) => (p?.areaType ? tt(p.areaType) : null) },
              { header: "ES_CITY", render: (p) => p?.city },
              { header: "ES_DISTRICT", render: (p, tt) => (p?.district ? tt(p.district) : null) },
              { header: "ES_LOCALITY", render: (p) => p?.locality },
              { header: "ES_VILLAGE", render: (p, tt) => (p?.village ? tt(p.village) : null) }
            ]}
          />

          <div className="family-member-subsection">
            <h4 className="family-member-subsection-title">{t("ES_FAMILY_DOCUMENTS")}</h4>
            {docValues.length > 0 ? (
              <PropertyDocuments documents={[{ values: docValues }]} />
            ) : (
              <p className="family-member-empty-text">{t("CS_NA")}</p>
            )}
          </div>
        </div>
      )}
    </div>
  );
};

export default FamilyMemberCard;
