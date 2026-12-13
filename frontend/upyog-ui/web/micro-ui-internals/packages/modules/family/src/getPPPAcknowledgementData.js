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
  if (value === true) return t("CORE_COMMON_YES", { defaultValue: "Yes" });
  if (value === false) return t("CORE_COMMON_NO", { defaultValue: "No" });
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
    [t("CORE_COMMON_FAMILY_ID", { defaultValue: "Family ID" }), acknowledgement?.familyId],
    [t("PROFILE_APPLICATION_NUMBER", { defaultValue: "Application Number" }), acknowledgement?.applicationNo],
    [
      t("PROFILE_APPLICATION_DATE", { defaultValue: "Application Date" }),
      formatDate(acknowledgement?.applicationDate || acknowledgement?.createdTime),
    ],
    [t("CORE_COMMON_HEAD_NAME", { defaultValue: "Head Name" }), acknowledgement?.headName],
    [t("CORE_COMMON_CATEGORY", { defaultValue: "Category" }), getTranslatedValue(acknowledgement?.category, t)],
    [t("CORE_COMMON_OCCUPATION", { defaultValue: "Occupation" }), getTranslatedValue(acknowledgement?.occupation, t)],
    [t("CORE_COMMON_FAMILY_SOURCE", { defaultValue: "Family Source" }), getTranslatedValue(acknowledgement?.familySource, t)],
    [t("CORE_COMMON_FAMILY_TYPE", { defaultValue: "Family Type" }), getTranslatedValue(acknowledgement?.familyType, t)],
    [t("CORE_COMMON_APPLICATION_STATUS", { defaultValue: "Application Status" }), getTranslatedValue(acknowledgement?.applicationStatus, t)],
    [t("CORE_COMMON_STATUS", { defaultValue: "Status" }), getTranslatedValue(acknowledgement?.status, t)],
    [t("CORE_COMMON_FAMILY_CERTIFICATE_ID", { defaultValue: "Family Certificate ID" }), acknowledgement?.familyCertificateId],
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
    [t("CORE_COMMON_ADDRESS_TYPE", { defaultValue: "Address Type" }), getTranslatedValue(address?.addressType, t)],
    [t("CORE_COMMON_ADDRESS", { defaultValue: "Address" }), fullAddress],
    [t("CORE_COMMON_HOUSE_NUMBER", { defaultValue: "House No" }), address?.houseNo],
    [t("CORE_COMMON_STREET_NAME", { defaultValue: "Street Name" }), address?.streetName],
    [t("CORE_COMMON_LANDMARK", { defaultValue: "Landmark" }), address?.landmark],
    [t("CORE_COMMON_CITY", { defaultValue: "City" }), getTranslatedValue(address?.city, t)],
    [t("CORE_COMMON_LOCALITY", { defaultValue: "Locality" }), getTranslatedValue(address?.locality, t)],
    [t("CORE_COMMON_PINCODE", { defaultValue: "Pincode" }), address?.pincode],
    [t("CORE_COMMON_OWNS_RESIDENCE_PROPERTY", { defaultValue: "Owns Residence Property" }), formatYesNo(address?.ownsResidenceProperty, t)],
    [t("CORE_COMMON_PROPERTY_OWNERSHIP", { defaultValue: "Property Ownership" }), getTranslatedValue(address?.propertyOwnership, t)],
    [t("CORE_COMMON_ELECTRICITY_CONSUMER_NUMBER", { defaultValue: "Electricity Consumer No" }), address?.electricityConsumerNo],
    [t("CORE_COMMON_ELECTRICITY_PROVIDER", { defaultValue: "Electricity Provider" }), address?.electricityProvider],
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
    { title: t("CORE_COMMON_MEMBER_ID", { defaultValue: "Member ID" }), value: member?.memberId },
    { title: t("CORE_COMMON_PROFILE_GENDER", { defaultValue: "Gender" }), value: getTranslatedValue(member?.gender || profile.gender || citizen.gender, t) },
    {
      title: t("CORE_COMMON_PROFILE_DOB", { defaultValue: "Date of Birth" }),
      value: formatDateOfBirth(member?.dob || profile.dob || citizen.dob),
    },
    {
      title: t("CORE_COMMON_PROFILE_MOBILE_NUMBER", { defaultValue: "Mobile Number" }),
      value: member?.mobileNumber || profile.mobileNumber || citizen.mobileNumber,
    },
    { title: t("CORE_COMMON_PROFILE_EMAIL", { defaultValue: "Email" }), value: profile.emailId || member?.emailId || citizen.emailId },
    { title: t("CORE_COMMON_FATHER_NAME", { defaultValue: "Father Name" }), value: profile.fatherName || citizen.fatherName },
    { title: t("CORE_COMMON_MARITAL_STATUS", { defaultValue: "Marital Status" }), value: getTranslatedValue(member?.maritalStatus, t) },
    { title: t("CORE_COMMON_RESIDING_IN_INDIA", { defaultValue: "Residing in India" }), value: formatYesNo(member?.residingInIndia, t) },
    { title: t("CORE_COMMON_IS_HEAD", { defaultValue: "Is Head of Family" }), value: formatYesNo(member?.isHead, t) },
    { title: t("CORE_COMMON_IS_VERIFIED", { defaultValue: "Is Verified" }), value: formatYesNo(member?.isVerified, t) },
    { title: t("CORE_COMMON_IS_VOTER_IN_STATE", { defaultValue: "Is Voter in State" }), value: formatYesNo(member?.isVoterInState, t) },
    { title: t("CORE_COMMON_VOTER_ID_NUMBER", { defaultValue: "Voter ID Number" }), value: member?.voterIdNumber },
    { title: t("CORE_COMMON_ELECTORAL_REGISTRATION_OFFICER", { defaultValue: "Electoral Registration Officer" }), value: member?.voterElectoralRegistrationOfficer },
    { title: t("CORE_COMMON_IS_DIVYANG", { defaultValue: "Is Divyang" }), value: formatYesNo(member?.isDivyang, t) },
    { title: t("CORE_COMMON_DIVYANG_TYPE", { defaultValue: "Divyang Type" }), value: getTranslatedValue(member?.divyangType, t) },
    { title: t("CORE_COMMON_DIVYANG_PERCENTAGE", { defaultValue: "Divyang Percentage" }), value: member?.divyangPercentage },
    { title: t("CORE_COMMON_DIVYANG_CERTIFICATE_ISSUED_BY", { defaultValue: "Divyang Certificate Issued By" }), value: getTranslatedValue(member?.divyangCertificateIssuedBy, t) },
    { title: t("CORE_COMMON_DIVYANG_CERTIFICATE_VALIDITY", { defaultValue: "Divyang Certificate Validity" }), value: formatDate(member?.divyangCertificateValidity) },
    { title: t("CORE_COMMON_IS_SPECIALLY_ABLED", { defaultValue: "Is Specially Abled" }), value: formatYesNo(citizen?.isSpeciallyAbled, t) },
    { title: t("CORE_COMMON_IS_IDENTITY_VERIFIED", { defaultValue: "Identity Verified" }), value: formatYesNo(citizen?.isIdentityVerified, t) },
    { title: t("CORE_COMMON_IDENTITY_VERIFIED_SOURCE", { defaultValue: "Identity Verified Source" }), value: getTranslatedValue(citizen?.identityVerifiedSource, t) },
    { title: t("CORE_COMMON_IDENTITY_VERIFIED_DATE", { defaultValue: "Identity Verified Date" }), value: formatDate(citizen?.identityVerifiedDate) },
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
      [`${prefix}${t("CORE_COMMON_AREA_TYPE", { defaultValue: "Area Type" })}`, getTranslatedValue(pob?.areaType, t)],
      [`${prefix}${t("CORE_COMMON_CITY", { defaultValue: "City" })}`, getTranslatedValue(pob?.city, t)],
      [`${prefix}${t("CORE_COMMON_DISTRICT", { defaultValue: "District" })}`, getTranslatedValue(pob?.district, t)],
      [`${prefix}${t("CORE_COMMON_LOCALITY", { defaultValue: "Locality" })}`, getTranslatedValue(pob?.locality, t)],
      [`${prefix}${t("CORE_COMMON_VILLAGE", { defaultValue: "Village" })}`, getTranslatedValue(pob?.village, t)],
      [`${prefix}${t("CORE_COMMON_RESIDING_IN_STATE_SINCE", { defaultValue: "Residing in State Since" })}`, formatDate(pob?.residingInStateSince)]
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
    const prefix = educationalDetails.length > 1 ? `${t("CORE_COMMON_EDUCATION", { defaultValue: "Education" })} ${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_EDUCATION_QUALIFICATION", { defaultValue: "Education Qualification" })}`, getTranslatedValue(edu?.educationQualification, t)],
      [`${prefix}${t("CORE_COMMON_INSTITUTION_NAME", { defaultValue: "Institution Name" })}`, edu?.institutionName],
      [`${prefix}${t("CORE_COMMON_PASSING_YEAR", { defaultValue: "Passing Year" })}`, edu?.passingYear]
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
    const prefix = `${t("CORE_COMMON_RELATION", { defaultValue: "Relation" })} ${index + 1} - `;
    const fullName = [relation?.firstName, relation?.lastName].filter((part) => hasValue(part)).join(" ");
    rows.push(
      [`${prefix}${t("CORE_COMMON_RELATION_TYPE", { defaultValue: "Relation Type" })}`, getTranslatedValue(relation?.relationType, t)],
      [`${prefix}${t("CORE_COMMON_NAME", { defaultValue: "Name" })}`, fullName],
      [`${prefix}${t("CORE_COMMON_IS_ALIVE", { defaultValue: "Is Alive" })}`, formatYesNo(relation?.isAlive, t)],
      [`${prefix}${t("CORE_COMMON_AADHAAR_NUMBER", { defaultValue: "Aadhaar Number" })}`, relation?.aadhaarNumber],
      [`${prefix}${t("CORE_COMMON_DEATH_DATE", { defaultValue: "Death Date" })}`, formatDate(relation?.deathDate)]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getIncomeRows = (incomes, t) => {
  const rows = [];
  (Array.isArray(incomes) ? incomes : []).forEach((income, index) => {
    const prefix = incomes.length > 1 ? `${t("CORE_COMMON_INCOME", { defaultValue: "Income" })} ${index + 1} - ` : "";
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
      [`${prefix}${t("CORE_COMMON_VERIFICATION_SOURCE", { defaultValue: "Verification Source" })}`, getTranslatedValue(income?.verificationSource, t)],
      [`${prefix}${t("CORE_COMMON_SALARY_PROOF_DOCUMENT", { defaultValue: "Salary Proof Document" })}`, getTranslatedValue(income?.salaryProofDocument?.documentType, t)],
      [`${prefix}${t("CORE_COMMON_TAX_PROOF_DOCUMENT", { defaultValue: "Tax Proof Document" })}`, getTranslatedValue(income?.taxProofDocument?.documentType, t)]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getVehicleRows = (vehicles, t) => {
  const rows = [];
  (Array.isArray(vehicles) ? vehicles : []).forEach((vehicle, index) => {
    const prefix = vehicles.length > 1 ? `${t("CORE_COMMON_VEHICLE", { defaultValue: "Vehicle" })} ${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_VEHICLE_NUMBER", { defaultValue: "Vehicle Number" })}`, vehicle?.vehicleNumber],
      [`${prefix}${t("CORE_COMMON_VEHICLE_TYPE", { defaultValue: "Vehicle Type" })}`, getTranslatedValue(vehicle?.vehicleType, t)],
      [`${prefix}${t("CORE_COMMON_FUEL_TYPE", { defaultValue: "Fuel Type" })}`, getTranslatedValue(vehicle?.fuelType, t)],
      [`${prefix}${t("CORE_COMMON_VEHICLE_CATEGORY", { defaultValue: "Category" })}`, getTranslatedValue(vehicle?.category, t)],
      [`${prefix}${t("CORE_COMMON_MAKER_MODEL", { defaultValue: "Maker / Model" })}`, vehicle?.makerModel],
      [`${prefix}${t("CORE_COMMON_PURCHASE_DATE", { defaultValue: "Purchase Date" })}`, formatDate(vehicle?.purchaseDate)],
      [`${prefix}${t("CORE_COMMON_VALIDATION_SOURCE", { defaultValue: "Validation Source" })}`, getTranslatedValue(vehicle?.validationSource, t)],
      [`${prefix}${t("CORE_COMMON_VERIFIED", { defaultValue: "Verified" })}`, formatYesNo(vehicle?.isVerified, t)],
      [`${prefix}${t("CORE_COMMON_RC_DOCUMENT", { defaultValue: "RC Document" })}`, getTranslatedValue(vehicle?.rcDocument?.documentType, t)]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getBankRows = (bankDetails, t) => {
  const rows = [];
  (Array.isArray(bankDetails) ? bankDetails : []).forEach((bank, index) => {
    const prefix = bankDetails.length > 1 ? `${t("CORE_COMMON_BANK_ACCOUNT", { defaultValue: "Bank Account" })} ${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_ACCOUNT_HOLDER_NAME", { defaultValue: "Account Holder Name" })}`, bank?.accountHolderName],
      [`${prefix}${t("CORE_COMMON_ACCOUNT_NUMBER", { defaultValue: "Account Number" })}`, bank?.accountNo],
      [`${prefix}${t("CORE_COMMON_IFSC_CODE", { defaultValue: "IFSC Code" })}`, bank?.ifscCode],
      [`${prefix}${t("CORE_COMMON_BANK_NAME", { defaultValue: "Bank Name" })}`, bank?.bankName],
      [`${prefix}${t("CORE_COMMON_BANK_BRANCH_NAME", { defaultValue: "Branch Name" })}`, bank?.bankBranchName]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getLandRows = (agricultureLandDetails, t) => {
  const rows = [];
  (Array.isArray(agricultureLandDetails) ? agricultureLandDetails : []).forEach((land, index) => {
    const prefix = agricultureLandDetails.length > 1 ? `${t("CORE_COMMON_AGRICULTURE_LAND", { defaultValue: "Agriculture Land" })} ${index + 1} - ` : "";
    rows.push(
      [`${prefix}${t("CORE_COMMON_OWNS_AGRICULTURAL_LAND", { defaultValue: "Owns Agricultural Land" })}`, formatYesNo(land?.ownsAgriculturalLand, t)],
      [`${prefix}${t("CORE_COMMON_LOCATED_IN_STATE", { defaultValue: "Located in State" })}`, formatYesNo(land?.locatedInState, t)],
      [`${prefix}${t("CORE_COMMON_DISTRICT", { defaultValue: "District" })}`, getTranslatedValue(land?.district, t)],
      [`${prefix}${t("CORE_COMMON_BLOCK_TOWN", { defaultValue: "Block / Town" })}`, land?.blockTown],
      [`${prefix}${t("CORE_COMMON_WARD_VILLAGE", { defaultValue: "Ward / Village" })}`, getTranslatedValue(land?.wardVillage, t)],
      [`${prefix}${t("CORE_COMMON_LAND_UNIT", { defaultValue: "Land Unit" })}`, getTranslatedValue(land?.landUnit, t)],
      [`${prefix}${t("CORE_COMMON_LAND_VALUE", { defaultValue: "Land Value" })}`, land?.landValue]
    );
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getPropertyRows = (properties, t) => {
  const rows = [];
  (Array.isArray(properties) ? properties : []).forEach((property, index) => {
    const prefix = properties.length > 1 ? `${t("CORE_COMMON_PROPERTY", { defaultValue: "Property" })} ${index + 1} - ` : "";
    const urban = property?.urbanPropertyDetail;
    const rural = property?.ruralPropertyDetail;

    rows.push(
      [`${prefix}${t("CORE_COMMON_LOCALITY_TYPE", { defaultValue: "Locality Type" })}`, getTranslatedValue(property?.localityType, t)],
      [`${prefix}${t("CORE_COMMON_OWNERSHIP_TYPE", { defaultValue: "Ownership Type" })}`, getTranslatedValue(property?.ownershipType, t)],
      [`${prefix}${t("CORE_COMMON_DECLARATION_CONFIRMED", { defaultValue: "Declaration Confirmed" })}`, formatYesNo(property?.declarationConfirmed, t)]
    );

    if (urban) {
      rows.push(
        [`${prefix}${t("CORE_COMMON_UPYOG_PROPERTY_ID", { defaultValue: "UPYOG Property ID" })}`, urban?.upyogPropertyId],
        [`${prefix}${t("CORE_COMMON_PROPERTY_ADDRESS", { defaultValue: "Property Address" })}`, urban?.urbanAddress],
        [`${prefix}${t("CORE_COMMON_PROPERTY_TAX_AMOUNT", { defaultValue: "Property Tax Amount" })}`, formatAmount(urban?.propertyTaxAmount)]
      );
    }

    if (rural) {
      rows.push(
        [`${prefix}${t("CORE_COMMON_PROPERTY_ID", { defaultValue: "Property ID" })}`, rural?.propertyId || property?.propertyId],
        [`${prefix}${t("CORE_COMMON_GRAM_PANCHAYAT", { defaultValue: "Gram Panchayat" })}`, getTranslatedValue(rural?.gramPanchayat, t)],
        [`${prefix}${t("CORE_COMMON_VILLAGE_NAME", { defaultValue: "Village Name" })}`, getTranslatedValue(rural?.villageName, t)],
        [`${prefix}${t("CORE_COMMON_WARD_NUMBER", { defaultValue: "Ward Number" })}`, getTranslatedValue(rural?.wardNumber, t)],
        [`${prefix}${t("CORE_COMMON_PROPERTY_ADDRESS", { defaultValue: "Property Address" })}`, rural?.propertyAddress],
        [`${prefix}${t("CORE_COMMON_PROPERTY_TYPE", { defaultValue: "Property Type" })}`, getTranslatedValue(rural?.propertyType, t)],
        [`${prefix}${t("CORE_COMMON_PROPERTY_USAGE", { defaultValue: "Property Usage" })}`, getTranslatedValue(rural?.propertyUsage, t)],
        [`${prefix}${t("CORE_COMMON_SURVEY_NUMBER", { defaultValue: "Survey Number" })}`, rural?.surveyNumber]
      );
    }

    if (!urban && !rural && hasValue(property?.propertyId)) {
      rows.push([`${prefix}${t("CORE_COMMON_PROPERTY_ID", { defaultValue: "Property ID" })}`, property?.propertyId]);
    }
  });
  return rows.filter((row) => hasValue(row[1]));
};

const getDocumentRows = (documents, t) => {
  const rows = [];
  (Array.isArray(documents) ? documents : []).forEach((doc, index) => {
    const prefix = `${t("CORE_COMMON_DOCUMENT", { defaultValue: "Document" })} ${index + 1} - `;
    rows.push(
      [`${prefix}${t("CORE_COMMON_DOCUMENT_TYPE", { defaultValue: "Document Type" })}`, getTranslatedValue(doc?.ownerType, t)],
      [`${prefix}${t("CORE_COMMON_DOCUMENT_NAME", { defaultValue: "Document" })}`, getTranslatedValue(doc?.documentType, t)]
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
        ? `${t("CORE_COMMON_FAMILY_ADDRESS_DETAILS", { defaultValue: "Family Address Details" })} ${index + 1}`
        : t("CORE_COMMON_FAMILY_ADDRESS_DETAILS", { defaultValue: "Family Address Details" });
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
        `${memberTitle} - ${t("CORE_COMMON_PLACE_OF_BIRTH_DETAILS", { defaultValue: "Place of Birth Details" })}`,
        getPobRows(member?.pobDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_EDUCATION_DETAILS", { defaultValue: "Education Details" })}`,
        getEducationRows(member?.educationalDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_RELATION_DETAILS", { defaultValue: "Relation Details" })}`,
        getRelationRows(member?.relationDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_INCOME_DETAILS", { defaultValue: "Income Details" })}`,
        getIncomeRows(member?.incomes, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_VEHICLE_DETAILS", { defaultValue: "Vehicle Details" })}`,
        getVehicleRows(member?.vehicles, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_BANK_DETAILS", { defaultValue: "Bank Details" })}`,
        getBankRows(member?.bankDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_AGRICULTURE_LAND_DETAILS", { defaultValue: "Agriculture Land Details" })}`,
        getLandRows(member?.agricultureLandDetails, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_PROPERTY_DETAILS", { defaultValue: "Property Details" })}`,
        getPropertyRows(member?.properties, t)
      );

      addTableIfRows(
        `${memberTitle} - ${t("CORE_COMMON_DOCUMENTS_SUBMITTED", { defaultValue: "Documents Submitted" })}`,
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