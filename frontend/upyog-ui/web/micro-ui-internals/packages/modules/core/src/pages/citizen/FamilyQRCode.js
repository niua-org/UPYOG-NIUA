import React from "react";
import { Card, Row, CardHeader, StatusTable, Loader } from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";

/**
 * Safely parses various date formats (epoch, ISO string, DD-MM-YYYY, DD/MM/YYYY) into a Date object.
 * @param {string|number|Date} val - Raw date value.
 * @returns {Date|null} Parsed Date object or null if invalid.
 */
const parseDateSafe = (val) => {
  if (!val) return null;
  if (typeof val === "string") {
    const ddmmyyyy = val.match(/^(\d{2})[-/](\d{2})[-/](\d{4})$/);
    if (ddmmyyyy) {
      const parsed = new Date(`${ddmmyyyy[3]}-${ddmmyyyy[2]}-${ddmmyyyy[1]}`);
      if (!isNaN(parsed.getTime())) return parsed;
    }
  }
  const dateObj = new Date(val);
  return isNaN(dateObj.getTime()) ? null : dateObj;
};

/**
 * Formats a date epoch or string into DD/MM/YYYY format.
 * @param {string|number|Date} dateEpoch - Date epoch or date string.
 * @returns {string} Formatted date string in DD/MM/YYYY format, or "NA" if invalid.
 */
const formatEpochToDate = (dateEpoch) => {
  const dateFromApi = parseDateSafe(dateEpoch);
  if (!dateFromApi) return "NA";
  const month = String(dateFromApi.getMonth() + 1).padStart(2, "0");
  const day = String(dateFromApi.getDate()).padStart(2, "0");
  const year = dateFromApi.getFullYear();
  return `${day}/${month}/${year}`;
};

/**
 * Calculates current age in completed years from date of birth.
 * Returns "NA" for invalid, unparseable, or future dates.
 * @param {string|number|Date} dob - Date of birth value.
 * @returns {string} Age as string, or "NA" if invalid or in future.
 */
const calculateAgeFromDob = (dob) => {
  const birthDate = parseDateSafe(dob);
  if (!birthDate) return "NA";
  const ageDiff = Date.now() - birthDate.getTime();
  if (ageDiff < 0) return "NA";
  const ageDate = new Date(ageDiff);
  return String(ageDate.getUTCFullYear() - 1970);
};

/**
 * Masks an Aadhaar number to display only the last 4 digits (e.g., XXXX-XXXX-1234).
 * @param {string|number} aadhaar - Raw Aadhaar number.
 * @returns {string} Masked Aadhaar string or "NA" if missing.
 */
const maskAadhaar = (aadhaar) => {
  if (!aadhaar) return "NA";
  const str = String(aadhaar);
  return str.length >= 4 ? `XXXX-XXXX-${str.slice(-4)}` : str;
};

/**
 * Masks a mobile number to display only the last 4 digits (e.g., XXXXXX1234).
 * @param {string|number} mobile - Raw mobile number.
 * @returns {string} Masked mobile number string or "NA" if missing.
 */
const maskMobile = (mobile) => {
  if (!mobile) return "NA";
  const str = String(mobile);
  return str.length >= 4 ? `XXXXXX${str.slice(-4)}` : str;
};

/**
 * Resolves a parent/relation full name from `member.relationDetails` without appending "NA" for missing surnames.
 * Falls back to `citizenDetails` or top-level member fields when `relationDetails` is absent.
 * @param {Object} member - Family member object from family _search response.
 * @param {"FATHER"|"MOTHER"} relationType - Relation type to resolve.
 * @returns {string} Full name or "NA" if unavailable.
 */
const getRelationFullName = (member, relationType) => {
  const relation = member?.relationDetails?.find(
    (r) => String(r?.relationType || "").toUpperCase() === relationType
  );
  if (relation) {
    const fullName = [relation.firstName, relation.lastName]
      .filter((part) => typeof part === "string" && part.trim() !== "")
      .join(" ");
    if (fullName) return fullName;
  }
  const fallbackKey = relationType === "FATHER" ? "fatherName" : "motherName";
  return member?.citizenDetails?.[fallbackKey] || member?.[fallbackKey] || "NA";
};

/**
 * Computes total declared annual income for a member from `incomes[]` array or legacy scalar fields.
 * @param {Object} member - Family member object.
 * @returns {number|null} Total numeric annual income or null if no income entries exist.
 */
