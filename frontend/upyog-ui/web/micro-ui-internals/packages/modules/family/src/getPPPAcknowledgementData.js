/**
 * Checks that a value is present (not undefined, null or an empty string).
 * @param {*} value
 * @returns {boolean}
 */
const hasValue = (value) => value !== undefined && value !== null && value !== "";

/**
 * Resolves a family member's display name from the available detail objects.
 * @param {Object} member - Family member object.
 * @returns {string} Member name, or empty string when not available.
 */
const getMemberName = (member) =>
  member?.name || member?.citizenDetails?.name || member?.profileDetails?.name || "";

/**
 * Resolves a member's relationship code with the head of family.
 * @param {Object} member - Family member object.
 * @returns {string} Relationship code/name, or empty string when not available.
 */
const getMemberRelationship = (member) =>
  member?.relationshipWithHead ||
  member?.relationshipWithHof?.code ||
  member?.relationshipWithHof?.name ||
  "";

/**
 * Translates a value that can be a string or an MDMS-style object ({ i18nKey, code, name }).
 * @param {string|Object} value - Raw value or option object.
 * @param {Function} t - Translation function.
 * @returns {string} Translated text, or empty string when the value is empty.
 */
const getTranslatedValue = (value, t) => {
  const translationKey = value?.i18nKey || value?.code || value?.name || value;
  return hasValue(translationKey) ? t(translationKey) : "";
};

