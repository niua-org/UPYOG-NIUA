// All request payload builders used by the Edit Profile screen

// helper to convert all DOBs to epoch
const toEpoch = (dob) => {
  if (!dob) return undefined;
  if (typeof dob === "number") return dob;
  return new Date(dob).getTime();
};

const getPropertyOwnershipType = (ownershipType) => {
  const value = ownershipType?.code || ownershipType;
  if (value === "INSTITUTION") return "ORGANISATION";
  return value || "INDIVIDUAL";
};

const getPropertyAddressId = (property) =>
  property?.propertyId || property?.surveyNumber || property?.khasraNumber;

const BIRTH_PROOF_METADATA_FIELDS = [
  "registrationDate",
  "registrationNumber",
  "registeredFromState",
  "registrationOfficer",
  "issueDate",
  "certificateNumber",
  "board",
  "schoolName",
  "schoolState",
  "expiryDate",
  "placeOfIssue",
  "passportNumber",
  "electoralOfficer",
];

export const getBirthProofMetadata = (metadata = {}) =>
  Object.fromEntries(
    Object.entries(metadata).filter(([field]) => BIRTH_PROOF_METADATA_FIELDS.includes(field))
  );

const getBirthProofMetadataPayload = (metadata = {}) =>
  Object.fromEntries(
    Object.entries(getBirthProofMetadata(metadata))
      .map(([field, value]) => [
        field,
        value && typeof value === "object"
          ? value.code || value.value || value.name
          : value,
      ])
      .filter(([, value]) => value !== null && value !== undefined && value !== "")
  );

// Body for Digit.UserService.updateUser
export const buildUpdateUserPayload = ({ userInfo, form, photoId, locale }) => ({
  ...userInfo,
  name: form.name,
  dob: form.dob ? form.dob.split("-").reverse().join("/") : "", // yyyy-mm-dd -> dd/mm/yyyy
  gender: form.gender?.value,
  emailId: form.emailId,
  altContactNumber: form.altContactNumber,
  photo: photoId,
  locale,
  guardianName: form?.guardianName,
});

// Updated session user (stored in localStorage) after a successful update
export const buildSessionUser = ({ sessionUser, form, photoThumb }) => ({
  ...sessionUser,
  info: {
    ...sessionUser.info,
    name: form.name,
    mobileNumber: form.mobileNumber,
    altContactNumber: form.altContactNumber,
    emailId: form.emailId,
    permanentCity: form.city,
    photo: photoThumb,
    guardianName: form?.guardianName,
  },
});

// Body for Digit.UserService.changePassword
// NOTE: change-password UI was commented out in the old component, so this is not wired yet
export const buildChangePasswordPayload = ({ currentPassword, newPassword, confirmPassword, tenantId, userName }) => ({
  existingPassword: currentPassword,
  newPassword,
  confirmPassword,
  tenantId,
  type: "EMPLOYEE",
  username: userName,
});

// Body for Digit.UserService.updateUserDocument (`document` is singular)
export const buildUpdateDocumentPayload = ({ existingDoc, tenantId, filestoreId, fileName }) => ({
  id: existingDoc.id,
  tenantId,
  documentType: existingDoc.documentType,
  documentUid: existingDoc.documentUid || "",
  filestoreId,
  fileName: fileName || existingDoc.fileName || "",
  isVerified: existingDoc.isVerified ?? true,
  additionalDetails: existingDoc.additionalDetails || {},
});

// Body item for Digit.UserService.createUserDocument (`documents` is an array)
export const buildCreateDocumentPayload = ({ userUuid, tenantId, documentType, filestoreId, fileName }) => ({
  userUuid,
  tenantId,
  documentType,
  filestoreId,
  ...(fileName && { fileName }),
  active: true,
});


/**
 * Builds the normalized array of income objects for both Create Family and Join Family payloads.
 */
const buildIncomePayloadList = (incomeDetails = {}, { uppercaseValues = false, defaultVerified = false } = {}) => {
  if (!incomeDetails || incomeDetails.hasIncomeSource === "No") return undefined;

  const rawList =
    Array.isArray(incomeDetails.incomeList) && incomeDetails.incomeList.length > 0
      ? incomeDetails.incomeList
      : incomeDetails.annualIncome
        ? [incomeDetails]
        : [];

  const validList = rawList.filter((inc) => inc && inc.annualIncome);
  if (validList.length === 0) return undefined;

  return validList.map((inc) => {
    const rawOcc = inc.incomeSource?.code || "";
    const rawTaxType = inc.taxIdType?.code || "";
    const incomeFileId = inc.incomeProofFile?.fileStoreId || inc.uploadedIncomeFile;
    const taxCode = inc.taxIdType?.code;

    return {
      sourceOfIncome: uppercaseValues ? rawOcc.toUpperCase() : rawOcc,
      hasPanCard: inc.taxIdType?.code === "PAN",
      annualIncome: Number(inc.annualIncome),
      identifierType: uppercaseValues ? rawTaxType.toUpperCase() : inc.taxIdType?.code,
      identifierValue: inc.taxIdNumber || undefined,
      isVerified: inc.taxIdValidated || defaultVerified,
      verificationSource: inc.verificationSource || undefined,
      otpVerified: inc.otpVerified || defaultVerified,
      ...(incomeFileId && {
        salaryProofDocument: {
          documentType: inc.incomeProofType?.code || (uppercaseValues ? undefined : "SALARY_PROOF"),
          filestoreId: incomeFileId,
          fileName: inc.incomeProofType?.code,
          referenceType: "INCOME",
          active: true,
        },
      }),
      ...(inc.uploadedTaxProof && {
        taxProofDocument: {
          documentType: `${taxCode || "TAX"}_PROOF`,
          filestoreId: inc.uploadedTaxProof,
          ...(uppercaseValues && { fileName: `${taxCode}_PROOF` }),
          referenceType: "INCOME",
          active: true,
        },
      }),
      ...(inc.employerName && {
        additionalDetails: {
          employerName: inc.employerName,
          designation: inc.designation,
        },
      }),
    };
  });
};


