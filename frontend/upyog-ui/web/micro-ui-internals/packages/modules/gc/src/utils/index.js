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

/**
 * Extracts the original file download URL from a document object.
 * Filters out thumbnail variants (large, medium, small) to get the full-size link.
 * @param {object} documents - Object mapping fileStoreId to comma-separated URLs
 * @param {string} fileStoreId - The file store ID to look up
 * @param {string} format - Optional format filter
 * @returns {string} - The full-size file download URL
 */
export const pdfDownloadLink = (documents = {}, fileStoreId = "", format = "") => {
  let downloadLink = documents[fileStoreId] || "";
  let differentFormats = downloadLink?.split(",") || [];
  let fileURL = "";

  differentFormats.length > 0 &&
    differentFormats.forEach((link) => {
      if (
        !link.includes("large") &&
        !link.includes("medium") &&
        !link.includes("small")
      ) {
        fileURL = link;
      }
    });

  return fileURL;
};

/**
 * Applicant Details
 */
export const setApplicantDetails = (data) => {
  let owners = [];
  if (Array.isArray(data?.owners)) {
    owners = data.owners;
  } else if (Array.isArray(data?.owner?.owner)) {
    owners = data.owner.owner;
  } else if (Array.isArray(data?.owner)) {
    owners = data.owner;
  } else if (data?.owner && typeof data.owner === 'object') {
    if (data.owner.name || data.owner.mobileNumber || data.owner.applicantName) {
      owners = [data.owner];
    } else {
      owners = Object.values(data.owner).filter(o => o?.name || o?.mobileNumber || o?.applicantName);
    }
  }

  data.owners = owners.map(owner => {
    const resolvedName = owner?.applicantName || owner?.name || "";
    const gender = typeof owner?.gender === "object" ? (owner?.gender?.code || "") : (owner?.gender || "");
    const relationShipType = typeof owner?.relationShipType === "object"
      ? (owner?.relationShipType?.code || "")
      : (owner?.relationShipType || "");
    const guardianName = owner?.guardianName || "";

    return {
      ...owner,
      applicantName: resolvedName,
      name: resolvedName,
      gender,
      relationShipType,
      guardianName,
    };
  });
  return data;
};

/**
 * Property Location Details
 */
export const setPropertyLocationDetails = (data) => {
  const gcpropertylocdetails = data?.gcpropertylocdetails || {};
  const address = data?.address || {};
  const merged = { ...gcpropertylocdetails, ...address };

  const propertyLocation = {
    propertyId: gcpropertylocdetails?.propertyId || merged?.propertyId,
    houseNo: merged?.houseNo,
    houseName: merged?.houseName || gcpropertylocdetails?.buildingName,
    streetName: merged?.streetName,
    addressline1: merged?.addressLine1 ?? merged?.addressline1,
    addressline2: merged?.addressLine2 ?? merged?.addressline2,
    landmark: merged?.landmark,
    city: merged?.city?.code || merged?.city,
    locality: merged?.locality?.code || merged?.locality,
    pincode: merged?.pincode,
  };

  data.propertyLocation = propertyLocation;
  return data;
};

/**
 * Garbage Specification Details
 */
export const setGarbageSpecificationDetails = (data) => {
  const gcspecifications = data?.gcspecifications || data?.GCSpecifications || {};
  const specialCategoryVal = gcspecifications?.specialCategory;

  const garbageSpecification = {
    oldGarbageNo: gcspecifications?.oldGarbageId || "",
    collectionType: gcspecifications?.typeOfCollection?.code || gcspecifications?.typeOfCollection,
    propertyType: gcspecifications?.propertyOwnerType?.code || gcspecifications?.propertyOwnerType || "OWNER",
    category: gcspecifications?.category?.code || gcspecifications?.category,
    subCategory: gcspecifications?.subCategory?.code || gcspecifications?.subCategory,
    subCategoryType: gcspecifications?.subCategoryType?.code || gcspecifications?.subCategoryType,
    no_of_units: Number(gcspecifications?.no_of_units) || 1,
    isInheritance: Boolean(gcspecifications?.isInheritance),
    specialCategory: specialCategoryVal?.code || specialCategoryVal || "",
  };

  data.garbageSpecification = garbageSpecification;
  return data;
};

