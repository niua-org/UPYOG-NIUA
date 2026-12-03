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
    const rawOcc = inc.occupation?.code || inc.occupation?.name || inc.occupation || "";
    const rawTaxType = inc.taxIdType?.code || inc.taxIdType?.name || inc.taxIdType || "";
    const incomeFileId = inc.incomeProofFile?.fileStoreId || inc.uploadedIncomeFile;
    const taxCode = inc.taxIdType?.code;

    return {
      occupation: uppercaseValues ? rawOcc.toUpperCase() : rawOcc,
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
 * Builds the Family Create API payload from familyDetails session data + staged members list
 * Property fields are read only from portfolio entries; noProperty suppresses the array.
 * The first property supplies the family address; rural addresses use their survey/khasra number when no property ID exists.
 * TODO - Need to Enhance this payload as lots of info is un-necessary
 * */
export const buildCreateFamilyPayload = ({ membersList, tenantId, selectedHeadUuid, familyDetails = {} }) => {
  const members = membersList || [];
  const finalHeadUuid = selectedHeadUuid || members[0]?.userUuid;
  const headMember = members.find((m) => m.userUuid === finalHeadUuid);
  const headMemberData = familyDetails[finalHeadUuid] || {};
  const headProfile = headMemberData.profileDetails || {};
  const headPropertyPortfolio = headMemberData.property?.propertiesPortfolio || [];

  // Derive family-level fields from head's session data
  const familyAddressPropertyId = getPropertyAddressId(headPropertyPortfolio[0] || headMemberData.property) || undefined;
  const category = headProfile.caste?.code || undefined;

  const finalMembers = members.map((member) => {
    const memberData = familyDetails[member.userUuid] || {};
    const profileDetails = memberData.profileDetails || {};
    const incomeDetails = memberData.income || {};
    const vehicleDetails = memberData.vehicles || {};
    const propertyDetails = memberData.property || {};
    const otherDetails = memberData.otherDetails || {};
    const allFamilyDetails = memberData.allFamilyDetails || {};

    // --- Citizen Documents ---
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
      profileDetails.voterProofFile?.fileStoreId && {
        documentType: profileDetails.voterProofType?.code,
        filestoreId: profileDetails.voterProofFile.fileStoreId,
        fileName: profileDetails.voterProofFile.name,
        referenceType: "CITIZEN_PROFILE",
        active: true,
      },
    ].filter(Boolean);

    // --- Citizen Details ---
    const citizenDetails = {
      uuid: member.userUuid,
      userName: profileDetails.mobileNumber || member.mobileNumber,
      name: profileDetails.name || member.name,
      gender: profileDetails.gender?.code || profileDetails.gender,
      dob: toEpoch(profileDetails.dob),
      mobileNumber: profileDetails.mobileNumber || member.mobileNumber,
      alternateMobileNumber: profileDetails.altContactNumber,
      emailId: profileDetails.emailId,
      occupation: profileDetails.occupation?.code || profileDetails.occupation?.name || profileDetails.occupation,
      fatherName: [allFamilyDetails.fatherFirstName, allFamilyDetails.fatherLastName].filter(Boolean).join(" "),
      motherName: [allFamilyDetails.motherFirstName, allFamilyDetails.motherLastName].filter(Boolean).join(" "),
      spouseName: [allFamilyDetails.spouseFirstName, allFamilyDetails.spouseLastName].filter(Boolean).join(" ") || undefined,
      guardian: profileDetails.guardianName,
      guardianRelation: profileDetails.guardianRelation?.code || profileDetails.guardianRelation,
      caste: profileDetails.caste?.code,
      isSpeciallyAbled: profileDetails.speciallyAbled?.code === "Yes",
      isIdentityVerified: profileDetails.isIdentityVerified ?? member.isVerified ?? false,
      relationshipWithHead:
        String(profileDetails.relationshipWithHof?.code || profileDetails.relationshipWithHof || "")
          .toUpperCase()
          .replace(/\s+/g, "_") || undefined,
      photo: profileDetails.photo || undefined,
      ...(citizenDocuments.length > 0 && { documents: citizenDocuments }),
    };

    // --- Income Details ---
    const income = buildIncomePayloadList(incomeDetails, {
      uppercaseValues: false,
      defaultVerified: false,
    });

    // --- Vehicle Details ---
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

    // --- Property Details ---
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

        // URBAN
        return {
          localityType: "URBAN",
          ownershipType: "INDIVIDUAL",
          declarationConfirmed: true,
          tenantId: entry.tenantId,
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

    // --- Member-level additionalDetails ---
    const agriculturePropertyDetails = otherDetails.ownsAgriculturalLand
      ? {
          ownsAgriculturalLand: otherDetails.ownsAgriculturalLand.code || otherDetails.ownsAgriculturalLand,
          landLocatedInState: otherDetails.landLocatedInState?.code || otherDetails.landLocatedInState,
          district: otherDetails.district?.code || otherDetails.district,
          blockTown: otherDetails.blockTown?.code || otherDetails.blockTown,
          wardVillage: otherDetails.wardVillage?.code || otherDetails.wardVillage,
          landUnit: otherDetails.landUnit?.code || otherDetails.landUnit,
        }
      : undefined;

    const memberAdditionalDetails =
      profileDetails.occupation ||
      profileDetails.educationLevel ||
      profileDetails.fatherAadhaar ||
      profileDetails.motherAadhaar ||
      profileDetails.birthLocation ||
      profileDetails.voterEnrolled ||
      agriculturePropertyDetails ||
      profileDetails.speciallyAbled?.code === "Yes" ||
      profileDetails.speciallyAbled?.code === "YES"
        ? {
            occupation: profileDetails.occupation?.code || profileDetails.occupation?.name || profileDetails.occupation,
            educationLevel: profileDetails.educationLevel?.code || profileDetails.educationLevel,
            firstName: profileDetails.firstName,
            lastName: profileDetails.lastName,
            fatherAadhaar: profileDetails.fatherAadhaar,
            fatherAlive: profileDetails.fatherAlive?.code,
            fatherDeathDate: profileDetails.fatherAlive?.code === "NO" ? profileDetails.fatherDeathDate : undefined,
            motherAadhaar: profileDetails.motherAadhaar,
            motherAlive: profileDetails.motherAlive?.code,
            motherDeathDate: profileDetails.motherAlive?.code === "NO" ? profileDetails.motherDeathDate : undefined,
            ...(String(profileDetails.relationshipWithHof?.code || profileDetails.relationshipWithHof || "").toUpperCase() === "SPOUSE" && {
              spouseAadhaar: profileDetails.spouseAadhaar,
              spouseIsFamilyMember: profileDetails.spouseIsFamilyMember?.code,
              spouseAlive: profileDetails.spouseAlive?.code,
              spouseDeathDate: profileDetails.spouseAlive?.code === "NO" ? profileDetails.spouseDeathDate : undefined,
            }),
            birthLocation: profileDetails.birthLocation?.code || profileDetails.birthLocation,
            birthCity: profileDetails.birthCity?.code || profileDetails.birthCity,
            birthLocality: profileDetails.birthLocality?.code || profileDetails.birthLocality,
            ...(String(profileDetails.birthLocation?.code || profileDetails.birthLocation).toUpperCase() === "RURAL" && {
              birthVillage: profileDetails.birthVillage?.code || profileDetails.birthVillage,
            }),
            birthProofMetadata: getBirthProofMetadataPayload(profileDetails.birthProofMetadata),
            disabilityType: profileDetails.speciallyAbled?.code === "Yes" || profileDetails.speciallyAbled?.code === "YES"
              ? profileDetails.disabilityType?.code
              : undefined,
            disabilityPercentage: profileDetails.speciallyAbled?.code === "Yes" || profileDetails.speciallyAbled?.code === "YES"
              ? Number(profileDetails.disabilityPercentage)
              : undefined,
            disabilityIssuer: profileDetails.speciallyAbled?.code === "Yes" || profileDetails.speciallyAbled?.code === "YES"
              ? profileDetails.disabilityIssuer
              : undefined,
            disabilityValidUntil: profileDetails.speciallyAbled?.code === "Yes" || profileDetails.speciallyAbled?.code === "YES"
              ? profileDetails.disabilityValidUntil
              : undefined,
            voterEnrolled: profileDetails.voterEnrolled?.code,
            voterIdNumber: profileDetails.voterEnrolled?.code === "YES" ? profileDetails.voterIdNumber : undefined,
            voterEro: profileDetails.voterEnrolled?.code === "YES" ? profileDetails.voterEro : undefined,
            agriculturePropertyDetails,
          }
        : undefined;

    return {
      userUuid: member.userUuid,
      name: member.name || profileDetails.name,
      mobileNumber: member.mobileNumber || profileDetails.mobileNumber,
      gender: profileDetails.gender?.code || profileDetails.gender || member.gender,
      dob: toEpoch(profileDetails.dob),
      photo: profileDetails.photo || undefined,
      relationshipWithHead: String(member.relationshipWithHead || profileDetails.relationshipWithHof?.code || "").toUpperCase().replace(/\s+/g, "_") || undefined,
      isHead: member.userUuid === finalHeadUuid,
      isVerified: member.isVerified ?? true,
      active: true,
      consentToken: member.consentToken || profileDetails.consentToken || undefined,
      consentDate: member.consentDate || profileDetails.consentDate || undefined,
      effectiveFrom: member.effectiveFrom || profileDetails.effectiveFrom || undefined,
      citizenDetails,
      ...(memberAdditionalDetails && { additionalDetails: memberAdditionalDetails }),
      ...(income && { income }),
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
      familySource: "CITIZEN_PORTAL",
      familyAddressPropertyId,
      members: finalMembers,
      workflow: {
        action: "APPLY",
        businessService: "family-service",
        comment: "",
        assignees: [],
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

  // 2. Citizen Details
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
    occupation: profileDetails.occupation?.code || profileDetails.occupation?.name || profileDetails.occupation,
    fatherName: profileDetails.fatherName || user?.fatherName || undefined,
    motherName: profileDetails.motherName || user?.motherName || undefined,
    spouseName: profileDetails.spouseName || user?.spouseName || undefined,
    fatherName: [allFamilyDetails.fatherFirstName, allFamilyDetails.fatherLastName].filter(Boolean).join(" "),
    motherName: [allFamilyDetails.motherFirstName, allFamilyDetails.motherLastName].filter(Boolean).join(" "),
    spouseName: [allFamilyDetails.spouseFirstName, allFamilyDetails.spouseLastName].filter(Boolean).join(" ") || undefined,
    caste: (profileDetails.caste?.code || profileDetails.caste?.name || profileDetails.caste || "").toUpperCase() || undefined,
    isSpeciallyAbled: profileDetails.speciallyAbled?.code === "Yes" || profileDetails.isSpeciallyAbled === true,
    ...(Object.keys(birthProofMetadata).length > 0 && { birthProofMetadata }),
    ...(citizenDocuments.length > 0 && { documents: citizenDocuments }),
    ...(otherDetails.ownsAgriculturalLand && {
      agriculturePropertyDetails: {
        ownsAgriculturalLand: otherDetails.ownsAgriculturalLand.code || otherDetails.ownsAgriculturalLand,
        landLocatedInState: otherDetails.landLocatedInState?.code || otherDetails.landLocatedInState,
        district: otherDetails.district?.code || otherDetails.district,
        blockTown: otherDetails.blockTown?.code || otherDetails.blockTown,
        wardVillage: otherDetails.wardVillage?.code || otherDetails.wardVillage,
        landUnit: otherDetails.landUnit?.code || otherDetails.landUnit,
      },
    }),
  };

  // 3. Properties Array
  let properties = [];
  const portfolio = propertyDetails.propertiesPortfolio;

  if (Array.isArray(portfolio) && portfolio.length > 0) {
    properties = portfolio.map((entry) => {
      const isRural = entry.localityType === "RURAL";
      const ownerType = entry.ownershipType === "JOINT" ? "JOINT_OWNER" : "INDIVIDUAL";

      if (isRural) {
        return {
          propertyId: entry.propertyId || undefined,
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
          },
          owners: [
            {
              userUuid: effectiveUuid,
              ownerType,
              active: true,
            },
          ],
          ...(entry.propertyDocument?.fileStoreId && {
            document: {
              documentType: entry.documentType?.code,
              filestoreId: entry.propertyDocument.fileStoreId,
              fileName: entry.propertyDocument.name,
              referenceType: "PROPERTY",
              active: true,
            },
          }),
        };
      }

      // Urban Property
      return {
        propertyId: entry.propertyId || undefined,
        localityType: "URBAN",
        ownershipType: entry.ownershipType || "INDIVIDUAL",
        declarationConfirmed: true,
        tenantId: entry.tenantId,
        ...(entry.consentToken && { consentToken: entry.consentToken }),
        urbanPropertyDetail: {
          upyogPropertyId: entry.propertyId,
          propertyTaxAmount: entry.propertyTaxAmount || 0,
          urbanAddress: entry.propertyAddress,
        },
        owners: [
          {
            userUuid: effectiveUuid,
            ownerType: "INDIVIDUAL",
            active: true,
          },
        ],
        ...(entry.propertyDocument?.fileStoreId && {
          document: {
            documentType: entry.documentType?.code,
            filestoreId: entry.propertyDocument.fileStoreId,
            fileName: entry.propertyDocument.name,
            referenceType: "PROPERTY",
            active: true,
          },
        }),
      };
    });
  } else if (propertyDetails.localityType) {
    // Single Property Form fallback
    const isRural = propertyDetails.localityType === "RURAL";
    const ownerType = propertyDetails.ownershipType === "JOINT" ? "JOINT_OWNER" : "INDIVIDUAL";

    if (isRural) {
      properties.push({
        propertyId: propertyDetails.propertyId || undefined,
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
        },
        owners: [
          {
            userUuid: effectiveUuid,
            ownerType,
            active: true,
          },
        ],
        ...(propertyDetails.propertyDocument?.fileStoreId && {
          document: {
            documentType: propertyDetails.documentType?.code,
            filestoreId: propertyDetails.propertyDocument.fileStoreId,
            fileName: propertyDetails.propertyDocument.name,
            referenceType: "PROPERTY",
            active: true,
          },
        }),
      });
    } else {
      properties.push({
        propertyId: propertyDetails.propertyId || undefined,
        localityType: "URBAN",
        ownershipType: propertyDetails.ownershipType || "INDIVIDUAL",
        declarationConfirmed: true,
        tenantId: propertyDetails.tenantId,
        ...(propertyDetails.consentToken && { consentToken: propertyDetails.consentToken }),
        urbanPropertyDetail: {
          upyogPropertyId: propertyDetails.propertyId,
          propertyTaxAmount: propertyDetails.propertyTaxAmount || 0,
          urbanAddress: propertyDetails.propertyAddress,
        },
        owners: [
          {
            userUuid: effectiveUuid,
            ownerType: "INDIVIDUAL",
            active: true,
          },
        ],
        ...(propertyDetails.propertyDocument?.fileStoreId && {
          document: {
            documentType: propertyDetails.documentType?.code,
            filestoreId: propertyDetails.propertyDocument.fileStoreId,
            fileName: propertyDetails.propertyDocument.name,
            referenceType: "PROPERTY",
            active: true,
          },
        }),
      });
    }
  }

  // 4. Income Array (single or multiple entries)
  const income = buildIncomePayloadList(incomeDetails, {
    uppercaseValues: true,
    defaultVerified: true,
  });

  // 5. Vehicles Array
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

  return {
    familyId,
    tenantId,
    applicantUserUuid: effectiveUuid,
    relationshipWithHead: relationshipCode,
    txnId: verifiedData?.txnId || verifiedData?.consentToken,
    citizenDetails,
    properties,
    ...(income && { income }),
    vehicles,
  };
};