/**
 * Builds agricultureLandDetails array from otherDetails.
 * Handles both new multi-entry agricultureList and old flat fields (backward-compat).
 */
const buildAgricultureLandDetails = (otherDetails = {}) => {
  if (otherDetails.ownsAgriculturalLand?.code !== "YES") return undefined;

  const list = Array.isArray(otherDetails.agricultureList) && otherDetails.agricultureList.length > 0
    ? otherDetails.agricultureList
    : otherDetails.landLocatedInState || otherDetails.district
      ? [otherDetails]  // old flat fields fallback
      : [];

  if (list.length === 0) return undefined;

  return list.map((land) => ({
    ownsAgriculturalLand: true,
    locatedInState: land.landLocatedInState?.code === "YES",
    district: land.district?.code || land.district?.name || undefined,
    wardVillage: land.wardVillage?.code || land.wardVillage?.name || undefined,
    landUnit: land.landUnit?.code || undefined,
    landValue: land.landArea ? Number(land.landArea) : undefined,
  }));
};



/**
 * Builds the Family Create API payload from familyDetails session data + staged members list.
 *
 * Session key mapping:
 *  - profileDetails   → CreateProfile.js  (occupation, voter, caste, speciallyAbled, proofs)
 *  - allFamilyDetails → FamilyDetails.js  (address, electricity, marital, relation details)
 *  - otherDetails     → OtherDetails.js   (agriculture, education, bank)
 *  - income           → IncomeDetails.js  (incomeList with incomeSource, annualIncome, taxId)
 *  - vehicles         → VehicleDetails.js
 *  - property         → PropertyDetails.js
 */
