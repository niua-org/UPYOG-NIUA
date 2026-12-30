/**
 * Capitalizes the first character of a string.
 *
 * @param {string} [text=""] - Input string.
 * @returns {string} Capitalized string.
 */
const capitalize = (text = "") => text.charAt(0).toUpperCase() + text.slice(1);

/**
 * Formats the ULB tenant display name with its translated, title-cased ULB grade.
 *
 * @param {Object} tenantInfo - Tenant metadata object from MDMS/common store.
 * @param {Function} t - `i18next` translation function.
 * @returns {string} Formatted tenant header name.
 */
const getTenantName = (tenantInfo, t) => {
  const ulbName = tenantInfo?.i18nKey ? t(tenantInfo.i18nKey) : "";
  const ulbGrade = tenantInfo?.city?.ulbGrade;

  if (!ulbGrade) return ulbName;

  const translatedGrade = t(`ULBGRADE_${ulbGrade.toUpperCase().replace(/ |\./g, "_")}`);
  const formattedGrade = translatedGrade.toLowerCase().split(" ").map(capitalize).join(" ");
  return `${ulbName} ${formattedGrade}`.trim();
};

/**
 * Resolves and translates a printable field value, falling back to `CS_NA` when empty.
 *
 * @param {*} value - Primitive or `{ i18nKey, code, value, name }` descriptor object.
 * @param {Function} t - `i18next` translation function.
 * @returns {string} Translated display string.
 */
const getValue = (value, t) => {
  if (value === null || value === undefined || value === "") return t("CS_NA");

  if (typeof value === "object") {
    const translatedValue = value.i18nKey || value.code || value.value || value.name;
    return translatedValue ? t(translatedValue) : t("CS_NA");
  }

  return t(String(value));
};

/**
 * Shapes an NDC (No Dues Certificate) application into the common acknowledgement-PDF format.
 * Supports the NDC update/create payload, Redux form data, and the persisted Applications response.
 *
 * @param {Object} [application={}] - NDC application payload or search response object.
 * @param {Object} tenantInfo - Tenant metadata for PDF header branding and contact details.
 * @param {Function} t - `i18next` translation function.
 * @returns {Promise<Object>} Structured PDF acknowledgement payload for `pdfmake`.
 */
const getNdcAcknowledgementData = async (application = {}, tenantInfo, t) => {
  const appData = application?.Applications?.[0] || application || {};

  const applicant = appData?.owners?.find((o) => o?.isPrimaryOwner) || appData?.owners?.[0] || {};

  const ptObj = (appData?.NdcDetails || []).find((item) => item?.businessService === "PT");
  const wsObjs = (appData?.NdcDetails || []).filter((item) => item?.businessService === "WS");
  const swObjs = (appData?.NdcDetails || []).filter((item) => item?.businessService === "SW");
  const tlObjs = (appData?.NdcDetails || []).filter((item) => item?.businessService === "TL");

  const propertyId = ptObj?.consumerCode || "";

  const propertyAddress = ptObj?.additionalDetails?.propertyAddress || "";

  const propertyType = ptObj?.additionalDetails?.propertyType || "";

  const ndcReason = appData?.reason || "";

  const remarks = ptObj?.additionalDetails?.remarks || "";

  const waterConnectionNos = wsObjs.map((w) => w?.consumerCode).filter(Boolean).join(", ");

  const sewerageConnectionNos = swObjs.map((s) => s?.consumerCode).filter(Boolean).join(", ");

  const tradeLicenseNos = tlObjs.map((tl) => tl?.consumerCode).filter(Boolean).join(", ");

  const applicationNo = appData?.applicationNo || "";

  const applicationDate = appData?.auditDetails?.createdTime
    ? (Digit.DateUtils?.ConvertTimestampToDate?.(appData.auditDetails.createdTime, "dd/MM/yyyy") ||
       new Date(appData.auditDetails.createdTime).toLocaleDateString("en-GB"))
    : "";

  return {
    t,
    tenantId: tenantInfo?.code || appData?.tenantId || application?.tenantId,
    name: getTenantName(tenantInfo, t),
    email: getValue(tenantInfo?.emailId, t),
    applicationNumber: getValue(applicationNo, t),
    phoneNumber: getValue(tenantInfo?.contactNumber, t),
    heading: t("NDC_ACKNOWLEDGEMENT"),
    details: [
      {
        title: t("ES_APPLICANT_DETAILS"),
        values: [
          { title: t("NDC_APPLICANT_NAME"), value: getValue(applicant?.name || applicant?.applicantName || applicant?.firstName, t) },
          { title: t("NDC_MOBILE_NUMBER"), value: getValue(applicant?.mobileNumber, t) },
          { title: t("NDC_EMAIL_ID"), value: getValue(applicant?.emailId || applicant?.email, t) },
          { title: t("NDC_GENDER"), value: getValue(applicant?.gender, t) },
        ],
      },
      {
        title: t("NDC_PROPERTY_LOCATION_DETAILS"),
        values: [
          { title: t("NDC_PROPERTY_ID"), value: getValue(propertyId, t) },
          { title: t("NDC_PROPERTY_TYPE"), value: getValue(propertyType, t) },
          { title: t("NDC_PROPERTY_ADDRESS"), value: getValue(propertyAddress, t) },
        ],
      },
      {
        title: t("NDC_APPLICATION_DETAILS"),
        values: [
          { title: t("NDC_REASON"), value: getValue(ndcReason, t) },
          { title: t("NDC_WATER_CONNECTION_NO"), value: getValue(waterConnectionNos, t) },
          { title: t("NDC_SEWERAGE_CONNECTION_NO"), value: getValue(sewerageConnectionNos, t) },
          { title: t("NDC_TRADE_LICENSE_NO"), value: getValue(tradeLicenseNos, t) },
          { title: t("NDC_REMARKS"), value: getValue(remarks, t) },
          { title: t("CS_APPLICATION_DETAILS_APPLICATION_DATE"), value: getValue(applicationDate, t) },
          { title: t("CS_APPLICATION_DETAILS_APPLICATION_STATUS"), value: getValue(appData?.applicationStatus, t) },
        ],
      },
    ],
  };
};

export default getNdcAcknowledgementData;
