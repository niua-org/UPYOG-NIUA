// Determines if the back button should be hidden based on the current URL matching screen paths in the config array.

import { useMemo } from "react";
import { CloseSvg } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * Determines if the back button should be hidden based on the current URL
 * matching screen paths in the config array.
 * 
 * @param {Array} config - Array of objects with `screenPath` keys to check against the current URL
 * @returns {boolean} - Returns true to hide the back button if a match is found; otherwise, false
 */
export const shouldHideBackButton = (config = []) => {
  return config.filter((key) => window.location.href.includes(key.screenPath)).length > 0;
};

/**
 * Checks if a value is not null, undefined, or empty string.
 * @param {string} value - The value to check
 * @returns {boolean} - True if the value is not null/undefined/empty
 */
export const checkForNotNull = (value = "") => {
  return value && value !== null && value !== undefined && value !== "";
};

/**
 * Returns the value if not null/undefined/empty, otherwise returns "NA".
 * @param {string} value - The value to check
 * @returns {string} - The original value or "NA"
 */
export const checkForNA = (value = "") => {
  return checkForNotNull(value) ? value : "NA";
};

/**
 * Replaces all occurrences of a substring in a string.
 * @param {string} str - The original string
 * @param {string} searcher - The substring to search for
 * @param {string} replaceWith - The replacement string
 * @returns {string} - The modified string with all occurrences replaced
 */
export const stringReplaceAll = (str = "", searcher = "", replaceWith = "") => {
  if (searcher === "") return str;

  while (str.includes(searcher)) {
    str = str.replace(searcher, replaceWith);
  }

  return str;
};

const extractCode = (val) => {
  if (val && typeof val === "object") return val.code || "";
  return val || "";
};

/**
 * Applicant Details — accepts data.owners[] or a single data.owner object.
 * Canonical person name field: applicantName.
 */
export const setApplicantDetails = (data) => {
  let owners = [];
  if (Array.isArray(data?.owners)) {
    owners = data.owners;
  } else if (data?.owner && typeof data.owner === "object" && !Array.isArray(data.owner)) {
    owners = [data.owner];
  }

  data.owners = owners.map((owner) => {
    const ownerFields = { ...(owner || {}) };
    delete ownerFields.updateUser;
    delete ownerFields.createUser;
    return {
      ...ownerFields,
      applicantName: owner?.applicantName || "",
      gender: extractCode(owner?.gender),
      relationShipType: extractCode(owner?.relationShipType),
      guardianName: owner?.guardianName || "",
    };
  });
  return data;
};

/**
 * Formats an address object into a single comma-separated string for display.
 * Prefers form addressLine1 / composed PT parts; does not alias addressline1 here.
 * @param {object} address
 * @param {function} t
 * @returns {string}
 */
export const formatPropertyAddress = (address = {}, t) => {
  if (!address || typeof address !== "object") return "";

  const addressLine1 = String(address?.addressLine1 ?? "").trim();
  if (addressLine1) return addressLine1;

  const fullAddress = String(address?.fullAddress ?? "").trim();
  if (fullAddress) return fullAddress;

  const houseNo = String(address?.houseNo ?? address?.doorNo ?? "").trim();
  const buildingName = String(address?.houseName ?? address?.buildingName ?? "").trim();
  const street = String(address?.streetName ?? address?.street ?? "").trim();
  const rawLocality = address?.locality;
  const locality = String(
    typeof rawLocality === "object" ? rawLocality?.code || "" : rawLocality ?? ""
  ).trim();
  const landmark = String(address?.landmark ?? "").trim();
  const rawCity = address?.city;
  const cityStr = String(typeof rawCity === "object" ? rawCity?.code ?? "" : rawCity ?? "").trim();
  const city = cityStr && !cityStr.includes(".") ? cityStr : "";
  const pincode = String(address?.pincode ?? "").trim();

  return [houseNo, buildingName, street, locality ? t(locality) : "", landmark, city, pincode].filter(Boolean).join(", ");
};

/**
 * Maps form address fields to backend propertyLocation (addressline1 / addressline2).
 */
export const setPropertyLocationDetails = (data, t) => {
  const gcpropertylocdetails = data?.gcpropertylocdetails || {};
  const address = data?.address || {};
  const addressLine1 = address?.fullAddress || address?.addressLine1 || formatPropertyAddress({ ...gcpropertylocdetails, ...address }, t);

  data.propertyLocation = {
    propertyId: gcpropertylocdetails?.propertyId,
    houseNo: address?.houseNo ?? gcpropertylocdetails?.houseNo,
    houseName: address?.houseName ?? gcpropertylocdetails?.houseName,
    streetName: address?.streetName ?? gcpropertylocdetails?.streetName,
    addressline1: addressLine1,
    addressline2: address?.addressLine2 ?? "",
    landmark: address?.landmark ?? gcpropertylocdetails?.landmark,
    city: extractCode(address?.city) || gcpropertylocdetails?.city,
    locality: extractCode(address?.locality) || gcpropertylocdetails?.locality,
    pincode: address?.pincode ?? gcpropertylocdetails?.pincode,
  };
  return data;
};

/**
 * Garbage Specification Details — dropdown objects reduced to .code at this boundary.
 */