export const buildCreateFamilyPayload = ({ membersList, tenantId, selectedHeadUuid, familyDetails = {} }) => {
  const members = membersList || [];
  const finalHeadUuid = selectedHeadUuid || members[0]?.userUuid;
  const headMember = members.find((m) => m.userUuid === finalHeadUuid);
  const headMemberData = familyDetails[finalHeadUuid] || {};
  const headProfile = headMemberData.profileDetails || {};
  const headFamilyDetails = headMemberData.allFamilyDetails || {};
  const headPropertyPortfolio = headMemberData.property?.propertiesPortfolio || [];

  // --- Family-level: primaryAddress property ID ---
  const primaryAddress =
    headPropertyPortfolio.find((p) => p.isPrimaryAddress) ||
    (headPropertyPortfolio.length === 1 ? headPropertyPortfolio[0] : undefined);
  const familyAddressPropertyId =
    getPropertyAddressId(primaryAddress) ||
    (!headPropertyPortfolio.length && !headMemberData.property?.noProperty
      ? headMemberData.property?.primaryPropertyId
      : undefined) ||
    undefined;

  const category = headProfile.caste?.code || undefined;
  const occupation = headProfile.occupation?.code || headProfile.occupation?.name || undefined;

  // --- Family-level: addressDetails from HOF's allFamilyDetails ---
  const familyAddressDetails = (() => {
    const a = headFamilyDetails;
    if (!a.addressType && !a.addressHouseNo && !a.addressLine1) return undefined;
    const addressDocuments = [
      a.addressProof?.fileStoreId && {
        documentType: "ADDRESS_PROOF",
        filestoreId: a.addressProof.fileStoreId,
        fileName: a.addressProof.name,
        referenceType: "ADDRESS",
        active: true,
      },
      a.electricityBillProof?.fileStoreId && {
        documentType: "ELECTRICITY_BILL",
        filestoreId: a.electricityBillProof.fileStoreId,
        fileName: a.electricityBillProof.name,
        referenceType: "ADDRESS",
        active: true,
      },
    ].filter(Boolean);
    return [
      {
        addressType: a.addressType?.code || a.addressType || "RESIDENCE",
        houseNo: a.addressHouseNo || undefined,
        addressLine1: a.addressLine1 || undefined,
        addressLine2: a.addressLine2 || undefined,
        streetName: a.addressStreetName || undefined,
        landmark: a.addressLandmark || undefined,
        city: a.addressCity?.name || a.addressCity?.label || undefined,
        cityCode: a.addressCity?.code || undefined,
        locality: a.addressLocality?.name || a.addressLocality?.label || undefined,
        localityCode: a.addressLocality?.code || undefined,
        pincode: a.addressPincode || undefined,
        ownsResidenceProperty: a.ownProperty?.code === "YES",
        electricityConsumerNo: a.electricityConsumerNo || undefined,
        electricityProvider: a.electricityProvider || undefined,
        propertyOwnership: a.propertyOwnership?.code || a.propertyOwnership || undefined,
        electricityConsumerSource: a.electricityConsumeFrom?.code || a.electricityConsumeFrom || undefined,
        ...(addressDocuments.length > 0 && { documents: addressDocuments }),
      },
    ];
  })();

  const finalMembers = members.map((member) => {
    const memberData = familyDetails[member.userUuid] || {};
    const profileDetails = memberData.profileDetails || {};
    const incomeDetails = memberData.income || {};
    const vehicleDetails = memberData.vehicles || {};
    const propertyDetails = memberData.property || {};
    const allFamilyDetails = memberData.allFamilyDetails || {};
    const otherDetails = memberData.otherDetails || {};

    const memberName = member.name || profileDetails.name;

    // --- citizenDetails.documents (Swagger: inside citizenDetails) ---
    const citizenDocuments = [
      profileDetails.identityProofFile?.fileStoreId && {
        documentType: profileDetails.identityProofType?.code,
        filestoreId: profileDetails.identityProofFile.fileStoreId,
        fileName: profileDetails.identityProofFile.name,
        referenceType: "CITIZEN_PROFILE",
        active: true,
      },
      profileDetails.birthProofFile?.fileStoreId && {
        documentType: profileDetails.birthProofType?.code,
        filestoreId: profileDetails.birthProofFile.fileStoreId,
        fileName: profileDetails.birthProofFile.name,
        referenceType: "CITIZEN_PROFILE",
        active: true,
      },
      profileDetails.casteProof?.fileStoreId && {
        documentType: profileDetails.casteProofType?.code,
        filestoreId: profileDetails.casteProof.fileStoreId,
        fileName: profileDetails.casteProof.name,
        referenceType: "CITIZEN_PROFILE",
        active: true,
      },
      profileDetails.disabilityProof?.fileStoreId && {
        documentType: profileDetails.disabilityProofType?.code,
        filestoreId: profileDetails.disabilityProof.fileStoreId,
        fileName: profileDetails.disabilityProof.name,
        referenceType: "CITIZEN_PROFILE",
        active: true,
      },
    ].filter(Boolean);

    // --- citizenDetails ---
    const citizenDetails = {
      uuid: member.userUuid,
      userName: profileDetails.mobileNumber || member.mobileNumber,
      name: memberName,
      gender: profileDetails.gender?.code || profileDetails.gender,
      dob: toEpoch(profileDetails.dob),
      mobileNumber: profileDetails.mobileNumber || member.mobileNumber,
      alternateMobileNumber: profileDetails.altContactNumber || undefined,
      emailId: profileDetails.emailId || undefined,
      fatherName: [allFamilyDetails.fatherFirstName, allFamilyDetails.fatherLastName].filter(Boolean).join(" ") || undefined,
      motherName: [allFamilyDetails.motherFirstName, allFamilyDetails.motherLastName].filter(Boolean).join(" ") || undefined,
      spouseName: [allFamilyDetails.spouseFirstName, allFamilyDetails.spouseLastName].filter(Boolean).join(" ") || undefined,
      guardian: profileDetails.guardianName || undefined,
      guardianRelation: profileDetails.guardianRelation?.code || profileDetails.guardianRelation || undefined,
      caste: profileDetails.caste?.code || undefined,
      isSpeciallyAbled: profileDetails.speciallyAbled?.code === "Yes",
      isIdentityVerified: profileDetails.isIdentityVerified ?? member.isVerified ?? false,
      relationshipWithHead:
        String(profileDetails.relationshipWithHof?.code || profileDetails.relationshipWithHof || "")
          .toUpperCase()
          .replace(/\s+/g, "_") || undefined,
      photo: profileDetails.photo || undefined,
      ...(citizenDocuments.length > 0 && { documents: citizenDocuments }),
    };

    // --- member-level documents (ownerType-based per new contract) ---
    const memberDocuments = [
      profileDetails.birthProofFile?.fileStoreId && {
        ownerType: "DOB_PROOF",
        documentType: profileDetails.birthProofType?.code,
        filestoreId: profileDetails.birthProofFile.fileStoreId,
        active: true,
        ...(profileDetails.birthProofMetadata && { additionalDetails: profileDetails.birthProofMetadata }),
      },
      profileDetails.identityProofFile?.fileStoreId && {
        ownerType: "IDENTITY_PROOF",
        documentType: profileDetails.identityProofType?.code,
        filestoreId: profileDetails.identityProofFile.fileStoreId,
        active: true,
      },
      profileDetails.casteProof?.fileStoreId && {
        ownerType: "CASTE_PROOF",
        documentType: profileDetails.casteProofType?.code,
        filestoreId: profileDetails.casteProof.fileStoreId,
        active: true,
      },
      profileDetails.disabilityProof?.fileStoreId && {
        ownerType: "DISABILITY_PROOF",
        documentType: profileDetails.disabilityProofType?.code,
        filestoreId: profileDetails.disabilityProof.fileStoreId,
        active: true,
      },
      profileDetails.voterProofFile?.fileStoreId && {
        ownerType: "VOTER_ID",
        documentType: profileDetails.voterProofType?.code,
        filestoreId: profileDetails.voterProofFile.fileStoreId,
        active: true,
      },
      allFamilyDetails.divorceCertificate?.fileStoreId && {
        ownerType: "DIVYANG_CERT",
        documentType: "DIVYANG_CERT",
        filestoreId: allFamilyDetails.divorceCertificate.fileStoreId,
        active: true,
      },
    ].filter(Boolean);

    // --- incomes (key: incomeSource → sourceOfIncome) ---
    const incomes = buildIncomePayloadList(incomeDetails, { uppercaseValues: false, defaultVerified: false });

    // --- vehicles ---
    let vehicles;
    if (vehicleDetails?.hasVehicle === "Yes") {
      const list =
        Array.isArray(vehicleDetails.vehicleList) && vehicleDetails.vehicleList.length > 0
          ? vehicleDetails.vehicleList
          : vehicleDetails.vehicleNo
            ? [vehicleDetails]
            : [];
      vehicles = list.map((veh) => ({
        vehicleNumber: veh.vehicleNo,
        purchaseDate: veh.purchaseYear || undefined,
        vehicleType: (veh.vehicleType?.code || veh.vehicleType?.name || veh.vehicleType || "").toUpperCase().replace(/\s+/g, "_"),
        makerModel: veh.makerModel || undefined,
        category: veh.vehicleCategory?.code || veh.vehicleCategory || undefined,
        fuelType: veh.fuelType?.code || veh.fuelType || undefined,
        isVerified: veh.vehicleNoValidated || true,
        validationSource: veh.validationSource || "VAHAN",
        ...(veh.uploadedRCFile && {
          rcDocument: {
            documentType: "RC_CERTIFICATE",
            filestoreId: veh.uploadedRCFile,
            fileName: "RC_CERTIFICATE",
            referenceType: "VEHICLE",
            active: true,
          },
        }),
      }));
    }

    // --- properties ---
    let properties;
    const portfolio = propertyDetails.propertiesPortfolio;
    if (Array.isArray(portfolio) && portfolio.length > 0) {
      properties = portfolio.map((entry) => {
        const propertyOwners = [{ ownerType: "INDIVIDUAL", userUuid: member.userUuid, active: true }];
        if (entry.ownershipType === "JOINT" && entry.ownerName) {
          propertyOwners.push({ ownerType: "INDIVIDUAL", ownerName: entry.ownerName, ownerMobile: entry.ownerMobile, active: true });
        }
        if (entry.localityType === "RURAL") {
          return {
            localityType: "RURAL",
            ownershipType: getPropertyOwnershipType(entry.ownershipType),
            declarationConfirmed: true,
            ruralPropertyDetail: {
              gramPanchayat: entry.gramPanchayat?.name || entry.gramPanchayat,
              villageName: entry.village?.name || entry.village,
              wardNumber: entry.ward?.name || entry.ward,
              propertyAddress: entry.propertyAddress,
              propertyType: entry.propertyType?.code || entry.propertyType,
              propertyUsage: entry.propertyUsage?.code || entry.propertyUsage,
              surveyNumber: entry.surveyNumber,
              ruralPropertyId: entry.ruralPropertyId || undefined,
            },
            owners: propertyOwners,
            ...(entry.propertyDocument?.fileStoreId && {
              document: {
                documentType: entry.documentType?.code || "PROPERTY_ADDRESS_PROOF",
                filestoreId: entry.propertyDocument.fileStoreId,
                fileName: entry.propertyDocument.name,
                referenceType: "PROPERTY",
                active: true,
              },
            }),
          };
        }
        return {
          localityType: "URBAN",
          ownershipType: "INDIVIDUAL",
          declarationConfirmed: true,
          ...(entry.consentToken && { consentToken: entry.consentToken }),
          urbanPropertyDetail: {
            upyogPropertyId: entry.propertyId,
            propertyTaxAmount: entry.propertyTaxAmount || 0,
            urbanAddress: entry.propertyAddress,
          },
          owners: [{ ownerType: "INDIVIDUAL", userUuid: member.userUuid, active: true }],
        };
      });
    }

    // --- agricultureLandDetails (locatedInState — correct Swagger key) ---
    const agricultureLandDetails = buildAgricultureLandDetails(otherDetails);

    // --- educationalDetails ---
    const educationalDetails = otherDetails.highestEducation
      ? [
          {
            educationQualification: otherDetails.highestEducation?.code,
            passingYear: otherDetails.passingYear?.code || undefined,
          },
        ]
      : undefined;

    // --- bankDetails (accountHolderName from member name) ---
    const bankDetails =
      otherDetails.hasBankAccount?.code === "YES" && otherDetails.bankAccountNumber
        ? [
            {
              accountNo: otherDetails.bankAccountNumber,
              bankName: otherDetails.bankName || undefined,
              ifscCode: otherDetails.ifscCode || undefined,
              bankBranchName: otherDetails.branchName || undefined,
              accountHolderName: otherDetails.accountHolderName|| undefined,
            },
          ]
        : undefined;

    // --- pobDetails (village for rural birth) ---
    const pobDetails = profileDetails.birthLocation
      ? [
          {
            areaType: (profileDetails.birthLocation?.code || "").toUpperCase(),
            city: profileDetails.birthCity?.name || profileDetails.birthCity?.label || undefined,
            locality: profileDetails.birthLocality?.name || profileDetails.birthLocality?.label || undefined,
            village: profileDetails.birthVillage?.name || undefined,
          },
        ]
      : undefined;

    // --- relationDetails ---
    const relationDetails = [];
    if (allFamilyDetails.fatherAlive !== null && allFamilyDetails.fatherAlive !== undefined) {
      const fatherAlive = allFamilyDetails.fatherAlive?.code === "YES";
      relationDetails.push({
        relationType: "FATHER",
        isAlive: fatherAlive,
        firstName: allFamilyDetails.fatherFirstName || undefined,
        lastName: allFamilyDetails.fatherLastName || undefined,
        ...(fatherAlive
          ? { aadhaarNumber: allFamilyDetails.fatherAadhaar || undefined }
          : {
              deathDate: allFamilyDetails.fatherDeathDate || undefined,
              deathCertificateFilestoreId:
                allFamilyDetails.fatherDeathCertificate?.fileStoreId ||
                allFamilyDetails.fatherDeathCertificate ||
                undefined,
            }),
      });
    }
    if (allFamilyDetails.motherAlive !== null && allFamilyDetails.motherAlive !== undefined) {
      const motherAlive = allFamilyDetails.motherAlive?.code === "YES";
      relationDetails.push({
        relationType: "MOTHER",
        isAlive: motherAlive,
        firstName: allFamilyDetails.motherFirstName || undefined,
        lastName: allFamilyDetails.motherLastName || undefined,
        ...(motherAlive
          ? { aadhaarNumber: allFamilyDetails.motherAadhaar || undefined }
          : {
              deathDate: allFamilyDetails.motherDeathDate || undefined,
              deathCertificateFilestoreId:
                allFamilyDetails.motherDeathCertificate?.fileStoreId ||
                allFamilyDetails.motherDeathCertificate ||
                undefined,
            }),
      });
    }
    if (allFamilyDetails.maritalStatus?.code === "MARRIED" && allFamilyDetails.spouseAlive != null) {
      const spouseAlive = allFamilyDetails.spouseAlive?.code === "YES";
      relationDetails.push({
        relationType: "SPOUSE",
        isAlive: spouseAlive,
        firstName: allFamilyDetails.spouseFirstName || undefined,
        lastName: allFamilyDetails.spouseLastName || undefined,
        ...(spouseAlive
          ? { aadhaarNumber: allFamilyDetails.spouseAadhaar || undefined }
          : {
              deathDate: allFamilyDetails.spouseDeathDate || undefined,
              deathCertificateFilestoreId:
                allFamilyDetails.spouseDeathCertificate?.fileStoreId ||
                allFamilyDetails.spouseDeathCertificate ||
                undefined,
            }),
      });
    }

    // --- voter & divyang fields ---
    const isVoterEnrolled = profileDetails.voterEnrolled?.code === "YES";
    const isDivyang = profileDetails.speciallyAbled?.code === "Yes";
    const maritalStatus = allFamilyDetails.maritalStatus?.code || undefined;

    return {
      userUuid: member.userUuid,
      name: memberName,
      mobileNumber: member.mobileNumber || profileDetails.mobileNumber,
      gender: profileDetails.gender?.code || profileDetails.gender || member.gender,
      dob: toEpoch(profileDetails.dob),
      photo: profileDetails.photo || undefined,
      relationshipWithHead:
        String(member.relationshipWithHead || profileDetails.relationshipWithHof?.code || "")
          .toUpperCase()
          .replace(/\s+/g, "_") || undefined,
      isHead: member.userUuid === finalHeadUuid,
      isVerified: member.isVerified ?? true,
      active: true,
      consentToken: member.consentToken || profileDetails.consentToken || undefined,
      consentDate: member.consentDate || profileDetails.consentDate || undefined,
      effectiveFrom: member.effectiveFrom || profileDetails.effectiveFrom || undefined,
      ...(otherDetails.agricultureLocalityType?.code && {
        additionalDetails: {
          ...(member.additionalDetails || {}),
          agricultureLocalityType: otherDetails.agricultureLocalityType.code,
        },
      }),
      residingInIndia: true,
      maritalStatus,
      isVoterInState: isVoterEnrolled,
      ...(isVoterEnrolled && {
        voterIdNumber: profileDetails.voterIdNumber || undefined,
        voterIdDocFilestoreId: profileDetails.voterProofFile?.fileStoreId || undefined,
        voterElectoralRegistrationOfficer: profileDetails.voterEro || undefined,
      }),
      isDivyang,
      ...(isDivyang && {
        divyangStatus: profileDetails.divyangStatus?.code || undefined,
        divyangType: profileDetails.disabilityType?.code  || undefined,
        divyangPercentage: profileDetails.disabilityPercentage ? Number(profileDetails.disabilityPercentage) : undefined,
        divyangDocFilestoreId: profileDetails.disabilityProof?.fileStoreId || undefined,
        divyangCertificateIssuedBy: profileDetails.disabilityIssuer?.code || undefined,
        divyangCertificateValidity: profileDetails.disabilityValidUntil || undefined,
      }),
      citizenDetails,
      ...(memberDocuments.length > 0 && { documents: memberDocuments }),
      ...(bankDetails && { bankDetails }),
      ...(agricultureLandDetails && { agricultureLandDetails }),
      ...(educationalDetails && { educationalDetails }),
      ...(pobDetails && { pobDetails }),
      ...(relationDetails.length > 0 && { relationDetails }),
      ...(incomes && { incomes }),
      ...(vehicles && { vehicles }),
      ...(properties && { properties }),
    };
  });

  return {
    Family: {
      tenantId,
      headUserUuid: finalHeadUuid,
      headName: headMember?.name || headProfile.name,
      category,
      occupation,
      familySource: "CITIZEN_PORTAL",
      familyAddressPropertyId,
      ...(familyAddressDetails && { addressDetails: familyAddressDetails }),
      members: finalMembers,
      workflow: {
        action: "APPLY",
        businessService: "family-service",
        comments: "",
        assignes: [],
      },
    },
  };
};



