const hasValue = (value) => value !== undefined && value !== null && value !== "";

const getMemberName = (member) =>
  member?.name || member?.citizenDetails?.name || member?.profileDetails?.name || "";

const getMemberRelationship = (member) =>
  member?.relationshipWithHead ||
  member?.relationshipWithHof?.code ||
  member?.relationshipWithHof?.name ||
  "";

const getTranslatedValue = (value, t) => {
  const translationKey = value?.i18nKey || value?.code || value?.name || value;
  return hasValue(translationKey) ? t(translationKey) : "";
};

const formatDateOfBirth = (value) => {
  if (!hasValue(value)) return "";

  const dateValue = String(value);
  const dateOnly = dateValue.match(/^(\d{4})-(\d{2})-(\d{2})/);
  if (dateOnly) return `${dateOnly[3]}/${dateOnly[2]}/${dateOnly[1]}`;

  const timestamp = Number(value);
  if (Number.isFinite(timestamp)) {
    return Digit.DateUtils.ConvertTimestampToDate(timestamp, "dd/MM/yyyy");
  }

  return dateValue;
};

// Reuse the same date logic for vehicle purchase date
const formatDate = formatDateOfBirth;

const formatAmount = (value) => {
  if (!hasValue(value)) return "";
  const amount = Number(value);
  if (Number.isFinite(amount)) return `Rs. ${amount.toLocaleString("en-IN")}`;
  return String(value);
};

const formatYesNo = (value, t) => {
  if (value === true) return t("CORE_COMMON_YES", { defaultValue: "Yes" });
  if (value === false) return t("CORE_COMMON_NO", { defaultValue: "No" });
  return "";
};

const getProfileValues = (member, t) => {
  const profile = member?.profileDetails || {};
  const citizen = member?.citizenDetails || {};

  return [
    { title: t("CORE_COMMON_PROFILE_GENDER"), value: getTranslatedValue(profile.gender || citizen.gender, t) },
    {
      title: t("CORE_COMMON_PROFILE_DOB"),
      value: formatDateOfBirth(profile.dob || citizen.dob || member?.dob),
    },
    {
      title: t("CORE_COMMON_PROFILE_MOBILE_NUMBER"),
      value: profile.mobileNumber || member?.mobileNumber || citizen.mobileNumber,
    },
    { title: t("CORE_COMMON_PROFILE_EMAIL"), value: profile.emailId || member?.emailId || citizen.emailId },
    { title: t("CORE_COMMON_FATHER_NAME"), value: profile.fatherName || citizen.fatherName },
  ].filter((item) => hasValue(item.value));
};