export const setGarbageSpecificationDetails = (data) => {
  const gcspecifications = data?.gcspecifications || {};

  data.garbageSpecification = {
    oldGarbageNo: gcspecifications?.oldGarbageId || "",
    collectionType: extractCode(gcspecifications?.typeOfCollection),
    propertyType: extractCode(gcspecifications?.propertyOwnerType) || "OWNER",
    category: extractCode(gcspecifications?.category),
    subCategory: extractCode(gcspecifications?.subCategory),
    subCategoryType: extractCode(gcspecifications?.subCategoryType),
    no_of_units: Number(gcspecifications?.no_of_units) || 1,
    isInheritance: Boolean(gcspecifications?.isInheritance),
    specialCategory: extractCode(gcspecifications?.specialCategory),
  };
  return data;
};

/**
 * Document Details
 */
export const setDocumentsDetails = (data) => {
  const docs = data?.gcdocuments?.ownerDocuments || [];

  data.documents = docs.map((doc) => ({
    uuid: doc?.uuid,
    documentType: doc?.documentType,
    fileStoreId: doc?.fileStoreId,
    documentUid: doc?.documentUid || doc?.fileStoreId,
  }));
  return data;
};

/**
 * Main Payload Converter
 * Handles both Owner (master) and Tenant (child) applications in a single payload
 */
export const GCDataConvert = (data, t) => {
  data = setApplicantDetails(data);
  data = setPropertyLocationDetails(data, t);
  data = setGarbageSpecificationDetails(data);
  data = setDocumentsDetails(data);

  const specs = data?.gcspecifications || {};
  const typeCode = extractCode(specs?.typeOfCollection);
  const isMulti = multiUnits.includes(typeCode);
  const tenants = isMulti && specs?.occupancyType !== "FULL_OWNER" && Array.isArray(specs?.tenants) ? specs.tenants : [];
  const tenantDocsMap = data?.gcdocuments?.tenantDocuments || {};
  const tenantId = data?.tenantId || Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const existingOwnerApplication = data.gcpropertylocdetails.existingApplications.find(
    (app) => app.garbageSpecification.propertyType === "OWNER"
  );

  const ownerFloor = specs?.ownerFloor;
  const isOwnerNotOnFloor = ownerFloor === "NONE" || specs?.occupancyType === "FULLY_RENTED";
  const ownerFloorNo =
    isOwnerNotOnFloor || ownerFloor === undefined || ownerFloor === null || ownerFloor === ""
      ? null
      : String(ownerFloor);
  const ownerFloorList = ownerFloorNo ? ownerFloorNo.split(",").map((s) => s.trim()).filter(Boolean) : [];
  const ownerUnitCount = ownerFloorList.length > 0 ? ownerFloorList.length : 1;

  const ownersInfo = Array.isArray(data?.gcpropertylocdetails?.ownersInfo) ? data.gcpropertylocdetails.ownersInfo : [];
  const additionalDetail =
    ownersInfo.length > 1
      ? {
          coOwners: ownersInfo,
          ...(data?.gcpropertylocdetails?.ownershipCategory
            ? { ownershipCategory: data.gcpropertylocdetails.ownershipCategory }
            : {}),
        }
      : undefined;

  const sessionUser = Digit.UserService.getUser()?.info || {};
  const ownerUuid = sessionUser.type === "CITIZEN" ? sessionUser.uuid : undefined;

  const ownerApp = {
    tenantId,
    isOwner: true,
    ...(ownerUuid ? { ownerUuid } : {}),
    floorNo: ownerFloorNo,
    oldGarbageNo: data.garbageSpecification?.oldGarbageNo || undefined,
    propertyId: data?.propertyLocation?.propertyId,
    ownerDetails: data?.owners,
    propertyLocation: data.propertyLocation,
    ...(additionalDetail ? { additionalDetail } : {}),
    garbageSpecification: {
      ...data.garbageSpecification,
      no_of_units: ownerUnitCount,
      floorNo: ownerFloorNo,
      propertyType: "OWNER",
    },
    documents: data.documents,
    status: "APPLICATION_CREATED",
    workflow: {
      action: "APPLY",
    },
  };

  const tenantApps = tenants.map((tenant) => {
    const tFloorNo = String(tenant.floorNo);
    const tenantUnitCount = tFloorNo.split(",").map((floor) => floor.trim()).filter(Boolean).length;
    const rawDocs = tenant?.id ? (tenantDocsMap[tenant.id] || []) : [];
    const tDocs = rawDocs.map((doc) => ({
      uuid: doc?.uuid,
      documentType: doc?.documentType,
      fileStoreId: doc?.fileStoreId,
      documentUid: doc?.documentUid || doc?.fileStoreId,
    }));

    return {
      tenantId,
      isOwner: false,
      floorNo: tFloorNo,
      propertyId: data?.propertyLocation?.propertyId,
      ownerDetails: [
        {
          applicantName: tenant?.name || "",
          mobileNumber: tenant?.mobileNumber || "",
          emailId: tenant?.email || "",
          gender: extractCode(tenant?.gender),
          dateOfBirth: tenant?.dateOfBirth || "",
          guardianName: tenant?.guardianName || "",
          relationShipType: extractCode(tenant?.relationShipType),
          permanentAddress: tenant?.address || "",
          ...(tenant?.existingUser && tenant?.updateConsent ? { updateUser: true } : {}),
          ...(!tenant?.existingUser && tenant?.consent === "create" ? { createUser: Boolean(tenant.createConsent) } : {}),
        },
      ],
      propertyLocation: data.propertyLocation,
      garbageSpecification: {
        ...data.garbageSpecification,
        no_of_units: tenantUnitCount,
        floorNo: tFloorNo,
        propertyType: "TENANT",
        specialCategory: "NONE",
      },
      documents: tDocs,
      status: "APPLICATION_CREATED",
      workflow: {
        action: "APPLY",
      },
      ...(existingOwnerApplication ? { parentApplicationNo: existingOwnerApplication.applicationNo } : {}),
    };
  });

  return {
    garbageApplications: existingOwnerApplication ? tenantApps : [ownerApp, ...tenantApps],
  };
};

