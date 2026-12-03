import React, { useState } from "react";
import { useTranslation } from "react-i18next";
import { CardSectionHeader } from "@nudmcdgnpm/digit-ui-react-components";
import PropertyDocuments from "../../../templates/ApplicationDetails/components/PropertyDocuments";

/**
 * Formats an epoch timestamp or date string into DD/MM/YYYY for presentation.
 *
 * @param {number|string} val - Timestamp epoch or formatted date string.
 * @param {Function} t - Localization function.
 * @returns {string} Formatted date string or NA label.
 */
export const formatFamilyDate = (val, t) => {
  if (val === null || val === undefined || val === "") return t("CS_NA");
  if (typeof val === "number") {
    const converted = Digit.DateUtils?.ConvertEpochToDate?.(val);
    return converted ? converted : t("CS_NA");
  }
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
  if (amount === null || amount === undefined || amount === "") return t("CS_NA");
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
        const hasValue = item.value !== null && item.value !== undefined && item.value !== "";
        const displayVal = hasValue ? item.value : t("CS_NA");
        const isMuted = displayVal === t("CS_NA");
        return (
          <div className="app-details-kv-cell" key={`${item.title}-${idx}`}>
            <p className="app-details-kv-label">{t(item.title)}</p>
            <div className={`app-details-kv-value ${isMuted ? "muted" : ""}`}>
              {displayVal}
            </div>
          </div>
        );
      })}
    </div>
  );
};