const getMemberIncomeTotal = (member) => {
  if (Array.isArray(member?.incomes) && member.incomes.length > 0) {
    let sum = 0;
    let found = false;
    member.incomes.forEach((entry) => {
      if (entry?.annualIncome != null && !isNaN(Number(entry.annualIncome))) {
        sum += Number(entry.annualIncome);
        found = true;
      }
    });
    if (found) return sum;
  }
  const legacyIncome =
    member?.income?.annualIncome ?? member?.memberIncome ?? member?.additionalDetails?.memberIncome;
  return legacyIncome != null && !isNaN(Number(legacyIncome)) ? Number(legacyIncome) : null;
};

/**
 * Formats the residence address from `family.addressDetails[0]` or legacy address sources.
 * @param {Object} family - Family object from family _search response.
 * @param {Object} resolvedAddr - Fallback address from head member citizenDetails.
 * @returns {string} Formatted address string or "NA".
 */
const formatFamilyAddress = (family, resolvedAddr) => {
  const primaryAddr = family?.addressDetails?.[0];
  if (primaryAddr) {
    const parts = [
      primaryAddr.houseNo,
      primaryAddr.addressLine1,
      primaryAddr.addressLine2,
      primaryAddr.streetName,
      primaryAddr.landmark,
      primaryAddr.city,
    ].filter((part) => typeof part === "string" && part.trim() !== "");
    if (parts.length > 0) {
      const base = parts.join(", ");
      return primaryAddr.pincode ? `${base} - ${primaryAddr.pincode}` : base;
    }
  }
  return (
    resolvedAddr?.address ||
    resolvedAddr?.addressLine1 ||
    family?.additionalDetails?.address ||
    (family?.familyAddressPropertyId ? `Property ID: ${family.familyAddressPropertyId}` : "NA")
  );
};

/**
 * Public QR Code verification component for Family Certificate.
 * Reads query parameters `tenantId` and `familyId` from the URL, fetches family details,
 * and renders a summary table along with active member details.
 * Expected Query Params:
 *   - tenantId: ULB / state tenant identifier (e.g., "pg" or "pg.citya")
 *   - familyId: Unique family identifier (e.g., "FAM-2026-000064")
 * @returns {JSX.Element} Rendered family verification view.
 */