const mapMdmsStatusOptions = (list = [], t, i18nPrefix) =>
  (list || [])
    .filter((s) => s?.active !== false && s?.code)
    .map((s) => ({
      code: s.code,
      i18nKey: `${i18nPrefix}${s.code}`,
      value: t(`${i18nPrefix}${s.code}`),
      name: s.name || s.code,
    }));

/** Application / workflow status options — MDMS Garbage.ApplicationStatus → searchCriteria.status */
export const useGCStatusOptions = (t) => {
  const stateId = Digit.ULBService.getStateId();
  const { data: { ApplicationStatus = [] } = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Garbage",
    [{ name: "ApplicationStatus" }],
    { select: (data) => data?.Garbage || {} }
  );

  return useMemo(() => mapMdmsStatusOptions(ApplicationStatus, t, "GC_STATUS_"), [ApplicationStatus, t]);
};

/** Payment status options — MDMS Garbage.PaymentStatus → searchCriteria.paymentStatus */
export const useGCPaymentStatusOptions = (t) => {
  const stateId = Digit.ULBService.getStateId();
  const { data: { PaymentStatus = [] } = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Garbage",
    [{ name: "PaymentStatus" }],
    { select: (data) => data?.Garbage || {} }
  );

  return useMemo(() => mapMdmsStatusOptions(PaymentStatus, t, "GC_PAYMENT_"), [PaymentStatus, t]);
};

/** Connection status options — MDMS Garbage.ConnectionStatus → searchCriteria.connectionStatus */
export const useGCConnectionStatusOptions = (t) => {
  const stateId = Digit.ULBService.getStateId();
  const { data: { ConnectionStatus = [] } = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Garbage",
    [{ name: "ConnectionStatus" }],
    { select: (data) => data?.Garbage || {} }
  );

  return useMemo(() => mapMdmsStatusOptions(ConnectionStatus, t, "GC_STATUS_"), [ConnectionStatus, t]);
};

export const downloadGCReceipt = async (tenantId, payments) => {
  const paymentList = Array.isArray(payments) ? payments : [payments];
  let response;
  if (paymentList[0]?.fileStoreId) {
    response = { filestoreIds: [paymentList[0].fileStoreId] };
  } else {
    response = await Digit.PaymentService.generatePdf(tenantId, { Payments: paymentList }, "garbage-service-receipt");
  }
  const fileStore = await Digit.PaymentService.printReciept(tenantId, { fileStoreIds: response.filestoreIds[0] });
  window.open(fileStore[response.filestoreIds[0]], "_blank");
};

export const downloadGCAcknowledgement = async (application, tenants, t) => {
  const tenantInfo = tenants.find((tenant) => tenant.code === application.tenantId);
  const getGcAcknowledgementData = (await import("../getGcAcknowledgementData")).default;
  const ackData = await getGcAcknowledgementData({ garbageApplications: [application] }, tenantInfo, t);
  Digit.Utils.pdf.generate(ackData);
};

/** Maps one application person into a tenant card for the specifications step. */
const mapApplicantToTenantForm = (application, applicant = {}, t) => {
  const floor = application?.floorNo ?? application?.garbageSpecification?.floorNo ?? "";
  const loc = application?.propertyLocation || {};
  // API often omits ownerDetails.permanentAddress; build from propertyLocation like Application Details.
  const address = applicant?.permanentAddress || formatPropertyAddress(loc, t);
  return {
    id: application?.applicationNo || String(application?.id || ""),
    floorNo: floor === null || floor === undefined ? "" : String(floor),
    name: applicant?.applicantName || "",
    mobileNumber: applicant?.mobileNumber || "",
    email: applicant?.emailId || "",
    gender: applicant?.gender || "",
    dateOfBirth: formatOwnerDob(applicant?.dateOfBirth) || applicant?.dateOfBirth || "",
    guardianName: applicant?.guardianName || "",
    relationShipType: applicant?.relationShipType || "",
    address,
    existingUser: applicant?.mobileNumber ? { uuid: application?.tenantUuid || application?.ownerUuid } : null,
  };
};