// Maps and standardizes the Aadhaar OTP verification response into a verified member object
export const buildVerifiedMemberInfo = ({ response = {}, cleanAadhaar = "" }) => {
  const demographics = response?.demographics || {};
  const mobile = demographics?.mobileNumber || response?.mobileNumber;
  return {
    ...response,
    userUuid: response?.userUuid || response?.uuid,
    uuid: response?.userUuid || response?.uuid,
    message: response?.message || "Aadhaar verified successfully",
    maskedAadhaar: response?.maskedAadhaar || (cleanAadhaar ? `XXXXXXXX${cleanAadhaar.slice(-4)}` : "NA"),
    name: demographics?.name || response?.name,
    dob: demographics?.dob || response?.dob,
    gender: demographics?.gender || response?.gender,
    mobileNumber: mobile,
    demographics: {
      ...demographics,
      name: demographics?.name || response?.name,
      dob: demographics?.dob || response?.dob,
      gender: demographics?.gender || response?.gender,
      mobileNumber: mobile,
    },
  };
};




/**
 * Builds the Join Family API payload matching the updated /family/v1/member/_join contract.
 * Standardizes applicant's personal, property, income, and vehicle details into the backend contract.
 *
 * @param {Object} params
 * @param {string} params.familyId - The target family ID to join
 * @param {string} params.tenantId - Tenant identifier (e.g. pg.citya)
 * @param {string} params.applicantUserUuid - Applicant's user UUID
 * @param {Object} params.verifiedData - Verified data from OTP response (txnId / consentToken)
 * @param {Object} params.applicantParams - Form data from Family_Details session cache
 * @param {string} params.relationshipCode - Selected relationship with HOF (e.g. SON)
 * @param {Object} [params.user] - Logged in profile user fallback
 * @returns {Object} Final payload for joinFamily API
 */