/**
 * Document Details
 */
export const setDocumentsDetails = (data) => {
  const docs = data?.gcdocuments?.ownerDocuments || data?.gcdocuments?.documents || [];

  const documents = docs.map((doc) => ({
    uuid: doc?.uuid,
    documentType: doc?.documentType,
    fileStoreId: doc?.fileStoreId,
    documentUid: doc?.documentUid || doc?.fileStoreId,
  }));

  data.documents = documents;
  return data;
};

/**
 * Main Payload Converter
 * Handles both Owner (master) and Tenant (child) applications in a single payload
 */
export const GCDataConvert = (data) => {
  data = setApplicantDetails(data);
  data = setPropertyLocationDetails(data);
  data = setGarbageSpecificationDetails(data);
  data = setDocumentsDetails(data);

  const specs = data?.gcspecifications || {};
  const typeCode = specs?.typeOfCollection?.code || specs?.typeOfCollection;
  const isMulti = multiUnits.includes(typeCode);
  const tenants = isMulti && specs?.occupancyType !== "FULL_OWNER" && Array.isArray(specs?.tenants) ? specs.tenants : [];
  const tenantDocsMap = data?.gcdocuments?.tenantDocuments || {};
  const tenantId = data?.tenantId || Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  const ownerFloor = specs?.ownerFloor;
  const isOwnerNotOnFloor = ownerFloor === "NONE" || specs?.occupancyType === "FULLY_RENTED";
  const ownerFloorNo = isOwnerNotOnFloor ? null : (ownerFloor !== undefined && ownerFloor !== null ? String(ownerFloor) : "0");
  const ownerFloorList = ownerFloorNo ? ownerFloorNo.split(",").map((s) => s.trim()).filter(Boolean) : [];
  const ownerUnitCount = tenants.length > 0
    ? (!isOwnerNotOnFloor && ownerFloorList.length > 0 ? ownerFloorList.length : 1)
    : (data?.garbageSpecification?.no_of_units || 1);

  // 1. Owner Application (Master Application)
  const ownerApp = {
    tenantId,
    isOwner: true,
    floorNo: ownerFloorNo,
    oldGarbageNo: data.garbageSpecification?.oldGarbageNo || undefined,
    propertyId: data?.propertyLocation?.propertyId,
    applicantDetails: data?.owners,
    propertyLocation: data.propertyLocation,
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

  // 2. Tenant Applications (Child Applications)
  const tenantApps = tenants.map((tenant, idx) => {
    const tFloorNo = String(tenant.floorNo);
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
      applicantDetails: [
        {
          applicantName: tenant?.name || "",
          name: tenant?.name || "",
          mobileNumber: tenant?.mobileNumber || "",
          emailId: tenant?.email || "",
        },
      ],
      propertyLocation: data.propertyLocation,
      garbageSpecification: {
        ...data.garbageSpecification,
        no_of_units: 1,
        floorNo: tFloorNo,
        propertyType: "TENANT",
        specialCategory: "NONE",
      },
      documents: tDocs,
      status: "APPLICATION_CREATED",
      workflow: {
        action: "APPLY",
      },
    };
  });

  const applications = [ownerApp, ...tenantApps];

  return {
    garbageApplications: applications,
  };
};

export const useGCStatusOptions = (t) => {
  const stateId = Digit.ULBService.getStateId();
  const { data: { ApplicationStatus = [] } = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Garbage",
    [{ name: "ApplicationStatus" }],
    { select: (data) => data?.Garbage || {} }
  );

  return useMemo(() => {
    return (ApplicationStatus || []).map((s) => ({
      code: s.code,
      i18nKey: `GC_STATUS_${s.code}`,
      value: t(`GC_STATUS_${s.code}`),
    }));
  }, [ApplicationStatus, t]);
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
  const tenantInfo = tenants?.find((tenant) => tenant.code === application?.tenantId);
  const getGcAcknowledgementData = (await import("../getGcAcknowledgementData")).default;
  const ackData = await getGcAcknowledgementData({ garbageApplications: [application] }, tenantInfo, t);
  Digit.Utils.pdf.generate(ackData);
};