/** Maps a garbage application from the API into wizard form values. */
export const GCApiToFormParams = (application, t) => {
  if (!application) return {};
  const applicant = application?.ownerDetails?.[0] || {};
  const loc = application?.propertyLocation || {};
  const spec = application?.garbageSpecification || {};
  const childApps = Array.isArray(application?.childGarbageApplications) ? application.childGarbageApplications : [];
  const rawFloor = application?.floorNo;
  const isOwnerNotResiding = rawFloor === null || rawFloor === undefined || rawFloor === "";
  const isMulti = multiUnits.includes(spec?.collectionType);
  const isTenantApp = String(spec?.propertyType || "").toUpperCase() === "TENANT";

  let occupancyType = "FULL_OWNER";
  if (isMulti) {
    if (isTenantApp || isOwnerNotResiding) {
      occupancyType = "FULLY_RENTED";
    } else if (childApps.length > 0) {
      occupancyType = "OWNER_AND_TENANTS";
    }
  }

  const wrapCode = (code, i18nPrefix = "") =>
    code ? { code, name: code, value: code, i18nKey: i18nPrefix ? `${i18nPrefix}${String(code).toUpperCase()}` : code } : "";

  let tenants = childApps.map((child) => mapApplicantToTenantForm(child, child?.ownerDetails?.[0] || {}, t));
  // Editing a tenant application: there are no children, so fill the tenant card from this application.
  if (isTenantApp && tenants.length === 0) {
    tenants = [mapApplicantToTenantForm(application, applicant, t)];
  }

  const tenantDocuments = {};
  childApps.forEach((child) => {
    const key = child?.applicationNo || String(child?.id || "");
    if (key) {
      tenantDocuments[key] = child?.documents || [];
    }
  });
  if (isTenantApp && application?.applicationNo) {
    tenantDocuments[application.applicationNo] = application?.documents || [];
  }

  const ownerDocs = isTenantApp ? [] : (application?.documents || []);
  const addressLine1 = loc?.addressline1 || "";
  const fullAddress = addressLine1 || formatPropertyAddress({
    addressLine1,
    houseNo: loc?.houseNo,
    houseName: loc?.houseName,
    streetName: loc?.streetName,
    locality: loc?.locality,
    landmark: loc?.landmark,
    city: loc?.city,
    pincode: loc?.pincode,
  }, t);

  return {
    gcpropertylocdetails: {
      propertyId: application?.propertyId || loc?.propertyId || "",
      existingApplications: [],
      fullAddress,
      houseNo: loc?.houseNo || "",
      houseName: loc?.houseName || "",
      streetName: loc?.streetName || "",
      addressline1: addressLine1,
      addressline2: loc?.addressline2 || "",
      landmark: loc?.landmark || "",
      city: loc?.city || "",
      cityName: loc?.city || "",
      locality: loc?.locality ? { code: loc.locality, name: loc.locality, label: loc.locality, i18nKey: loc.locality } : "",
      pincode: loc?.pincode || "",
      ownerInfo: {
        name: applicant?.applicantName || "",
        mobileNumber: applicant?.mobileNumber || "",
        altContactNumber: applicant?.alternateNumber || "",
        emailId: applicant?.emailId || "",
        gender: applicant?.gender || "",
        dateOfBirth: applicant?.dateOfBirth || "",
        fatherOrHusbandName: applicant?.guardianName || "",
        relationship: applicant?.relationShipType || "",
      },
    },
    owner: {
      applicantName: applicant?.applicantName || "",
      mobileNumber: applicant?.mobileNumber || "",
      alternateNumber: applicant?.alternateNumber || "",
      emailId: applicant?.emailId || "",
      dateOfBirth: formatOwnerDob(applicant?.dateOfBirth) || applicant?.dateOfBirth || "",
      guardianName: applicant?.guardianName || "",
      gender: wrapCode(applicant?.gender),
      relationShipType: wrapCode(applicant?.relationShipType, "COMMON_"),
    },
    address: {
      fullAddress,
      houseNo: loc?.houseNo || "",
      houseName: loc?.houseName || "",
      streetName: loc?.streetName || "",
      addressLine1: addressLine1,
      addressLine2: loc?.addressline2 || "",
      landmark: loc?.landmark || "",
      city: wrapCode(loc?.city || application?.tenantId),
      locality: wrapCode(loc?.locality),
      pincode: loc?.pincode ? String(loc.pincode) : "",
      addressType: { name: "Permanent", code: "PERMANENT", i18nKey: "COMMON_ADDRESS_TYPE_PERMANENT" },
    },
    gcspecifications: {
      oldGarbageId: spec?.oldGarbageNo || "",
      typeOfCollection: wrapCode(spec?.collectionType),
      category: wrapCode(spec?.category),
      subCategory: wrapCode(spec?.subCategory),
      subCategoryType: wrapCode(spec?.subCategoryType),
      specialCategory: spec?.specialCategory ? wrapCode(spec.specialCategory) : wrapCode("NONE"),
      occupancyType,
      ownerFloor: isTenantApp || isOwnerNotResiding ? "NONE" : String(rawFloor),
      no_of_units: spec?.no_of_units || 1,
      isInheritance: Boolean(spec?.isInheritance),
      tenants,
    },
    gcdocuments: {
      ownerDocuments: ownerDocs,
      tenantDocuments,
      documents: isTenantApp ? (application?.documents || []) : ownerDocs,
    },
  };
};