/**
 * Collapsible card displaying a single family member's complete profile,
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
  const additionalDetails = member?.additionalDetails || {};
  const memberName = member?.name ? member.name : t("CS_NA");
  const memberStatus =
    member?.active !== null && member?.active !== undefined
      ? member.active
        ? t("ACTIVE")
        : t("INACTIVE")
      : t("CS_NA");

  const profileItems = [
    { title: "CORE_COMMON_NAME", value: member?.name },
    { title: "CORE_COMMON_MOBILE_NUMBER", value: member?.mobileNumber },
    { title: "CORE_COMMON_PROFILE_EMAIL", value: citizen?.emailId },
    { title: "CORE_COMMON_GENDER", value: member?.gender ? t(member.gender) : t("CS_NA") },
    { title: "CORE_COMMON_PROFILE_DOB", value: formatFamilyDate(member?.dob, t) },
    {
      title: "RELATIONSHIP_WITH_HEAD",
      value: member?.relationshipWithHead ? t(member.relationshipWithHead) : t("CS_NA"),
    },
    { title: "CS_INBOX_STATUS_FILTER", value: memberStatus },
    { title: "CORE_COMMON_FATHER_NAME", value: citizen?.fatherName },
    { title: "CORE_COMMON_MOTHER_NAME", value: citizen?.motherName },
    { title: "CORE_COMMON_SPOUSENAME", value: citizen?.spouseName },
    { title: "PROFILE_CASTE", value: citizen?.caste },
    { title: "PROFILE_SPECIALLY_ABLED", value: formatFamilyBoolean(citizen?.isSpeciallyAbled, t) },
    ...(additionalDetails.disabilityType
      ? [
          { title: "PROFILE_DISABILITY_TYPE", value: t(additionalDetails.disabilityType) },
          { title: "PROFILE_DISABILITY_PERCENTAGE", value: additionalDetails.disabilityPercentage },
        ]
      : []),
  ];

    const incomes = Array.isArray(member?.income)
    ? member.income
    : member?.income
      ? [member.income]
      : [];

  const vehicles = Array.isArray(member?.vehicles) ? member.vehicles : [];
  const properties = Array.isArray(member?.properties) ? member.properties : [];

  const docValues = [];
  const addDocPreview = (label, fileStoreId, documentType, refId) => {
    if (!fileStoreId) return;
    docValues.push({
      title: refId ? `${label} (${refId})` : label,
      fileStoreId,
      documentType,
    });
  };

  if (Array.isArray(citizen?.documents)) {
    citizen.documents.forEach((doc) => {
      addDocPreview(
        doc?.documentType ? t(doc.documentType) : t("ES_DOCUMENT"),
        doc?.filestoreId,
        doc?.documentType
      );
    });
  }

  incomes.forEach((inc) => {
    if (inc?.salaryProofDocument?.filestoreId) {
      addDocPreview(
        inc.salaryProofDocument.documentType
          ? t(inc.salaryProofDocument.documentType)
          : t("ES_SALARY_PROOF"),
        inc.salaryProofDocument.filestoreId,
        inc.salaryProofDocument.documentType,
        inc?.identifierValue
      );
    }

    if (inc?.taxProofDocument?.filestoreId) {
      addDocPreview(
        inc.taxProofDocument.documentType
          ? t(inc.taxProofDocument.documentType)
          : t("ES_TAX_PROOF"),
        inc.taxProofDocument.filestoreId,
        inc.taxProofDocument.documentType,
        inc?.identifierValue
      );
    }
  });

  vehicles.forEach((v) => {
    if (v?.rcDocument?.filestoreId) {
      addDocPreview(
        v.rcDocument.documentType ? t(v.rcDocument.documentType) : t("ES_VEHICLE_RC"),
        v.rcDocument.filestoreId,
        v.rcDocument.documentType,
        v?.vehicleNumber
      );
    }
  });

  properties.forEach((p) => {
    if (p?.document?.filestoreId) {
      addDocPreview(
        p.document.documentType ? t(p.document.documentType) : t("ES_PROPERTY_DOCUMENT"),
        p.document.filestoreId,
        p.document.documentType,
        p?.urbanPropertyDetail?.upyogPropertyId
      );
    }
  });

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
          {member?.isHead ? (
            <span className="family-hof-badge">{t("HEAD_OF_FAMILY")}</span>
          ) : null}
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

          <div className="family-member-subsection">
            <h4 className="family-member-subsection-title">{t("ES_FAMILY_INCOME_DETAILS")}</h4>
            {incomes.length > 0 ? (
              <div className="app-details-table-wrapper">
                <table className="app-details-modern-table">
                  <thead>
                    <tr>
                      <th>{t("ES_OCCUPATION")}</th>
                      <th>{t("ES_ANNUAL_INCOME")}</th>
                      <th>{t("ES_IDENTIFIER")}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {incomes.map((inc, iIdx) => (
                      <tr key={inc?.id ? inc.id : iIdx}>
                        <td>{inc?.occupation ? t(inc.occupation) : t("CS_NA")}</td>
                        <td>{formatFamilyCurrency(inc?.annualIncome, t)}</td>
                        <td>
                          {inc?.identifierType && inc?.identifierValue
                            ? `${inc.identifierType} (${inc.identifierValue})`
                            : t("CS_NA")}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <p className="family-member-empty-text">{t("CS_NA")}</p>
            )}
          </div>

          <div className="family-member-subsection">
            <h4 className="family-member-subsection-title">{t("ES_FAMILY_VEHICLE_DETAILS")}</h4>
            {vehicles.length > 0 ? (
              <div className="app-details-table-wrapper">
                <table className="app-details-modern-table">
                  <thead>
                    <tr>
                      <th>{t("ES_VEHICLE_NUMBER")}</th>
                      <th>{t("ES_VEHICLE_TYPE")}</th>
                      <th>{t("ES_VEHICLE_CATEGORY")}</th>
                      <th>{t("ES_MAKER_MODEL")}</th>
                      <th>{t("ES_FUEL_TYPE")}</th>
                      <th>{t("ES_PURCHASE_DATE")}</th>
                      <th>{t("ES_VALIDATION_SOURCE")}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {vehicles.map((v, vIdx) => (
                      <tr key={v?.id ? v.id : vIdx}>
                        <td>{v?.vehicleNumber ? v.vehicleNumber : t("CS_NA")}</td>
                        <td>{v?.vehicleType ? t(v.vehicleType) : t("CS_NA")}</td>
                        <td>{v?.category ? t(v.category) : t("CS_NA")}</td>
                        <td>{v?.makerModel ? v.makerModel : t("CS_NA")}</td>
                        <td>{v?.fuelType ? t(v.fuelType) : t("CS_NA")}</td>
                        <td>{formatFamilyDate(v?.purchaseDate, t)}</td>
                        <td>{v?.validationSource ? t(v.validationSource) : t("CS_NA")}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <p className="family-member-empty-text">{t("CS_NA")}</p>
            )}
          </div>

          <div className="family-member-subsection">
            <h4 className="family-member-subsection-title">{t("ES_FAMILY_PROPERTY_DETAILS")}</h4>
            {properties.length > 0 ? (
              <div className="app-details-table-wrapper">
                <table className="app-details-modern-table">
                  <thead>
                    <tr>
                      <th>{t("ES_PROPERTY_ID")}</th>
                      <th>{t("ES_LOCALITY_TYPE")}</th>
                      <th>{t("ES_OWNERSHIP_TYPE")}</th>
                      <th>{t("CORE_COMMON_ADDRESS")}</th>
                      <th>{t("ES_PROPERTY_TAX_AMOUNT")}</th>
                      <th>{t("ES_DECLARATION_CONFIRMED")}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {properties.map((p, pIdx) => {
                      const urban = p?.urbanPropertyDetail;
                      return (
                        <tr key={p?.id ? p.id : pIdx}>
                          <td>{urban?.upyogPropertyId ? urban.upyogPropertyId : t("CS_NA")}</td>
                          <td>{p?.localityType ? t(p.localityType) : t("CS_NA")}</td>
                          <td>{p?.ownershipType ? t(p.ownershipType) : t("CS_NA")}</td>
                          <td>{urban?.urbanAddress ? urban.urbanAddress : t("CS_NA")}</td>
                          <td>{formatFamilyCurrency(urban?.propertyTaxAmount, t)}</td>
                          <td>{formatFamilyBoolean(p?.declarationConfirmed, t)}</td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            ) : (
              <p className="family-member-empty-text">{t("CS_NA")}</p>
            )}
          </div>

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