export const GCApiToFormParams = (application) => {
  if (!application) return {};
  const applicant = application?.applicantDetails?.[0] || {};
  const loc = application?.propertyLocation || {};
  const spec = application?.garbageSpecification || {};
  const childApps = Array.isArray(application?.childGarbageApplications) ? application.childGarbageApplications : [];
  const rawFloor = application?.floorNo ?? spec?.floorNo;
  const isOwnerNotResiding = rawFloor === null || rawFloor === undefined || rawFloor === "";
  const isMulti = multiUnits.includes(spec?.collectionType);

  let occupancyType = "FULL_OWNER";
  if (isMulti) {
    if (isOwnerNotResiding) {
      occupancyType = "FULLY_RENTED";
    } else if (childApps.length > 0) {
      occupancyType = "OWNER_AND_TENANTS";
    }
  }

  const wrapCode = (code, i18nPrefix = "") =>
    code ? { code, name: code, value: code, i18nKey: i18nPrefix ? `${i18nPrefix}${String(code).toUpperCase()}` : code } : "";

  const tenants = childApps.map((child) => {
    const cApplicant = child?.applicantDetails?.[0] || {};
    return {
      id: child?.applicationNo || String(child?.id || ""),
      floorNo: child?.floorNo || child?.garbageSpecification?.floorNo || "",
      name: cApplicant?.applicantName || cApplicant?.name || "",
      mobileNumber: cApplicant?.mobileNumber || "",
      email: cApplicant?.emailId || "",
    };
  });

  const tenantDocuments = {};
  childApps.forEach((child) => {
    const key = child?.applicationNo || String(child?.id || "");
    if (key) {
      tenantDocuments[key] = child?.documents || [];
    }
  });

  const ownerDocs = application?.documents || [];

  return {
    gcpropertylocdetails: {
      propertyId: application?.propertyId || loc?.propertyId || "",
      houseNo: loc?.houseNo || "",
      houseName: loc?.houseName || "",
      streetName: loc?.streetName || "",
      addressline1: loc?.addressline1 || "",
      addressline2: loc?.addressline2 || "",
      landmark: loc?.landmark || "",
      city: loc?.city || "",
      locality: loc?.locality ? { code: loc.locality, name: loc.locality, label: loc.locality, i18nKey: loc.locality } : "",
      pincode: loc?.pincode || "",
      ownerInfo: {
        name: applicant?.name || applicant?.applicantName || "",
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
      applicantName: applicant?.applicantName || applicant?.name || "",
      mobileNumber: applicant?.mobileNumber || "",
      alternateNumber: applicant?.alternateNumber || "",
      emailId: applicant?.emailId || "",
      dateOfBirth: applicant?.dateOfBirth || "",
      guardianName: applicant?.guardianName || "",
      gender: wrapCode(applicant?.gender),
      relationShipType: wrapCode(applicant?.relationShipType, "COMMON_"),
    },
    address: {
      houseNo: loc?.houseNo || "",
      houseName: loc?.houseName || "",
      streetName: loc?.streetName || "",
      addressLine1: loc?.addressline1 || "",
      addressLine2: loc?.addressline2 || "",
      landmark: loc?.landmark || "",
      city: wrapCode(loc?.city || application?.tenantId),
      locality: wrapCode(loc?.locality),
      pincode: loc?.pincode ? String(loc.pincode) : "",
      addressType: { name: "Permanent", code: "PERMANENT", i18nKey: "COMMON_ADDRESS_TYPE_PERMANENT" },
    },
    gcspecifications: {
      oldGarbageId: application?.oldGarbageNo || spec?.oldGarbageNo || "",
      typeOfCollection: wrapCode(spec?.collectionType),
      category: wrapCode(spec?.category),
      subCategory: wrapCode(spec?.subCategory),
      subCategoryType: wrapCode(spec?.subCategoryType),
      specialCategory: spec?.specialCategory ? wrapCode(spec.specialCategory) : wrapCode("NONE"),
      occupancyType,
      ownerFloor: isOwnerNotResiding ? "NONE" : String(rawFloor),
      no_of_units: spec?.no_of_units || 1,
      isInheritance: Boolean(spec?.isInheritance),
      tenants,
    },
    gcdocuments: {
      ownerDocuments: ownerDocs,
      tenantDocuments,
      documents: ownerDocs,
    },
  };
};

export const GCAPIToFormData = (application, params) => {
  const updatedApplication = { ...application };
  const extractCode = (val) => (val && typeof val === "object" ? val.code || "" : val || "");

  // 1. Applicant Details (normalize owner step)
  const existingApplicant = application?.applicantDetails?.[0] || {};
  const ownerInput = params?.owner || {};
  const resolvedName = ownerInput.applicantName || ownerInput.name || existingApplicant.applicantName || existingApplicant.name || "";
  const mergedApplicant = {
    ...existingApplicant,
    ...ownerInput,
    applicantName: resolvedName,
    name: resolvedName,
    gender: extractCode(ownerInput.gender) || existingApplicant.gender || "",
    relationShipType: extractCode(ownerInput.relationShipType) || existingApplicant.relationShipType || "",
    guardianName: ownerInput.guardianName ?? existingApplicant.guardianName ?? "",
    mobileNumber: ownerInput.mobileNumber ?? existingApplicant.mobileNumber ?? "",
    alternateNumber: ownerInput.alternateNumber ?? existingApplicant.alternateNumber ?? "",
    emailId: ownerInput.emailId ?? existingApplicant.emailId ?? "",
    dateOfBirth: ownerInput.dateOfBirth ?? existingApplicant.dateOfBirth ?? "",
  };
  updatedApplication.applicantDetails = [mergedApplicant];

  // 2. Property Location Details (merge gcpropertylocdetails + address step into propertyLocation)
  const existingLoc = application?.propertyLocation || {};
  const locInput = params?.gcpropertylocdetails || {};
  const addrInput = params?.address || {};
  const mergedPropertyLocation = {
    ...existingLoc,
    propertyId: locInput.propertyId || existingLoc.propertyId || "",
    city: extractCode(addrInput.city) || existingLoc.city || "",
    locality: extractCode(addrInput.locality) || existingLoc.locality || "",
    pincode: addrInput.pincode ?? existingLoc.pincode ?? "",
    houseNo: addrInput.houseNo ?? existingLoc.houseNo ?? "",
    houseName: addrInput.houseName ?? existingLoc.houseName ?? "",
    streetName: addrInput.streetName ?? existingLoc.streetName ?? "",
    addressline1: addrInput.addressLine1 ?? addrInput.addressline1 ?? existingLoc.addressline1 ?? "",
    addressline2: addrInput.addressLine2 ?? addrInput.addressline2 ?? existingLoc.addressline2 ?? "",
    landmark: addrInput.landmark ?? existingLoc.landmark ?? "",
  };
  updatedApplication.propertyLocation = mergedPropertyLocation;

  // 3. Garbage Specification Details
  const existingSpec = application?.garbageSpecification || {};
  const specInput = params?.gcspecifications || {};
  let ownerFloor = null;
  if (specInput.ownerFloor === "NONE" || specInput.occupancyType === "FULLY_RENTED") {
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
    propertyType: extractCode(specInput.propertyOwnerType) || existingSpec.propertyType || "OWNER",
    category: extractCode(specInput.category) || existingSpec.category || "",
    subCategory: extractCode(specInput.subCategory) || existingSpec.subCategory || "",
    subCategoryType: extractCode(specInput.subCategoryType) || existingSpec.subCategoryType || "",
    specialCategory: extractCode(specInput.specialCategory) || "NONE",
    no_of_units: specInput.no_of_units !== undefined ? Number(specInput.no_of_units) : existingSpec.no_of_units,
    floorNo: ownerFloor,
    isInheritance: specInput.isInheritance !== undefined ? Boolean(specInput.isInheritance) : Boolean(existingSpec.isInheritance),
  };

  // 4. Documents
  const editedDocs = params?.gcdocuments?.ownerDocuments || params?.gcdocuments?.documents;
  if (Array.isArray(editedDocs)) {
    updatedApplication.documents = editedDocs.map((doc) => {
      const prefix = doc.documentType?.split(".")[0];
      const existing =
        application?.documents?.find((d) => d.documentType === doc.documentType) ||
        application?.documents?.find((d) => prefix && d.documentType?.split(".")[0] === prefix);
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

  return updatedApplication;
};

export const multiUnits = ["HOUSEHOLD_MULTI_COLLECTION", "COMMERCIAL_MULTI_COLLECTION", "MIX_PROPERTY"];