/** Writes wizard form values back onto a garbage application. */
export const GCApiToFormData = (application, params) => {
  const updatedApplication = { ...application };

  const existingApplicant = application?.ownerDetails?.[0] || {};
  const ownerInput = params?.owner || {};
  const existingSpec = application?.garbageSpecification || {};
  const specInput = params?.gcspecifications || {};
  const isTenantApp = String(existingSpec?.propertyType || "").toUpperCase() === "TENANT";
  const tenants = Array.isArray(specInput?.tenants) ? specInput.tenants : [];
  const tenantCard = isTenantApp ? tenants[0] : null;

  const resolvedName = tenantCard?.name ?? ownerInput.applicantName ?? existingApplicant.applicantName ?? "";
  updatedApplication.ownerDetails = [
    {
      ...existingApplicant,
      ...ownerInput,
      applicantName: resolvedName,
      gender: extractCode(tenantCard?.gender) || extractCode(ownerInput.gender) || existingApplicant.gender || "",
      relationShipType: extractCode(tenantCard?.relationShipType) || extractCode(ownerInput.relationShipType) || existingApplicant.relationShipType || "",
      guardianName: tenantCard?.guardianName ?? ownerInput.guardianName ?? existingApplicant.guardianName ?? "",
      mobileNumber: tenantCard?.mobileNumber ?? ownerInput.mobileNumber ?? existingApplicant.mobileNumber ?? "",
      alternateNumber: ownerInput.alternateNumber ?? existingApplicant.alternateNumber ?? "",
      emailId: tenantCard?.email ?? ownerInput.emailId ?? existingApplicant.emailId ?? "",
      dateOfBirth: tenantCard?.dateOfBirth ?? ownerInput.dateOfBirth ?? existingApplicant.dateOfBirth ?? "",
      permanentAddress: tenantCard?.address ?? existingApplicant.permanentAddress ?? "",
      ...(tenantCard?.existingUser && tenantCard?.updateConsent ? { updateUser: true } : {}),
    },
  ];

  const existingLoc = application?.propertyLocation || {};
  const locInput = params?.gcpropertylocdetails || {};
  const addrInput = params?.address || {};
  updatedApplication.propertyLocation = {
    ...existingLoc,
    propertyId: locInput.propertyId || existingLoc.propertyId || "",
    city: extractCode(addrInput.city) || existingLoc.city || "",
    locality: extractCode(addrInput.locality) || existingLoc.locality || "",
    pincode: addrInput.pincode ?? existingLoc.pincode ?? "",
    houseNo: addrInput.houseNo ?? existingLoc.houseNo ?? "",
    houseName: addrInput.houseName ?? existingLoc.houseName ?? "",
    streetName: addrInput.streetName ?? existingLoc.streetName ?? "",
    addressline1: addrInput.fullAddress || addrInput.addressLine1 || existingLoc.addressline1 || "",
    addressline2: addrInput.addressLine2 ?? existingLoc.addressline2 ?? "",
    landmark: addrInput.landmark ?? existingLoc.landmark ?? "",
  };

  let ownerFloor = null;
  if (isTenantApp) {
    const tenantFloor = tenantCard?.floorNo;
    ownerFloor = tenantFloor !== undefined && tenantFloor !== null && tenantFloor !== ""
      ? String(tenantFloor)
      : (existingSpec.floorNo ?? application?.floorNo ?? null);
  } else if (specInput.ownerFloor === "NONE" || specInput.occupancyType === "FULLY_RENTED") {
    ownerFloor = null;
  } else if (specInput.ownerFloor !== undefined && specInput.ownerFloor !== null && specInput.ownerFloor !== "") {
    ownerFloor = String(specInput.ownerFloor);
  } else {
    ownerFloor = existingSpec.floorNo ?? null;
  }
  const oldGarbageNo = specInput.oldGarbageId ?? existingSpec.oldGarbageNo ?? "";

  updatedApplication.oldGarbageNo = oldGarbageNo;
  updatedApplication.floorNo = ownerFloor;
  updatedApplication.garbageSpecification = {
    ...existingSpec,
    garbageId: existingSpec.garbageId || application?.id,
    oldGarbageNo,
    collectionType: extractCode(specInput.typeOfCollection) || existingSpec.collectionType || "",
    propertyType: isTenantApp ? "TENANT" : (extractCode(specInput.propertyOwnerType) || existingSpec.propertyType || "OWNER"),
    category: extractCode(specInput.category) || existingSpec.category || "",
    subCategory: extractCode(specInput.subCategory) || existingSpec.subCategory || "",
    subCategoryType: extractCode(specInput.subCategoryType) || existingSpec.subCategoryType || "",
    specialCategory: extractCode(specInput.specialCategory) || "NONE",
    no_of_units: isTenantApp
      ? String(ownerFloor).split(",").map((floor) => floor.trim()).filter(Boolean).length
      : (specInput.no_of_units !== undefined ? Number(specInput.no_of_units) : existingSpec.no_of_units),
    floorNo: ownerFloor,
    isInheritance: specInput.isInheritance !== undefined ? Boolean(specInput.isInheritance) : Boolean(existingSpec.isInheritance),
  };

  const editedDocs = params?.gcdocuments?.ownerDocuments || params?.gcdocuments?.documents;
  if (Array.isArray(editedDocs)) {
    updatedApplication.documents = editedDocs.map((doc) => {
      const existing = application?.documents?.find((d) => d.documentType === doc.documentType);
      return {
        ...existing,
        ...doc,
        documentUid: doc.documentUid || doc.fileStoreId,
        garbageId: existing?.garbageId || application?.id,
      };
    });
  } else {
    updatedApplication.documents = application?.documents || [];
  }

  // Owner edit: only stamp updateUser (+ edited person fields) onto matching children.
  if (!isTenantApp && Array.isArray(application?.childGarbageApplications) && tenants.length > 0) {
    updatedApplication.childGarbageApplications = application.childGarbageApplications.map((child) => {
      const childKey = child?.applicationNo || String(child?.id || "");
      const tenant = tenants.find((t) => String(t?.id) === String(childKey) || String(t?.id) === String(child?.id));
      if (!tenant) return child;
      const existing = child?.ownerDetails?.[0] || {};
      return {
        ...child,
        ownerDetails: [
          {
            ...existing,
            applicantName: tenant.name ?? existing.applicantName ?? "",
            mobileNumber: tenant.mobileNumber ?? existing.mobileNumber ?? "",
            emailId: tenant.email ?? existing.emailId ?? "",
            gender: extractCode(tenant.gender) || existing.gender || "",
            dateOfBirth: tenant.dateOfBirth ?? existing.dateOfBirth ?? "",
            guardianName: tenant.guardianName ?? existing.guardianName ?? "",
            relationShipType: extractCode(tenant.relationShipType) || existing.relationShipType || "",
            permanentAddress: tenant.address ?? existing.permanentAddress ?? "",
            ...(tenant.existingUser && tenant.updateConsent ? { updateUser: true } : {}),
          },
        ],
      };
    });
  }

  return updatedApplication;
};