const FamilyQRCode = () => {
  const { t } = useTranslation();
  const params = new URLSearchParams(window.location.search);
  const tenantId = params.get("tenantId");
  const familyId = params.get("familyId");

  const stateCode = Digit.ULBService.getStateId() || tenantId?.split(".")[0];
  const language = Digit.StoreData.getCurrentLanguage();
  const { isLoading: storeLoading } = Digit.Services.useStore({
    stateCode,
    moduleCode: "PROFILE",
    language,
  });

  const { data: familyData, isLoading: familyLoading } = Digit.Hooks.useFamilyQrCode({
    tenantId,
    familyId,
  });

  const family = familyData?.Families?.[0];

  const headMember = family?.members?.find(
    (m) =>
      m.isHead ||
      m.userUuid === family?.headUserUuid ||
      m.relationshipWithHead === "HEAD" ||
      m.relationshipWithHead === "HOF"
  );
  const resolvedAddr = headMember?.citizenDetails?.addresses?.[0] || {};
  const primaryAddr = family?.addressDetails?.[0] || {};
  const resolvedTenantId = family?.tenantId || tenantId;
  const district = resolvedTenantId
    ? resolvedTenantId.includes(".")
      ? resolvedTenantId.split(".")[1] || resolvedTenantId
      : resolvedTenantId
    : "NA";
  const city = primaryAddr?.city || resolvedAddr?.city || family?.additionalDetails?.city || "NA";
  const ward =
    primaryAddr?.locality ||
    primaryAddr?.ward ||
    resolvedAddr?.locality ||
    resolvedAddr?.ward ||
    family?.additionalDetails?.ward ||
    family?.additionalDetails?.locality ||
    "NA";
  const address = formatFamilyAddress(family, resolvedAddr);

  const members = (family?.members || []).filter((m) => m.active !== false && m.status !== "EXITED");
  let totalIncome = 0;
  let hasIncome = false;
  members.forEach((m) => {
    const inc = getMemberIncomeTotal(m);
    if (inc != null) {
      totalIncome += inc;
      hasIncome = true;
    }
  });
  const familyIncome = hasIncome ? String(totalIncome) : "NA";

  return (
    <React.Fragment>
      <div className="core-assets-qrcode-fullwidth">
        <Card>
          <CardHeader>{t("CORE_FAMILY_IDENTIFICATION_SUMMARY", "Family Identification Summary")}</CardHeader>
          {familyLoading || storeLoading ? (
            <Loader />
          ) : family ? (
            <React.Fragment>
              <StatusTable>
                <Row label={t("CORE_COMMON_FAMILY_ID")} text={family.familyId || "NA"} />
                <Row label={t("STATUS", "Status")} text={family.status || "NA"} />
                <Row label={t("ISSUE_DATE")} text={formatEpochToDate(family.auditDetails?.createdTime)} />
                <Row label={t("HEAD_OF_FAMILY")} text={family.headName || "NA"} />
                <Row label={t("CORE_COMMON_DISTRICT")} text={district} />
                <Row label={t("CORE_COMMON_BLOCK_CITY")} text={city} />
                <Row label={t("CORE_COMMON_VILLAGE_WARD")} text={ward} />
                <Row label={t("CORE_COMMON_ADDRESS")} text={address} />
                <Row label={t("FAMILY_INCOME")} text={familyIncome} />
              </StatusTable>

              <div className="core-family-qrcode-members-section">
                <h3 className="core-family-qrcode-members-title">
                  {t("CORE_COMMON_FAMILY_MEMBER")}
                </h3>
                <table className="core-family-qrcode-table">
                  <thead>
                    <tr>
                      {[
                        "CORE_COMMON_NAME",
                        "CORE_COMMON_FATHER_NAME",
                        "CORE_COMMON_MOTHER_NAME",
                        "CORE_COMMON_DOB",
                        "RELATION_WITH_HOF",
                        "CORE_COMMON_AGE",
                        "CORE_COMMON_MOBILE_NUMBER",
                        "CORE_COMMON_AADHAAR_NUMBER",
                        "CORE_COMMON_MEMBER_INCOME",
                        "CORE_COMMON_OCCUPATION",
                        "CORE_COMMON_CASTE",
                        "CORE_COMMON_IS_DIVYANG",
                      ].map((header) => (
                        <th key={header}>
                          {t(header)}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {members.map((member, index) => {
                      const citizen = member.citizenDetails;
                      const name = member.name || citizen?.name || "NA";
                      const fatherName = getRelationFullName(member, "FATHER");
                      const motherName = getRelationFullName(member, "MOTHER");
                      const dob = formatEpochToDate(citizen?.dob || member.dob);
                      const age = calculateAgeFromDob(citizen?.dob || member.dob);
                      const mobile = maskMobile(member.mobileNumber || citizen?.mobileNumber);
                      const aadhaar = maskAadhaar(citizen?.aadhaarNumber || member.aadhaarNumber);
                      const memberTotalIncome = getMemberIncomeTotal(member);
                      const income = memberTotalIncome != null ? String(memberTotalIncome) : "NA";
                      const occupationSources = Array.isArray(member.incomes)
                        ? [...new Set(member.incomes.map((i) => i?.sourceOfIncome).filter(Boolean))]
                        : [];
                      const legacyOccupation = member.income?.occupation || member.occupation;
                      const occupation =
                        occupationSources.length > 0
                          ? occupationSources.map((src) => t(src)).join(", ")
                          : legacyOccupation
                            ? t(legacyOccupation)
                            : "NA";
                      const relationship = member.relationshipWithHead
                        ? t(member.relationshipWithHead)
                        : "NA";
                      const caste = citizen?.caste || member.caste || family?.category || "NA";
                      const isDivyang =
                        typeof member.isDivyang === "boolean"
                          ? member.isDivyang
                            ? "YES"
                            : "NO"
                          : typeof citizen?.isSpeciallyAbled === "boolean"
                            ? citizen.isSpeciallyAbled
                              ? "YES"
                              : "NO"
                            : member.isDivyang || "NO";

                      return (
                        <tr key={member.id || index}>
                          <td>{name}</td>
                          <td>{fatherName}</td>
                          <td>{motherName}</td>
                          <td className="core-family-qrcode-nowrap">{dob}</td>
                          <td>{relationship}</td>
                          <td>{age}</td>
                          <td>{mobile}</td>
                          <td className="core-family-qrcode-nowrap">{aadhaar}</td>
                          <td>{income}</td>
                          <td>{occupation}</td>
                          <td>{caste}</td>
                          <td>{isDivyang}</td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            </React.Fragment>
          ) : (
            <p>{t("NO_FAMILY_DETAILS_FOUND")}</p>
          )}
        </Card>
      </div>
    </React.Fragment>
  );
};

export default FamilyQRCode;