export const buildJoinFamilyPayload = ({
  familyId,
  tenantId,
  applicantUserUuid,
  verifiedData = {},
  applicantParams = {},
  relationshipCode,
  user,
  selfAttestedFileStoreId,
}) => {
  const profileDetails = applicantParams.profileDetails || {};
  const propertyDetails = applicantParams.property || {};
  const incomeDetails = applicantParams.income || {};
  const vehicleDetails = applicantParams.vehicles || {};
  const otherDetails = applicantParams.otherDetails || {};
  const allFamilyDetails = applicantParams.allFamilyDetails || {};

  const effectiveUuid = applicantUserUuid || user?.uuid || Digit.UserService.getUser()?.info?.uuid;
  const birthProofMetadata = getBirthProofMetadataPayload(profileDetails.birthProofMetadata);

  // 1. Citizen Documents
  const citizenDocuments = [
    profileDetails.identityProofFile?.fileStoreId && {
      documentType: profileDetails.identityProofType?.code || "AADHAAR",
      filestoreId: profileDetails.identityProofFile.fileStoreId,
      fileName: profileDetails.identityProofFile.name,
      referenceType: "CITIZEN_PROFILE",
      active: true,
    },
    profileDetails.birthProofFile?.fileStoreId && {
      documentType: profileDetails.birthProofType?.code,
      filestoreId: profileDetails.birthProofFile.fileStoreId,
      fileName: profileDetails.birthProofFile.name,
      referenceType: "CITIZEN_PROFILE",
      active: true,
    },
    profileDetails.casteProof?.fileStoreId && {
      documentType: profileDetails.casteProofType?.code,
      filestoreId: profileDetails.casteProof.fileStoreId,
      fileName: profileDetails.casteProof.name,
      referenceType: "CITIZEN_PROFILE",
      active: true,
    },
    profileDetails.disabilityProof?.fileStoreId && {
      documentType: profileDetails.disabilityProofType?.code,
      filestoreId: profileDetails.disabilityProof.fileStoreId,
      fileName: profileDetails.disabilityProof.name,
      referenceType: "CITIZEN_PROFILE",
      active: true,
    },
  ].filter(Boolean);

  // 2. Citizen Details (top-level + inside member)
  const citizenDetails = {
    uuid: effectiveUuid,
    userName: profileDetails.mobileNumber || user?.mobileNumber || user?.userName,
    name: profileDetails.name || user?.name,
    mobileNumber: profileDetails.mobileNumber || user?.mobileNumber,
    gender: (profileDetails.gender?.code || profileDetails.gender?.value || profileDetails.gender || user?.gender || "").toUpperCase(),
    dob: toEpoch(profileDetails.dob || user?.dob),
    photo: profileDetails.photo || user?.photo || undefined,
    emailId: profileDetails.emailId || user?.emailId || undefined,
    alternateMobileNumber: profileDetails.altContactNumber || user?.altContactNumber || undefined,
    fatherName: [allFamilyDetails.fatherFirstName, allFamilyDetails.fatherLastName].filter(Boolean).join(" ") || undefined,
    motherName: [allFamilyDetails.motherFirstName, allFamilyDetails.motherLastName].filter(Boolean).join(" ") || undefined,
    spouseName: [allFamilyDetails.spouseFirstName, allFamilyDetails.spouseLastName].filter(Boolean).join(" ") || undefined,
    guardian: profileDetails.guardianName || undefined,
    guardianRelation: profileDetails.guardianRelation?.code || profileDetails.guardianRelation || undefined,
    caste: (profileDetails.caste?.code || profileDetails.caste?.name || profileDetails.caste || "").toUpperCase() || undefined,
    isSpeciallyAbled: profileDetails.speciallyAbled?.code === "Yes" || profileDetails.isSpeciallyAbled === true,
    isIdentityVerified: verifiedData?.isIdentityVerified ?? false,
    relationshipWithHead: relationshipCode,
    tenantId,
    familyId,
    ...(Object.keys(birthProofMetadata).length > 0 && { birthProofMetadata }),
    ...(citizenDocuments.length > 0 && { documents: citizenDocuments }),
    addresses: {},
  };

  // 3. Properties Array
  let properties = [];
  const portfolio = propertyDetails.propertiesPortfolio;

  if (Array.isArray(portfolio) && portfolio.length > 0) {
    properties = portfolio.map((entry) => {
      const ownerType = entry.ownershipType === "JOINT" ? "JOINT_OWNER" : "INDIVIDUAL";
      const baseOwners = [{ userUuid: effectiveUuid, ownerType, active: true }];
      const docPayload = entry.propertyDocument?.fileStoreId
        ? {
            document: {
              documentType: entry.documentType?.code || "PROPERTY_ADDRESS_PROOF",
              filestoreId: entry.propertyDocument.fileStoreId,
              fileName: entry.propertyDocument.name,
              referenceType: "PROPERTY",
              active: true,
            },
          }
        : {};

      if (entry.localityType === "RURAL") {
        return {
          localityType: "RURAL",
          ownershipType: entry.ownershipType || "INDIVIDUAL",
          declarationConfirmed: true,
          ruralPropertyDetail: {
            gramPanchayat: entry.gramPanchayat?.name || entry.gramPanchayat,
            villageName: entry.village?.name || entry.village,
            wardNumber: entry.ward?.name || entry.ward || undefined,
            propertyAddress: entry.propertyAddress,
            propertyType: entry.propertyType?.code || entry.propertyType,
            propertyUsage: entry.propertyUsage?.code || entry.propertyUsage,
            surveyNumber: entry.surveyNumber || entry.khasraNumber || undefined,
            ruralPropertyId: entry.ruralPropertyId || undefined,
            userUuid: effectiveUuid,
            tenantId,
          },
          owners: baseOwners,
          ...docPayload,
        };
      }

      return {
        localityType: "URBAN",
        ownershipType: entry.ownershipType || "INDIVIDUAL",
        declarationConfirmed: true,
        ...(entry.consentToken && { consentToken: entry.consentToken }),
        urbanPropertyDetail: {
          upyogPropertyId: entry.propertyId,
          propertyTaxAmount: entry.propertyTaxAmount || 0,
          urbanAddress: entry.propertyAddress,
          userUuid: effectiveUuid,
          tenantId,
        },
        owners: [{ userUuid: effectiveUuid, ownerType: "INDIVIDUAL", active: true }],
        ...docPayload,
      };
    });
  } else if (propertyDetails.localityType) {
    const ownerType = propertyDetails.ownershipType === "JOINT" ? "JOINT_OWNER" : "INDIVIDUAL";
    const docPayload = propertyDetails.propertyDocument?.fileStoreId
      ? {
          document: {
            documentType: propertyDetails.documentType?.code || "PROPERTY_ADDRESS_PROOF",
            filestoreId: propertyDetails.propertyDocument.fileStoreId,
            fileName: propertyDetails.propertyDocument.name,
            referenceType: "PROPERTY",
            active: true,
          },
        }
      : {};

    if (propertyDetails.localityType === "RURAL") {
      properties.push({
        localityType: "RURAL",
        ownershipType: propertyDetails.ownershipType || "INDIVIDUAL",
        declarationConfirmed: true,
        ruralPropertyDetail: {
          gramPanchayat: propertyDetails.gramPanchayat?.name || propertyDetails.gramPanchayat,
          villageName: propertyDetails.village?.name || propertyDetails.village,
          wardNumber: propertyDetails.ward?.name || propertyDetails.ward || undefined,
          propertyAddress: propertyDetails.propertyAddress,
          propertyType: propertyDetails.propertyType?.code || propertyDetails.propertyType,
          propertyUsage: propertyDetails.propertyUsage?.code || propertyDetails.propertyUsage,
          surveyNumber: propertyDetails.surveyNumber || propertyDetails.khasraNumber || undefined,
          ruralPropertyId: propertyDetails.ruralPropertyId || undefined,
          userUuid: effectiveUuid,
          tenantId,
        },
        owners: [{ userUuid: effectiveUuid, ownerType, active: true }],
        ...docPayload,
      });
    } else {
      properties.push({
        localityType: "URBAN",
        ownershipType: propertyDetails.ownershipType || "INDIVIDUAL",
        declarationConfirmed: true,
        ...(propertyDetails.consentToken && { consentToken: propertyDetails.consentToken }),
        urbanPropertyDetail: {
          upyogPropertyId: propertyDetails.propertyId,
          propertyTaxAmount: propertyDetails.propertyTaxAmount || 0,
          urbanAddress: propertyDetails.propertyAddress,
          userUuid: effectiveUuid,
          tenantId,
        },
        owners: [{ userUuid: effectiveUuid, ownerType: "INDIVIDUAL", active: true }],
        ...docPayload,
      });
    }
  }

  // 4. Incomes
  const incomes = buildIncomePayloadList(incomeDetails, { uppercaseValues: true, defaultVerified: false });

  // 5. Vehicles
  let vehicles = [];
  if (vehicleDetails?.hasVehicle === "Yes" || vehicleDetails?.vehicleNo) {
    const list =
      Array.isArray(vehicleDetails.vehicleList) && vehicleDetails.vehicleList.length > 0
        ? vehicleDetails.vehicleList
        : vehicleDetails.vehicleNo
          ? [vehicleDetails]
          : [];

    vehicles = list.map((veh) => ({
      vehicleNumber: veh.vehicleNo,
      purchaseDate: veh.purchaseYear || undefined,
      isVerified: veh.vehicleNoValidated || true,
      validationSource: veh.validationSource || "VAHAN",
      vehicleType: (veh.vehicleType?.code || veh.vehicleType?.name || veh.vehicleType || "").toUpperCase().replace(/\s+/g, "_"),
      makerModel: veh.makerModel || undefined,
      fuelType: veh.fuelType?.code || veh.fuelType || undefined,
      category: veh.vehicleCategory?.code || veh.vehicleCategory || undefined,
      userUuid: effectiveUuid,
      tenantId,
      ...(veh.uploadedRCFile && {
        rcDocument: {
          documentType: "RC_CERTIFICATE",
          filestoreId: veh.uploadedRCFile,
          fileName: "RC_CERTIFICATE",
          referenceType: "VEHICLE",
          active: true,
        },
      }),
    }));
  }

  // 6. Bank Details
  const bankDetails =
    otherDetails.hasBankAccount?.code === "YES" && otherDetails.bankAccountNumber
      ? [
          {
            accountNo: otherDetails.bankAccountNumber,
            ifscCode: otherDetails.ifscCode || undefined,
            bankName: otherDetails.bankName || undefined,
            bankBranchName: otherDetails.branchName || undefined,
            accountHolderName: otherDetails.accountHolderName || undefined,
          },
        ]
      : undefined;

  // 7. Agriculture Land Details
  const agricultureLandDetails = buildAgricultureLandDetails(otherDetails);

  // 8. Educational Details
  const educationalDetails = otherDetails.highestEducation
    ? [
        {
          educationQualification: otherDetails.highestEducation?.code,
          passingYear: otherDetails.passingYear?.code || undefined,
        },
      ]
    : undefined;

  // 9. POB Details
  const pobDetails = profileDetails.birthLocation
    ? [
        {
          areaType: (profileDetails.birthLocation?.code || "").toUpperCase(),
          city: profileDetails.birthCity?.name || profileDetails.birthCity?.label || undefined,
          district: profileDetails.birthDistrict?.name || profileDetails.birthDistrict?.label || undefined,
          locality: profileDetails.birthLocality?.name || profileDetails.birthLocality?.label || undefined,
          village: profileDetails.birthVillage?.name || undefined,
          residingInStateSince: profileDetails.residingInStateSince || undefined,
        },
      ]
    : undefined;

  // 10. Relation Details
  const relationDetails = [];
  if (allFamilyDetails.fatherAlive != null) {
    const fatherAlive = allFamilyDetails.fatherAlive?.code === "YES";
    relationDetails.push({
      relationType: "FATHER",
      isAlive: fatherAlive,
      firstName: allFamilyDetails.fatherFirstName || undefined,
      lastName: allFamilyDetails.fatherLastName || undefined,
      ...(fatherAlive
        ? { aadhaarNumber: allFamilyDetails.fatherAadhaar || undefined }
        : {
            deathDate: allFamilyDetails.fatherDeathDate || undefined,
            deathCertificateFilestoreId:
              allFamilyDetails.fatherDeathCertificate?.fileStoreId ||
              allFamilyDetails.fatherDeathCertificate ||
              undefined,
          }),
    });
  }
  if (allFamilyDetails.motherAlive != null) {
    const motherAlive = allFamilyDetails.motherAlive?.code === "YES";
    relationDetails.push({
      relationType: "MOTHER",
      isAlive: motherAlive,
      firstName: allFamilyDetails.motherFirstName || undefined,
      lastName: allFamilyDetails.motherLastName || undefined,
      ...(motherAlive
        ? { aadhaarNumber: allFamilyDetails.motherAadhaar || undefined }
        : {
            deathDate: allFamilyDetails.motherDeathDate || undefined,
            deathCertificateFilestoreId:
              allFamilyDetails.motherDeathCertificate?.fileStoreId ||
              allFamilyDetails.motherDeathCertificate ||
              undefined,
          }),
    });
  }
  if (allFamilyDetails.maritalStatus?.code === "MARRIED" && allFamilyDetails.spouseAlive != null) {
    const spouseAlive = allFamilyDetails.spouseAlive?.code === "YES";
    relationDetails.push({
      relationType: "SPOUSE",
      isAlive: spouseAlive,
      firstName: allFamilyDetails.spouseFirstName || undefined,
      lastName: allFamilyDetails.spouseLastName || undefined,
      ...(spouseAlive
        ? { aadhaarNumber: allFamilyDetails.spouseAadhaar || undefined }
        : {
            deathDate: allFamilyDetails.spouseDeathDate || undefined,
            deathCertificateFilestoreId:
              allFamilyDetails.spouseDeathCertificate?.fileStoreId ||
              allFamilyDetails.spouseDeathCertificate ||
              undefined,
          }),
    });
  }

  // 11. Member-level Documents
  const memberDocuments = [
    profileDetails.birthProofFile?.fileStoreId && {
      ownerType: "DOB_PROOF",
      documentType: profileDetails.birthProofType?.code,
      filestoreId: profileDetails.birthProofFile.fileStoreId,
      active: true,
      ...(profileDetails.birthProofMetadata && { additionalDetails: profileDetails.birthProofMetadata }),
    },
    profileDetails.identityProofFile?.fileStoreId && {
      ownerType: "IDENTITY_PROOF",
      documentType: profileDetails.identityProofType?.code || "AADHAAR",
      filestoreId: profileDetails.identityProofFile.fileStoreId,
      active: true,
    },
    profileDetails.casteProof?.fileStoreId && {
      ownerType: "CASTE_PROOF",
      documentType: profileDetails.casteProofType?.code,
      filestoreId: profileDetails.casteProof.fileStoreId,
      active: true,
    },
    profileDetails.disabilityProof?.fileStoreId && {
      ownerType: "DISABILITY_PROOF",
      documentType: profileDetails.disabilityProofType?.code,
      filestoreId: profileDetails.disabilityProof.fileStoreId,
      active: true,
    },
    profileDetails.voterProofFile?.fileStoreId && {
      ownerType: "VOTER_ID",
      documentType: profileDetails.voterProofType?.code,
      filestoreId: profileDetails.voterProofFile.fileStoreId,
      active: true,
    },
    allFamilyDetails.divorceCertificate?.fileStoreId && {
      ownerType: "DIVYANG_CERT",
      documentType: "DIVYANG_CERT",
      filestoreId: allFamilyDetails.divorceCertificate.fileStoreId,
      active: true,
    },
  ].filter(Boolean);

  // 12. Voter & Divyang flags
  const isVoterEnrolled = profileDetails.voterEnrolled?.code === "YES";
  const isDivyang = profileDetails.speciallyAbled?.code === "Yes";
  const maritalStatus = allFamilyDetails.maritalStatus?.code || undefined;

  // 13. Member object (new contract — all member data nested here)
  const member = {
    userUuid: effectiveUuid,
    familyId,
    tenantId,
    name: profileDetails.name || user?.name,
    mobileNumber: profileDetails.mobileNumber || user?.mobileNumber,
    gender: (profileDetails.gender?.code || profileDetails.gender?.value || profileDetails.gender || user?.gender || "").toUpperCase(),
    dob: toEpoch(profileDetails.dob || user?.dob),
    photo: profileDetails.photo || user?.photo || undefined,
    relationshipWithHead: relationshipCode,
    isHead: false,
    isVerified: verifiedData?.isVerified ?? true,
    active: true,
    status: "ACTIVE",
    consentToken: verifiedData?.consentToken || undefined,
    consentDate: verifiedData?.consentDate || undefined,
    effectiveFrom: verifiedData?.effectiveFrom || undefined,
    ...(otherDetails.agricultureLocalityType?.code && {
      additionalDetails: {
        ...(verifiedData?.additionalDetails || {}),
        agricultureLocalityType: otherDetails.agricultureLocalityType.code,
      },
    }),
    residingInIndia: true,
    maritalStatus,
    isVoterInState: isVoterEnrolled,
    ...(isVoterEnrolled && {
      voterIdNumber: profileDetails.voterIdNumber || undefined,
      voterIdDocFilestoreId: profileDetails.voterProofFile?.fileStoreId || undefined,
      voterElectoralRegistrationOfficer: profileDetails.voterEro || undefined,
    }),
    isDivyang,
    ...(isDivyang && {
      divyangStatus: profileDetails.divyangStatus?.code || undefined,
      divyangType: profileDetails.disabilityType?.code || undefined,
      divyangPercentage: profileDetails.disabilityPercentage ? Number(profileDetails.disabilityPercentage) : undefined,
      divyangDocFilestoreId: profileDetails.disabilityProof?.fileStoreId || undefined,
      divyangCertificateIssuedBy: profileDetails.disabilityIssuer?.code || undefined,
      divyangCertificateValidity: profileDetails.disabilityValidUntil || undefined,
    }),
    citizenDetails,
    ...(properties.length > 0 && { properties }),
    ...(incomes && { incomes }),
    ...(vehicles.length > 0 && { vehicles }),
    ...(bankDetails && { bankDetails }),
    ...(agricultureLandDetails && { agricultureLandDetails }),
    ...(educationalDetails && { educationalDetails }),
    ...(pobDetails && { pobDetails }),
    ...(relationDetails.length > 0 && { relationDetails }),
    ...(memberDocuments.length > 0 && { documents: memberDocuments }),
  };

  return {
    familyId,
    tenantId,
    applicantUserUuid: effectiveUuid,
    userUuid: effectiveUuid,
    relationshipWithHead: relationshipCode,
    txnId: verifiedData?.txnId || undefined,
    member,
    ...(selfAttestedFileStoreId && {
      documents: [{
        ownerType: "FAMILY",
        tenantId,
        documentType: "SELF_ATTESTED_CERTIFICATE",
        filestoreId: selfAttestedFileStoreId,
        active: true,
      }],
    }),
    citizenDetails,
    ...(properties.length > 0 && { properties }),
    ...(incomes && { incomes }),
    ...(vehicles.length > 0 && { vehicles }),
  };
};