export const multiUnits = ["HOUSEHOLD_MULTI_COLLECTION", "COMMERCIAL_MULTI_COLLECTION", "MIX_PROPERTY"];

/** Post-approval values of ug_gc_application.status (not paymentStatus / connectionStatus). */
export const APPROVED_APPLICATION_STATUSES = [
  "APPROVED",
  "RECONNECTED",
  "DISCONNECTED",
  "PERMANENTLY_DISCONNECTED",
];

/**
 * Checks whether an application status represents a post-approval operational state.
 * @param {string} status
 * @returns {boolean}
 */
export const isApprovedApplicationStatus = (status) => APPROVED_APPLICATION_STATUSES.includes(status);

/** Returns true when the payment status is still pending. */
export const isPaymentPendingStatus = (paymentStatus) =>
  paymentStatus === "PENDING" || paymentStatus === "PENDING_FOR_PAYMENT";

/**
 * Maps an application or connection status to its UI badge modifier class.
 * @param {string} status
 * @returns {string}
 */
export const getStatusBadgeClass = (status) => {
  const upper = String(status || "").toUpperCase();
  if (["APPROVED", "RECONNECTED", "ACTIVE", "PAID"].includes(upper)) {
    return "status-badge-success";
  }
  if (["REJECTED", "DISCONNECTED", "PERMANENTLY_DISCONNECTED", "CANCELLED"].includes(upper)) {
    return "status-badge-danger";
  }
  if (upper.includes("PENDING") || upper.includes("INITIATED")) {
    return "status-badge-warning";
  }
  if (upper.includes("VERIF") || upper.includes("IN_PROGRESS") || upper.includes("EDIT")) {
    return "status-badge-info";
  }
  return "status-badge-neutral";
};

/**
 * Formats epoch timestamps or ISO date strings for display.
 * @param {number|string} val
 * @param {function} t
 * @returns {string}
 */
export const formatDisplayDate = (val, t) => {
  if (!val) return t("CS_NA");
  try {
    if (typeof val === "number" || (!isNaN(Number(val)) && !String(val).includes("-") && !String(val).includes("/"))) {
      const num = Number(val);
      if (!isNaN(num) && num > 0) {
        if (Digit?.DateUtils?.ConvertEpochToDate) {
          return Digit.DateUtils.ConvertEpochToDate(num);
        }
        return new Date(num).toLocaleDateString("en-IN");
      }
    }
    const d = new Date(val);
    if (!isNaN(d.getTime())) {
      return d.toLocaleDateString("en-IN");
    }
    return String(val);
  } catch (e) {
    return String(val || t("CS_NA"));
  }
};

/**
 * Formats a single floor token ("0", "0-B", "1", "2", ...) into a display label.
 * @param {string|number} floorStr
 * @param {function} t
 * @returns {string}
 */
export const formatSingleFloor = (floorStr, t) => {
  const s = String(floorStr).trim();
  if (s === "0") return t("GC_FLOOR_GROUND");
  if (s === "0-B") return t("GC_FLOOR_0_UNIT_2");
  const num = Number(s);
  if (!Number.isNaN(num) && String(num) === s) {
    const suffix = num === 1 ? "st" : num === 2 ? "nd" : num === 3 ? "rd" : "th";
    return `${num}${suffix} Floor`;
  }
  return `${s} Floor`;
};

/**
 * Formats a comma-separated floor list into a readable label.
 * @param {string|number|null|undefined} floor
 * @param {function} t
 * @returns {string}
 */