const formatDate = (value) => {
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

const formatDateOfBirth = formatDate;

const formatAmount = (value) => {
  if (!hasValue(value)) return "";
  const amount = Number(value);
  if (Number.isFinite(amount)) return `Rs. ${amount.toLocaleString("en-IN")}`;
  return String(value);
};

const formatYesNo = (value, t) => {
  if (value === true) return t("CORE_COMMON_YES");
  if (value === false) return t("CORE_COMMON_NO");
  return "";
};

/**
 * Builds the family-level rows (ID, application number/date, head, category, status, etc.).
 * @param {Object} acknowledgement - Family acknowledgement data.
 * @param {Function} t - Translation function.
 * @returns {Array<[string, *]>} [label, value] rows; rows without a value are omitted.
 */
const getFamilyRows = (acknowledgement, t) => {
  return [
    [t("CORE_COMMON_FAMILY_ID"), acknowledgement?.familyId],
    [t("PROFILE_APPLICATION_NUMBER"), acknowledgement?.applicationNo],
    [
      t("PROFILE_APPLICATION_DATE"),
      formatDate(acknowledgement?.applicationDate || acknowledgement?.createdTime),
    ],
    [t("CORE_COMMON_HEAD_NAME"), acknowledgement?.headName],
    [t("CORE_COMMON_CATEGORY"), getTranslatedValue(acknowledgement?.category, t)],
    [t("CORE_COMMON_OCCUPATION"), getTranslatedValue(acknowledgement?.occupation, t)],
    [t("CORE_COMMON_FAMILY_SOURCE"), getTranslatedValue(acknowledgement?.familySource, t)],
    [t("CORE_COMMON_FAMILY_TYPE"), getTranslatedValue(acknowledgement?.familyType, t)],
    [t("CORE_COMMON_APPLICATION_STATUS"), getTranslatedValue(acknowledgement?.applicationStatus, t)],
    [t("CORE_COMMON_STATUS"), getTranslatedValue(acknowledgement?.status, t)],
    [t("CORE_COMMON_FAMILY_CERTIFICATE_ID"), acknowledgement?.familyCertificateId],
  ].filter((row) => hasValue(row[1]));
};

/**
 * Builds the rows for one family address (full address, ownership, electricity details).
 * @param {Object} address - Address detail object.
 * @param {Function} t - Translation function.
 * @returns {Array<[string, *]>} [label, value] rows; empty array when no address is given.
 */
const getAddressRows = (address, t) => {
  if (!address) return [];
  const fullAddress = [
    address?.houseNo,
    address?.addressLine1,
    address?.addressLine2,
    address?.streetName,
    getTranslatedValue(address?.locality, t),
    getTranslatedValue(address?.city, t),
    address?.pincode,
  ]
    .filter((part) => hasValue(part))
    .join(", ");

  return [
    [t("CORE_COMMON_ADDRESS_TYPE"), getTranslatedValue(address?.addressType, t)],
    [t("CORE_COMMON_ADDRESS"), fullAddress],
    [t("CORE_COMMON_HOUSE_NUMBER"), address?.houseNo],
    [t("CORE_COMMON_STREET_NAME"), address?.streetName],
    [t("CORE_COMMON_LANDMARK"), address?.landmark],
    [t("CORE_COMMON_CITY"), getTranslatedValue(address?.city, t)],
    [t("CORE_COMMON_LOCALITY"), getTranslatedValue(address?.locality, t)],
    [t("CORE_COMMON_PINCODE"), address?.pincode],
    [t("CORE_COMMON_OWNS_RESIDENCE_PROPERTY"), formatYesNo(address?.ownsResidenceProperty, t)],
    [t("CORE_COMMON_PROPERTY_OWNERSHIP"), getTranslatedValue(address?.propertyOwnership, t)],
    [t("CORE_COMMON_ELECTRICITY_CONSUMER_NUMBER"), address?.electricityConsumerNo],
    [t("CORE_COMMON_ELECTRICITY_PROVIDER"), address?.electricityProvider],
  ].filter((row) => hasValue(row[1]));
};


/**
 * Builds the profile fields of a member (gender, DOB, contact, marital status, voter,
 * divyang and identity verification details).
 * @param {Object} member - Family member object.
 * @param {Function} t - Translation function.
 * @returns {Array<{title: string, value: *}>} Items that have a value.
 */
const getProfileValues = (member, t) => {
  const profile = member?.profileDetails || {};
  const citizen = member?.citizenDetails || {};

  return [
    { title: t("CORE_COMMON_MEMBER_ID"), value: member?.memberId },
    { title: t("CORE_COMMON_PROFILE_GENDER"), value: getTranslatedValue(member?.gender || profile.gender || citizen.gender, t) },
    {
      title: t("CORE_COMMON_PROFILE_DOB"),
      value: formatDateOfBirth(member?.dob || profile.dob || citizen.dob),
    },
    {
      title: t("CORE_COMMON_PROFILE_MOBILE_NUMBER"),
      value: member?.mobileNumber || profile.mobileNumber || citizen.mobileNumber,
    },
    { title: t("CORE_COMMON_PROFILE_EMAIL"), value: profile.emailId || member?.emailId || citizen.emailId },
    { title: t("CORE_COMMON_FATHER_NAME"), value: profile.fatherName || citizen.fatherName },
    { title: t("CORE_COMMON_MARITAL_STATUS"), value: getTranslatedValue(member?.maritalStatus, t) },
    { title: t("CORE_COMMON_RESIDING_IN_INDIA"), value: formatYesNo(member?.residingInIndia, t) },
    { title: t("CORE_COMMON_IS_HEAD"), value: formatYesNo(member?.isHead, t) },
    { title: t("CORE_COMMON_IS_VERIFIED"), value: formatYesNo(member?.isVerified, t) },
    { title: t("CORE_COMMON_IS_VOTER_IN_STATE"), value: formatYesNo(member?.isVoterInState, t) },
    { title: t("CORE_COMMON_VOTER_ID_NUMBER"), value: member?.voterIdNumber },
    { title: t("CORE_COMMON_ELECTORAL_REGISTRATION_OFFICER"), value: member?.voterElectoralRegistrationOfficer },
    { title: t("CORE_COMMON_IS_DIVYANG"), value: formatYesNo(member?.isDivyang, t) },
    { title: t("CORE_COMMON_DIVYANG_TYPE"), value: getTranslatedValue(member?.divyangType, t) },
    { title: t("CORE_COMMON_DIVYANG_PERCENTAGE"), value: member?.divyangPercentage },
    { title: t("CORE_COMMON_DIVYANG_CERTIFICATE_ISSUED_BY"), value: getTranslatedValue(member?.divyangCertificateIssuedBy, t) },
    { title: t("CORE_COMMON_DIVYANG_CERTIFICATE_VALIDITY"), value: formatDate(member?.divyangCertificateValidity) },
    { title: t("CORE_COMMON_IS_SPECIALLY_ABLED"), value: formatYesNo(citizen?.isSpeciallyAbled, t) },
    { title: t("CORE_COMMON_IS_IDENTITY_VERIFIED"), value: formatYesNo(citizen?.isIdentityVerified, t) },
    { title: t("CORE_COMMON_IDENTITY_VERIFIED_SOURCE"), value: getTranslatedValue(citizen?.identityVerifiedSource, t) },
    { title: t("CORE_COMMON_IDENTITY_VERIFIED_DATE"), value: formatDate(citizen?.identityVerifiedDate) },
  ].filter((item) => hasValue(item.value));
};

/**
 * Builds place-of-birth rows. Rows are prefixed with a serial number when there is more than one entry.
 * @param {Object[]} pobDetails - Place of birth entries.
 * @param {Function} t - Translation function.
 * @returns {Array<[string, *]>} [label, value] rows; rows without a value are omitted.
 */
const getPobRows = (pobDetails, t) => {
  const rows = [];
  (Array.isArray(pobDetails) ? pobDetails : []).forEach((pob, index) => {
    const prefix = pobDetails.length > 1 ? `${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_AREA_TYPE")}`, getTranslatedValue(pob?.areaType, t)],
      [`${prefix}${t("CORE_COMMON_CITY")}`, getTranslatedValue(pob?.city, t)],
      [`${prefix}${t("CORE_COMMON_DISTRICT")}`, getTranslatedValue(pob?.district, t)],
      [`${prefix}${t("CORE_COMMON_LOCALITY")}`, getTranslatedValue(pob?.locality, t)],
      [`${prefix}${t("CORE_COMMON_VILLAGE")}`, getTranslatedValue(pob?.village, t)],
      [`${prefix}${t("CORE_COMMON_RESIDING_IN_STATE_SINCE")}`, formatDate(pob?.residingInStateSince)]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

/**
 * Builds educational detail rows (qualification, institution, passing year).
 * @param {Object[]} educationalDetails - Education entries.
 * @param {Function} t - Translation function.
 * @returns {Array<[string, *]>} [label, value] rows; rows without a value are omitted.
 */
const getEducationRows = (educationalDetails, t) => {
  const rows = [];
  (Array.isArray(educationalDetails) ? educationalDetails : []).forEach((edu, index) => {
    const prefix = educationalDetails.length > 1 ? `${t("CORE_COMMON_EDUCATION")} ${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_EDUCATION_QUALIFICATION")}`, getTranslatedValue(edu?.educationQualification, t)],
      [`${prefix}${t("CORE_COMMON_INSTITUTION_NAME")}`, edu?.institutionName],
      [`${prefix}${t("CORE_COMMON_PASSING_YEAR")}`, edu?.passingYear]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

/**
 * Builds rows for related persons (father, mother, spouse, etc.): type, name, alive status,
 * Aadhaar number and death date.
 * @param {Object[]} relationDetails - Relation entries.
 * @param {Function} t - Translation function.
 * @returns {Array<[string, *]>} [label, value] rows; rows without a value are omitted.
 */
const getRelationRows = (relationDetails, t) => {
  const rows = [];
  (Array.isArray(relationDetails) ? relationDetails : []).forEach((relation, index) => {
    const prefix = `${t("CORE_COMMON_RELATION")} ${index + 1} - `;
    const fullName = [relation?.firstName, relation?.lastName].filter((part) => hasValue(part)).join(" ");
    rows.push(
      [`${prefix}${t("CORE_COMMON_RELATION_TYPE")}`, getTranslatedValue(relation?.relationType, t)],
      [`${prefix}${t("CORE_COMMON_NAME")}`, fullName],
      [`${prefix}${t("CORE_COMMON_IS_ALIVE")}`, formatYesNo(relation?.isAlive, t)],
      [`${prefix}${t("CORE_COMMON_AADHAAR_NUMBER")}`, relation?.aadhaarNumber],
      [`${prefix}${t("CORE_COMMON_DEATH_DATE")}`, formatDate(relation?.deathDate)]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getIncomeRows = (incomes, t) => {
  const rows = [];
  (Array.isArray(incomes) ? incomes : []).forEach((income, index) => {
    const prefix = incomes.length > 1 ? `${t("CORE_COMMON_INCOME")} ${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_SOURCE_OF_INCOME")}`, getTranslatedValue(income?.sourceOfIncome, t)],
      [`${prefix}${t("CORE_COMMON_ANNUAL_INCOME")}`, formatAmount(income?.annualIncome)],
      [`${prefix}${t("CORE_COMMON_IDENTIFIER_TYPE")}`, getTranslatedValue(income?.identifierType, t)],
      [
        `${prefix}${
          income?.identifierType === "PAN"
            ? t("CORE_COMMON_PAN_NUMBER")
            : t("CORE_COMMON_IDENTIFIER_VALUE")
        }`,
        income?.identifierValue,
      ],
      [`${prefix}${t("CORE_COMMON_PAN_CARD")}`, formatYesNo(income?.hasPanCard, t)],
      [`${prefix}${t("CORE_COMMON_VERIFIED")}`, formatYesNo(income?.isVerified, t)],
      [`${prefix}${t("CORE_COMMON_VERIFICATION_SOURCE")}`, getTranslatedValue(income?.verificationSource, t)],
      [`${prefix}${t("CORE_COMMON_SALARY_PROOF_DOCUMENT")}`, getTranslatedValue(income?.salaryProofDocument?.documentType, t)],
      [`${prefix}${t("CORE_COMMON_TAX_PROOF_DOCUMENT")}`, getTranslatedValue(income?.taxProofDocument?.documentType, t)]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getVehicleRows = (vehicles, t) => {
  const rows = [];
  (Array.isArray(vehicles) ? vehicles : []).forEach((vehicle, index) => {
    const prefix = vehicles.length > 1 ? `${t("CORE_COMMON_VEHICLE")} ${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_VEHICLE_NUMBER")}`, vehicle?.vehicleNumber],
      [`${prefix}${t("CORE_COMMON_VEHICLE_TYPE")}`, getTranslatedValue(vehicle?.vehicleType, t)],
      [`${prefix}${t("CORE_COMMON_FUEL_TYPE")}`, getTranslatedValue(vehicle?.fuelType, t)],
      [`${prefix}${t("CORE_COMMON_VEHICLE_CATEGORY")}`, getTranslatedValue(vehicle?.category, t)],
      [`${prefix}${t("CORE_COMMON_MAKER_MODEL")}`, vehicle?.makerModel],
      [`${prefix}${t("CORE_COMMON_PURCHASE_DATE")}`, formatDate(vehicle?.purchaseDate)],
      [`${prefix}${t("CORE_COMMON_VALIDATION_SOURCE")}`, getTranslatedValue(vehicle?.validationSource, t)],
      [`${prefix}${t("CORE_COMMON_VERIFIED")}`, formatYesNo(vehicle?.isVerified, t)],
      [`${prefix}${t("CORE_COMMON_RC_DOCUMENT")}`, getTranslatedValue(vehicle?.rcDocument?.documentType, t)]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getBankRows = (bankDetails, t) => {
  const rows = [];
  (Array.isArray(bankDetails) ? bankDetails : []).forEach((bank, index) => {
    const prefix = bankDetails.length > 1 ? `${t("CORE_COMMON_BANK_ACCOUNT")} ${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_ACCOUNT_HOLDER_NAME")}`, bank?.accountHolderName],
      [`${prefix}${t("CORE_COMMON_ACCOUNT_NUMBER")}`, bank?.accountNo],
      [`${prefix}${t("CORE_COMMON_IFSC_CODE")}`, bank?.ifscCode],
      [`${prefix}${t("CORE_COMMON_BANK_NAME")}`, bank?.bankName],
      [`${prefix}${t("CORE_COMMON_BANK_BRANCH_NAME")}`, bank?.bankBranchName]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getLandRows = (agricultureLandDetails, t) => {
  const rows = [];
  (Array.isArray(agricultureLandDetails) ? agricultureLandDetails : []).forEach((land, index) => {
    const prefix = agricultureLandDetails.length > 1 ? `${t("CORE_COMMON_AGRICULTURE_LAND")} ${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_OWNS_AGRICULTURAL_LAND")}`, formatYesNo(land?.ownsAgriculturalLand, t)],
      [`${prefix}${t("CORE_COMMON_LOCATED_IN_STATE")}`, formatYesNo(land?.locatedInState, t)],
      [`${prefix}${t("CORE_COMMON_DISTRICT")}`, getTranslatedValue(land?.district, t)],
      [`${prefix}${t("CORE_COMMON_BLOCK_TOWN")}`, land?.blockTown],
      [`${prefix}${t("CORE_COMMON_WARD_VILLAGE")}`, getTranslatedValue(land?.wardVillage, t)],
      [`${prefix}${t("CORE_COMMON_LAND_UNIT")}`, getTranslatedValue(land?.landUnit, t)],
      [`${prefix}${t("CORE_COMMON_LAND_VALUE")}`, land?.landValue]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getPropertyRows = (properties, t) => {
  const rows = [];
  (Array.isArray(properties) ? properties : []).forEach((property, index) => {
    const prefix = properties.length > 1 ? `${t("CORE_COMMON_PROPERTY")} ${index + 1} - ` : "";
    const urban = property?.urbanPropertyDetail;
    const rural = property?.ruralPropertyDetail;

    rows.push(
      [`${prefix}${t("CORE_COMMON_LOCALITY_TYPE")}`, getTranslatedValue(property?.localityType, t)],
      [`${prefix}${t("CORE_COMMON_OWNERSHIP_TYPE")}`, getTranslatedValue(property?.ownershipType, t)],
      [`${prefix}${t("CORE_COMMON_DECLARATION_CONFIRMED")}`, formatYesNo(property?.declarationConfirmed, t)]
    );

    if (urban) {
      rows.push(
        [`${prefix}${t("CORE_COMMON_UPYOG_PROPERTY_ID")}`, urban?.upyogPropertyId],
        [`${prefix}${t("CORE_COMMON_PROPERTY_ADDRESS")}`, urban?.urbanAddress],
        [`${prefix}${t("CORE_COMMON_PROPERTY_TAX_AMOUNT")}`, formatAmount(urban?.propertyTaxAmount)]
      );
    }

    if (rural) {
      rows.push(
        [`${prefix}${t("CORE_COMMON_PROPERTY_ID")}`, rural?.propertyId || property?.propertyId],
        [`${prefix}${t("CORE_COMMON_GRAM_PANCHAYAT")}`, getTranslatedValue(rural?.gramPanchayat, t)],
        [`${prefix}${t("CORE_COMMON_VILLAGE_NAME")}`, getTranslatedValue(rural?.villageName, t)],
        [`${prefix}${t("CORE_COMMON_WARD_NUMBER")}`, getTranslatedValue(rural?.wardNumber, t)],
        [`${prefix}${t("CORE_COMMON_PROPERTY_ADDRESS")}`, rural?.propertyAddress],
        [`${prefix}${t("CORE_COMMON_PROPERTY_TYPE")}`, getTranslatedValue(rural?.propertyType, t)],
        [`${prefix}${t("CORE_COMMON_PROPERTY_USAGE")}`, getTranslatedValue(rural?.propertyUsage, t)],
        [`${prefix}${t("CORE_COMMON_SURVEY_NUMBER")}`, rural?.surveyNumber]
      );
    }

    if (!urban && !rural && hasValue(property?.propertyId)) {
      rows.push([`${prefix}${t("CORE_COMMON_PROPERTY_ID")}`, property?.propertyId]);
    }
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getDocumentRows = (documents, t) => {
  const rows = [];
  (Array.isArray(documents) ? documents : []).forEach((doc, index) => {
    const prefix = `${t("CORE_COMMON_DOCUMENT")} ${index + 1} - `;
    rows.push(
      [`${prefix}${t("CORE_COMMON_DOCUMENT_TYPE")}`, getTranslatedValue(doc?.ownerType, t)],
      [`${prefix}${t("CORE_COMMON_DOCUMENT_NAME")}`, getTranslatedValue(doc?.documentType, t)]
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
  const fieldLabel = t("CORE_COMMON_FIELDS");
  const valueLabel = t("CORE_COMMON_DETAILS");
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

  const addTableIfRows = (title, rows) => {
    if (rows?.length) {
      details.push(asTable(title, [fieldLabel, valueLabel], rows, true));
    }
  };

  const details = [];

  // Family details
  addTableIfRows(t("PROFILE_FAMILY_DETAILS"), getFamilyRows(acknowledgement, t));

  // Family address details
  (Array.isArray(acknowledgement?.addressDetails) ? acknowledgement.addressDetails : []).forEach((address, index) => {
    const title =
      acknowledgement.addressDetails.length > 1
        ? `${t("CORE_COMMON_FAMILY_ADDRESS_DETAILS")} ${index + 1}`
        : t("CORE_COMMON_FAMILY_ADDRESS_DETAILS");
    addTableIfRows(title, getAddressRows(address, t));
  });

  if (members.length) {
    members.forEach((member, index) => {
      const memberTitle = `${t("PROFILE_FAMILY_MEMBER")} ${index + 1}`;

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

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_PLACE_OF_BIRTH_DETAILS")}`,
        getPobRows(member?.pobDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_EDUCATION_DETAILS")}`,
        getEducationRows(member?.educationalDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_RELATION_DETAILS")}`,
        getRelationRows(member?.relationDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_INCOME_DETAILS")}`,
        getIncomeRows(member?.incomes, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_VEHICLE_DETAILS")}`,
        getVehicleRows(member?.vehicles, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_BANK_DETAILS")}`,
        getBankRows(member?.bankDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_AGRICULTURE_LAND_DETAILS")}`,
        getLandRows(member?.agricultureLandDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_PROPERTY_DETAILS")}`,
        getPropertyRows(member?.properties, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_DOCUMENTS_SUBMITTED")}`,
        getDocumentRows(member?.documents, t)
      );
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