// Income rows for one member. Handles multiple incomes with Income 1, Income 2 prefix.
const getIncomeRows = (incomes, t) => {
  const rows = [];
  (Array.isArray(incomes) ? incomes : []).forEach((income, index) => {
    const prefix =
      incomes.length > 1
        ? `${t("CORE_COMMON_INCOME", { defaultValue: "Income" })} ${index + 1} - `
        : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_SOURCE_OF_INCOME", { defaultValue: "Source of Income" })}`, getTranslatedValue(income?.sourceOfIncome, t)],
      [`${prefix}${t("CORE_COMMON_ANNUAL_INCOME", { defaultValue: "Annual Income" })}`, formatAmount(income?.annualIncome)],
      [`${prefix}${t("CORE_COMMON_IDENTIFIER_TYPE", { defaultValue: "Identifier Type" })}`, getTranslatedValue(income?.identifierType, t)],
      [
        `${prefix}${
          income?.identifierType === "PAN"
            ? t("CORE_COMMON_PAN_NUMBER", { defaultValue: "PAN Number" })
            : t("CORE_COMMON_IDENTIFIER_VALUE", { defaultValue: "Identifier Number" })
        }`,
        income?.identifierValue,
      ],
      [`${prefix}${t("CORE_COMMON_PAN_CARD", { defaultValue: "PAN Card Available" })}`, formatYesNo(income?.hasPanCard, t)],
      [`${prefix}${t("CORE_COMMON_VERIFIED", { defaultValue: "Verified" })}`, formatYesNo(income?.isVerified, t)],
      [`${prefix}${t("CORE_COMMON_VERIFICATION_SOURCE", { defaultValue: "Verification Source" })}`, getTranslatedValue(income?.verificationSource, t)]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

// Vehicle rows for one member. Handles multiple vehicles with Vehicle 1, Vehicle 2 prefix.
const getVehicleRows = (vehicles, t) => {
  const rows = [];
  (Array.isArray(vehicles) ? vehicles : []).forEach((vehicle, index) => {
    const prefix =
      vehicles.length > 1
        ? `${t("CORE_COMMON_VEHICLE", { defaultValue: "Vehicle" })} ${index + 1} - `
        : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_VEHICLE_NUMBER", { defaultValue: "Vehicle Number" })}`, vehicle?.vehicleNumber],
      [`${prefix}${t("CORE_COMMON_VEHICLE_TYPE", { defaultValue: "Vehicle Type" })}`, getTranslatedValue(vehicle?.vehicleType, t)],
      [`${prefix}${t("CORE_COMMON_FUEL_TYPE", { defaultValue: "Fuel Type" })}`, getTranslatedValue(vehicle?.fuelType, t)],
      [`${prefix}${t("CORE_COMMON_VEHICLE_CATEGORY", { defaultValue: "Category" })}`, getTranslatedValue(vehicle?.category, t)],
      [`${prefix}${t("CORE_COMMON_MAKER_MODEL", { defaultValue: "Maker / Model" })}`, vehicle?.makerModel],
      [`${prefix}${t("CORE_COMMON_PURCHASE_DATE", { defaultValue: "Purchase Date" })}`, formatDate(vehicle?.purchaseDate)],
      [`${prefix}${t("CORE_COMMON_VALIDATION_SOURCE", { defaultValue: "Validation Source" })}`, getTranslatedValue(vehicle?.validationSource, t)],
      [`${prefix}${t("CORE_COMMON_VERIFIED", { defaultValue: "Verified" })}`, formatYesNo(vehicle?.isVerified, t)]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

/**
 * Generates PPP family acknowledgement data for the PDF.
 * @param {Object} acknowledgement - Family ID, application date, and family member details.
 * @param {Object} tenantInfo - Tenant details used in the acknowledgement header.
 * @param {Function} t - Translation function for localized labels and values.
 * @returns {Object} PDF acknowledgement data containing family and member detail tables.
 */
const getPPPAcknowledgementData = (acknowledgement, tenantInfo, t) => {
  const members = Array.isArray(acknowledgement?.members)
    ? acknowledgement.members
    : Array.isArray(acknowledgement?.family?.members)
      ? acknowledgement.family.members
      : [];
  const applicationDate = acknowledgement?.applicationDate || acknowledgement?.createdTime || Date.now();
  const fieldLabel = t("CORE_COMMON_FIELDS", { defaultValue: "Fields" });
  const valueLabel = t("CORE_COMMON_DETAILS", { defaultValue: "Details" });
  const nameLabel = t("CORE_COMMON_PROFILE_NAME");
  const relationshipLabel = t("PROFILE_RELATIONSHIP_WITH_HOF");
  const asTable = (title, headers, rows, keepTogether = false) => ({
    title,
    isPppAcknowledgement: true,
    isTable: true,
    headers,
    widths: ["*", "*"],
    hideSectionNumber: true,
    keepTogether,
    tableRows: rows,
    values: rows.map(([field, value]) => ({ title: field, value })),
  });
  const details = [
    asTable(t("PROFILE_FAMILY_DETAILS"), [fieldLabel, valueLabel], [
      [t("CORE_COMMON_FAMILY_ID"), acknowledgement?.familyId],
      [
        t("PROFILE_APPLICATION_DATE"),
        Digit.DateUtils.ConvertTimestampToDate(applicationDate, "dd/MM/yyyy"),
      ],
    ].filter((row) => hasValue(row[1]))),
  ];

  if (members.length) {
    members.forEach((member, index) => {
      const memberTitle = `${t("PROFILE_FAMILY_MEMBER")} ${index + 1}`;

      // 1. Member profile table (existing)
      details.push(
        asTable(
          memberTitle,
          [fieldLabel, valueLabel],
          [
            [nameLabel, getMemberName(member) || t("CS_NA")],
            [relationshipLabel, getTranslatedValue(getMemberRelationship(member), t)],
            ...getProfileValues(member, t).map(({ title, value }) => [title, value]),
          ],
          true
        )
      );

      // 2. Income details table for this member
      const incomeRows = getIncomeRows(member?.incomes, t);
      if (incomeRows.length) {
        details.push(
          asTable(
            `${memberTitle} - ${t("CORE_COMMON_INCOME_DETAILS", { defaultValue: "Income Details" })}`,
            [fieldLabel, valueLabel],
            incomeRows,
            true
          )
        );
      }

      // 3. Vehicle details table for this member
      const vehicleRows = getVehicleRows(member?.vehicles, t);
      if (vehicleRows.length) {
        details.push(
          asTable(
            `${memberTitle} - ${t("CORE_COMMON_VEHICLE_DETAILS", { defaultValue: "Vehicle Details" })}`,
            [fieldLabel, valueLabel],
            vehicleRows,
            true
          )
        );
      }
    });
  } else {
    details.push(
      asTable(
        `${t("PROFILE_FAMILY_MEMBER")} 1`,
        [fieldLabel, valueLabel],
        [[t("CS_NA"), ""]],
        true
      )
    );
  }

  return {
    t,
    tenantId: tenantInfo?.code || acknowledgement?.tenantId,
    name: tenantInfo?.i18nKey ? t(tenantInfo.i18nKey) : tenantInfo?.code,
    email: tenantInfo?.emailId,
    phoneNumber: tenantInfo?.contactNumber,
    heading: t("PROFILE_PPP_ACKNOWLEDGEMENT_HEADING"),
    isTOCRequired: false,
    details,
  };
};

export default getPPPAcknowledgementData;