export const formatFloor = (floor, t) => {
  if (floor === null || floor === undefined || floor === "") return t("CS_NA");
  return String(floor)
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean)
    .map((token) => formatSingleFloor(token, t))
    .join(", ");
};

/**
 * Builds dropdown/pill floor options bounded to detected floor count.
 * @param {number} floorCount
 * @param {function} t
 * @param {object} opts
 * @returns {Array}
 */
export const buildFloorOptions = (floorCount, t, { hasMultipleGroundUnits = false } = {}) => {
  const maxFloors = Math.max(1, Number(floorCount) || 1);
  const options = [{ code: "0", i18nKey: "GC_FLOOR_0", name: t("GC_FLOOR_GROUND"), value: "0" }];

  if (hasMultipleGroundUnits && maxFloors === 1) {
    options.push({ code: "0-B", i18nKey: "GC_FLOOR_0_UNIT_2", name: t("GC_FLOOR_0_UNIT_2"), value: "0-B" });
  }

  for (let i = 1; i < maxFloors; i++) {
    const suffix = i === 1 ? "st" : i === 2 ? "nd" : i === 3 ? "rd" : "th";
    options.push({
      code: String(i),
      i18nKey: `GC_FLOOR_${i}`,
      name: `${i}${suffix} Floor (${i})`,
      value: String(i),
    });
  }
  return options;
};

/**
 * Returns the active INITIATED connection log, if present.
 * @param {object} application
 * @returns {object|null}
 */
export const getActiveConnectionLog = (application) =>
  (application?.connectionLogs || []).find((l) => l?.status === "INITIATED") || null;

/**
 * Resolves the workflow businessId (requestNo for lifecycle flows, applicationNo otherwise).
 * @param {object} application
 * @param {string} applicationNo
 * @returns {string}
 */
export const getWorkflowBusinessId = (application, applicationNo) => {
  const activeLog = getActiveConnectionLog(application);
  if (activeLog?.requestNo) {
    return activeLog.requestNo;
  }
  return application?.applicationNo || applicationNo;
};

/**
 * Formats a PT owner DOB epoch/date into YYYY-MM-DD, returning "" if invalid, missing, or <= 0.
 * @param {number|string|null|undefined} dob
 * @returns {string}
 */
export const formatOwnerDob = (dob) => {
  if (dob === null || dob === undefined || dob === "") return "";
  const isNumeric = typeof dob === "number" || /^-?\d+$/.test(String(dob).trim());
  if (isNumeric) {
    const epoch = Number(dob);
    if (Number.isNaN(epoch) || epoch <= 0) return "";
    const parsed = new Date(epoch);
    if (Number.isNaN(parsed.getTime())) return "";
    const year = parsed.getFullYear();
    const month = String(parsed.getMonth() + 1).padStart(2, "0");
    const day = String(parsed.getDate()).padStart(2, "0");
    return `${year}-${month}-${day}`;
  }
  const parsed = new Date(dob);
  return !Number.isNaN(parsed.getTime()) ? parsed.toISOString().split("T")[0] : "";
};

/**
 * Formats a date of birth for display as dd-mm-yyyy, for example 15-05-1995.
 * Accepts an epoch, yyyy-mm-dd, dd/mm/yyyy, or dd-mm-yyyy. Returns "" when missing or invalid.
 * Stored form and API values stay yyyy-mm-dd.
 * @param {number|string|null|undefined} dob
 * @returns {string}
 */
export const formatDobDisplay = (dob) => {
  if (dob === null || dob === undefined || dob === "") return "";
  const raw = String(dob).trim();
  const dayFirst = raw.match(/^(\d{2})[-/](\d{2})[-/](\d{4})$/);
  if (dayFirst) {
    const [, day, month, year] = dayFirst;
    return isCalendarDate(year, month, day) ? `${day}-${month}-${year}` : "";
  }
  const yearFirst = raw.match(/^(\d{4})-(\d{2})-(\d{2})/);
  if (yearFirst) {
    const [, year, month, day] = yearFirst;
    return isCalendarDate(year, month, day) ? `${day}-${month}-${year}` : "";
  }
  const iso = formatOwnerDob(dob);
  if (!iso) return "";
  const [year, month, day] = iso.split("-");
  return `${day}-${month}-${year}`;
};

const isCalendarDate = (year, month, day) => {
  const y = Number(year);
  const m = Number(month);
  const d = Number(day);
  const probe = new Date(y, m - 1, d);
  return probe.getFullYear() === y && probe.getMonth() === m - 1 && probe.getDate() === d;
};

/**
 * Extracts active property owners from a PT Property object sorted by ownerSequence.
 * When PT `additionalDetails.owners` is present, it is treated as the source of truth
 * for owner profile fields (name, email, gender, guardian, relationship, permanentAddress)
 * while retaining identity metadata (uuid, ownerInfoUuid, status) from top-level `owners`.
 * @param {object} property
 * @returns {Array}
 */
export const getActivePropertyOwners = (property) => {
  const rawOwners = Array.isArray(property?.owners) ? property.owners : [];
  const activeOnly = rawOwners.filter((o) => o?.status === "ACTIVE");
  const baseList = activeOnly.length > 0 ? activeOnly : rawOwners;
  const detailOwners = Array.isArray(property?.additionalDetails?.owners)
    ? property.additionalDetails.owners
    : [];

  const mergedList =
    baseList.length > 0
      ? baseList.map((rawOwner, idx) => {
          const rawSeq = rawOwner?.additionalDetails?.ownerSequence;
          const detailOwner =
            rawSeq !== undefined && rawSeq !== null
              ? detailOwners.find((d) => d?.additionalDetails?.ownerSequence === rawSeq)
              : detailOwners[idx];

          if (detailOwner) {
            return {
              uuid: rawOwner?.uuid,
              ownerInfoUuid: rawOwner?.ownerInfoUuid,
              status: rawOwner?.status,
              active: rawOwner?.active,
              isPrimaryOwner: rawOwner?.isPrimaryOwner,
              ownerShipPercentage: rawOwner?.ownerShipPercentage,
              tenantId: rawOwner?.tenantId,
              ...detailOwner,
              name: typeof detailOwner.name === "string" ? detailOwner.name.trim() : "",
              mobileNumber: detailOwner.mobileNumber || "",
              emailId: detailOwner.emailId || "",
              gender: detailOwner.gender || "",
              fatherOrHusbandName: detailOwner.fatherOrHusbandName || "",
              relationship: detailOwner.relationship || "",
              altContactNumber: detailOwner.altContactNumber || "",
              dob: detailOwner.dob ?? detailOwner.dateOfBirth ?? rawOwner?.dob ?? null,
              additionalDetails: {
                ...(rawOwner?.additionalDetails || {}),
                ...(detailOwner?.additionalDetails || {}),
              },
            };
          }

          return {
            ...rawOwner,
            name: typeof rawOwner?.name === "string" ? rawOwner.name.trim() : "",
            altContactNumber: rawOwner?.altContactNumber || "",
          };
        })
      : detailOwners.map((d) => ({
          ...d,
          name: typeof d?.name === "string" ? d.name.trim() : "",
        }));

  return mergedList
    .slice()
    .sort((a, b) => (a?.additionalDetails?.ownerSequence ?? 0) - (b?.additionalDetails?.ownerSequence ?? 0));
};

/**
 * Maps a PT owner object to normalized GC ownerInfo payload.
 * @param {object} owner
 * @returns {object|null}
 */
export const mapPtOwnerToOwnerInfo = (owner) => {
  if (!owner) return null;
  return {
    ...owner,
    name: owner.name || "",
    mobileNumber: owner.mobileNumber || "",
    alternateNumber: owner.altContactNumber || "",
    emailId: owner.emailId || "",
    gender: owner.gender || "",
    dateOfBirth: formatOwnerDob(owner.dob),
    guardianName: owner.fatherOrHusbandName || "",
    fatherOrHusbandName: owner.fatherOrHusbandName || "",
    relationship: owner.relationship || "",
  };
};

/**
 * Updates the logged-in owner profile from the garbage owner form.
 * Posts to /user/profile/_update and writes the saved fields back into the session.
 *
 * @param {object} owner owner form values from the check page
 * @returns {Promise<object>} profile update response
 */
export const updateOwnerProfile = async (owner = {}) => {
  const userInfo = Digit.UserService.getUser()?.info || {};
  const stateCode = Digit.ULBService.getStateId();
  // profile/_update locks name, email, mobile, dob, gender, fatherName, motherName.
  // Keep those from session; only send editable profile fields from the form.
  const payload = {
    ...userInfo,
    locale: Digit.StoreData.getCurrentLanguage(),
    name: userInfo.name || "",
    mobileNumber: userInfo.mobileNumber,
    emailId: userInfo.emailId ?? "",
    dob: userInfo.dob || "",
    gender: userInfo.gender || "",
    fatherName: userInfo.fatherName ?? "",
    motherName: userInfo.motherName ?? "",
    altContactNumber: owner.alternateNumber ?? userInfo.altContactNumber ?? "",
    photo: userInfo.photo ?? "",
    fatherOrHusbandName: owner.guardianName || userInfo.fatherOrHusbandName || userInfo.guardianName || "",
    relationship: extractCode(owner.relationShipType) || userInfo.relationship || undefined,
  };
  delete payload.guardianName;

  try {
    const response = await Digit.UserService.updateUser(payload, stateCode);
    const status = response?.responseInfo?.status;
    if (status !== "SUCCESS" && status !== "200" && !response?.user) {
      throw response;
    }
    const sessionUser = Digit.UserService.getUser();
    if (sessionUser) {
      Digit.UserService.setUser({
        ...sessionUser,
        info: {
          ...sessionUser.info,
          altContactNumber: payload.altContactNumber,
          fatherOrHusbandName: payload.fatherOrHusbandName,
          guardianName: payload.fatherOrHusbandName,
          relationship: payload.relationship || sessionUser.info?.relationship,
        },
      });
    }
    return response;
  } catch (error) {
    const message =
      error?.response?.data?.Errors?.[0]?.message ||
      error?.Errors?.[0]?.message ||
      error?.response?.data?.Errors?.[0]?.description ||
      error?.Errors?.[0]?.description ||
      "CORE_COMMON_PROFILE_UPDATE_ERROR";
    throw new Error(message);
  }
};