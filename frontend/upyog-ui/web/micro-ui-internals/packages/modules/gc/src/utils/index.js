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
        const applicantName = owner?.applicantName || owner?.name || "";
        const name = owner?.name || owner?.applicantName || "";
        const gender = typeof owner?.gender === "object" ? (owner?.gender?.code || owner?.gender?.name || "") : (owner?.gender || "");
        const relationShipType = typeof owner?.relationShipType === "object" 
            ? (owner?.relationShipType?.code || owner?.relationShipType?.name || "") 
            : (owner?.relationShipType || "");
        const guardianName = owner?.guardianName || owner?.fatherOrHusbandName || "";

        return {
            ...owner,
            applicantName,
            name,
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
    let gcpropertylocdetails = data?.gcpropertylocdetails || data?.address || {};

    let propertyLocation = {
        propertyId: gcpropertylocdetails?.propertyId,
        houseNo: gcpropertylocdetails?.houseNo,
        houseName: gcpropertylocdetails?.houseName,
        streetName: gcpropertylocdetails?.streetName,
        addressline1: gcpropertylocdetails?.addressline1,
        addressline2: gcpropertylocdetails?.addressline2,
        landmark: gcpropertylocdetails?.landmark,
        city: gcpropertylocdetails?.city?.code || gcpropertylocdetails?.city,
        locality: gcpropertylocdetails?.locality?.code || gcpropertylocdetails?.locality,
        pincode: gcpropertylocdetails?.pincode,
    };

    data.propertyLocation = propertyLocation;
    return data;
};

/**
 * Garbage Specification Details
 */
export const setGarbageSpecificationDetails = (data) => {
    let gcspecifications = data?.gcspecifications || data?.GCSpecifications || {};
    let specialCategoryVal = gcspecifications?.specialCategory || data?.gcspecialcategory?.specialCategory || data?.specialCategory || "";

    let garbageSpecification = {
        oldGarbageId: gcspecifications?.oldGarbageId,

        typeOfCollection: gcspecifications?.typeOfCollection?.code || gcspecifications?.typeOfCollection,

        propertyOwnerType: gcspecifications?.propertyOwnerType?.code || gcspecifications?.propertyOwnerType || "OWNER",

        name: gcspecifications?.name,

        phoneNumber: gcspecifications?.phoneNumber,

        gender: gcspecifications?.gender?.code || gcspecifications?.gender,

        email: gcspecifications?.email,

        category: gcspecifications?.category?.code || gcspecifications?.category,

        subCategory: gcspecifications?.subCategory?.code || gcspecifications?.subCategory,

        subCategoryType: gcspecifications?.subCategoryType?.code || gcspecifications?.subCategoryType,

        isVariableCalculation:
            gcspecifications?.isVariableCalculation || false,

        isbulkgeneration:
            gcspecifications?.isbulkgeneration || false,

        no_of_units: Number(gcspecifications?.no_of_units) || 1,

        isAdditional: gcspecifications?.isAdditional || false,

        isInheritance: data?.owner?.isInheritance || gcspecifications?.isInheritance || false,

        specialCategory: specialCategoryVal?.code || specialCategoryVal || "",
    };

    data.garbageSpecification = garbageSpecification;
    return data;
};

/**
 * Document Details
 */
export const setDocumentsDetails = (data) => {
    let docs = data?.gcdocuments?.documents || data?.gcdocuments?.ownerDocuments || data?.documents || [];

    let documents = docs.map((doc) => ({
        uuid: doc?.uuid,
        documentType: doc?.documentType,
        fileStoreId: doc?.fileStoreId,
        documentUid: doc?.documentUid || doc?.fileStoreId,
    })) || [];

    data.documents = documents;
    return data;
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
    const applicantName = owner?.applicantName || "";
    const name = owner?.name || "";
    const gender = typeof owner?.gender === "object" ? (owner?.gender?.code || "") : (owner?.gender || "");
    const relationShipType = typeof owner?.relationShipType === "object"
      ? (owner?.relationShipType?.code || "")
      : (owner?.relationShipType || "");
    const guardianName = owner?.guardianName || "";

    return {
      ...owner,
      applicantName,
      name,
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
  let gcpropertylocdetails = data?.gcpropertylocdetails || data?.address || {};

  let propertyLocation = {
    propertyId: gcpropertylocdetails?.propertyId,
    houseNo: gcpropertylocdetails?.houseNo,
    houseName: gcpropertylocdetails?.houseName,
    streetName: gcpropertylocdetails?.streetName,
    addressline1: gcpropertylocdetails?.addressline1,
    addressline2: gcpropertylocdetails?.addressline2,
    landmark: gcpropertylocdetails?.landmark,
    city: gcpropertylocdetails?.city?.code || gcpropertylocdetails?.city,
    locality: gcpropertylocdetails?.locality?.code || gcpropertylocdetails?.locality,
    pincode: gcpropertylocdetails?.pincode,
  };

  data.propertyLocation = propertyLocation;
  return data;
};

/**
 * Garbage Specification Details
 */
export const setGarbageSpecificationDetails = (data) => {
  let gcspecifications = data?.gcspecifications || data?.GCSpecifications || {};
  let specialCategoryVal = gcspecifications?.specialCategory || data?.gcspecialcategory?.specialCategory || data?.specialCategory || "";

  let garbageSpecification = {
    oldGarbageId: gcspecifications?.oldGarbageId,

    typeOfCollection: gcspecifications?.typeOfCollection?.code || gcspecifications?.typeOfCollection,

    propertyOwnerType: gcspecifications?.propertyOwnerType?.code || gcspecifications?.propertyOwnerType || "OWNER",

    name: gcspecifications?.name,

    phoneNumber: gcspecifications?.phoneNumber,

    gender: gcspecifications?.gender?.code || gcspecifications?.gender,

    email: gcspecifications?.email,

    category: gcspecifications?.category?.code || gcspecifications?.category,

    subCategory: gcspecifications?.subCategory?.code || gcspecifications?.subCategory,

    subCategoryType: gcspecifications?.subCategoryType?.code || gcspecifications?.subCategoryType,

    isVariableCalculation:
      gcspecifications?.isVariableCalculation || false,

    isbulkgeneration:
      gcspecifications?.isbulkgeneration || false,

    no_of_units: Number(gcspecifications?.no_of_units) || 1,

    isAdditional: gcspecifications?.isAdditional || false,

    isInheritance: data?.owner?.isInheritance || gcspecifications?.isInheritance || false,

    specialCategory: specialCategoryVal?.code || specialCategoryVal || "",
  };

  data.garbageSpecification = garbageSpecification;
  return data;
};

/**
 * Document Details
 */
export const setDocumentsDetails = (data) => {
  let docs = data?.gcdocuments?.documents || data?.gcdocuments?.ownerDocuments || data?.documents || [];

  let documents = docs.map((doc) => ({
    uuid: doc?.uuid,
    documentType: doc?.documentType,
    fileStoreId: doc?.fileStoreId,
    documentUid: doc?.documentUid || doc?.fileStoreId,
  })) || [];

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

  const specs = data?.gcspecifications || data?.GCSpecifications || {};
  const tenants = Array.isArray(specs?.tenants) ? specs.tenants : [];
  const tenantDocsMap = data?.gcdocuments?.tenantDocuments || {};
  const tenantId = data?.tenantId || Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  const ownerFloor = specs?.ownerFloor;
  const hasTenantOnGround = tenants.some((t) => String(t?.floorNo) === "0");
  const isOwnerNotOnFloor = ownerFloor === "NONE" || hasTenantOnGround;
  const ownerFloorNo = isOwnerNotOnFloor ? null : (ownerFloor !== undefined && ownerFloor !== null ? String(ownerFloor) : "0");

  // 1. Owner Application (Master Application)
  const ownerApp = {
    tenantId,
    isOwner: true,
    floorNo: ownerFloorNo,
    propertyId: data?.propertyLocation?.propertyId,
    applicantDetails: data?.owners,
    propertyLocation: data.propertyLocation,
    garbageSpecification: {
      ...data.garbageSpecification,
      floorNo: ownerFloorNo,
      propertyType: "OWNER",
    },
    documents: data.documents,
    applicationStatus: "APPLICATION_CREATED",
    workflow: {
      action: "APPLY",
    },
  };

  // 2. Tenant Applications (Child Applications)
  const tenantApps = tenants.map((tenant, idx) => {
    const tFloorNo = tenant?.floorNo !== undefined && tenant?.floorNo !== null && String(tenant?.floorNo).trim() !== ""
      ? String(tenant.floorNo)
      : String(idx + (ownerFloor === "NONE" ? 0 : 1));

    const rawDocs = (tenant?.id && tenantDocsMap[tenant.id]) || tenantDocsMap[String(idx)] || [];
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
          name: tenant?.name || "",
          mobileNumber: tenant?.mobileNumber || "",
          emailId: tenant?.email || "",
        },
      ],
      propertyLocation: data.propertyLocation,
      garbageSpecification: {
        ...data.garbageSpecification,
        floorNo: tFloorNo,
        propertyType: "TENANT",
        specialCategory: "NONE",
      },
      documents: tDocs,
      applicationStatus: "APPLICATION_CREATED",
      workflow: {
        action: "APPLY",
      },
    };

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

export const GCAPIToFormData = (application, params) => {
  const updatedApplication = { ...application };
  const extractCode = (val) => (val && typeof val === "object" ? val.code || "" : val || "");

  // 1. Applicant Details (normalize owner step and sync to both applicantDetails and additionalDetail)
  const existingApplicant = application?.applicantDetails?.[0] || {};
  const ownerInput = params?.owner || {};
  const mergedApplicant = {
    ...existingApplicant,
    ...ownerInput,
    applicantName: ownerInput.applicantName || existingApplicant.applicantName || "",
    name: ownerInput.name || existingApplicant.name || "",
    gender: extractCode(ownerInput.gender) || existingApplicant.gender || "",
    relationShipType: extractCode(ownerInput.relationShipType) || existingApplicant.relationShipType || "",
    guardianName: ownerInput.guardianName || existingApplicant.guardianName || "",
    mobileNumber: ownerInput.mobileNumber || existingApplicant.mobileNumber || "",
    alternateNumber: ownerInput.alternateNumber || existingApplicant.alternateNumber || "",
    emailId: ownerInput.emailId || existingApplicant.emailId || "",
    dateOfBirth: ownerInput.dateOfBirth || existingApplicant.dateOfBirth || "",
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
    addressline1: addrInput.addressline1 ?? existingLoc.addressline1 ?? "",
    addressline2: addrInput.addressline2 ?? existingLoc.addressline2 ?? "",
    landmark: addrInput.landmark ?? existingLoc.landmark ?? "",
  };
  updatedApplication.propertyLocation = mergedPropertyLocation;

  updatedApplication.additionalDetail = {
    ...(application?.additionalDetail && typeof application.additionalDetail === "object" ? application.additionalDetail : {}),
    applicantDetails: [mergedApplicant],
    propertyLocation: mergedPropertyLocation,
  };

  // 3. Garbage Specification Details
  const existingSpec = application?.garbageSpecification || {};
  const specInput = params?.gcspecifications || {};
  const ownerFloor =
    specInput.ownerFloor !== undefined && specInput.ownerFloor !== null && specInput.ownerFloor !== "NONE"
      ? String(specInput.ownerFloor)
      : existingSpec.floorNo ?? "0";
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
    specialCategory: extractCode(specInput.specialCategory) || existingSpec.specialCategory || "",
    no_of_units: specInput.no_of_units !== undefined ? Number(specInput.no_of_units) : existingSpec.no_of_units,
    floorNo: ownerFloor,
    isInheritance: specInput.isInheritance !== undefined ? Boolean(specInput.isInheritance) : Boolean(existingSpec.isInheritance),
  };

  // 4. Documents (preserve existing documents if document step wasn't modified)
  const editedDocs = params?.gcdocuments?.documents;
  if (Array.isArray(editedDocs) && editedDocs.length > 0) {
    updatedApplication.documents = editedDocs.map((doc) => {
      const existing = application?.documents?.find((d) => d.documentType === doc.documentType);
      return {
        ...existing,
        ...doc,
        documentUid: doc.documentUid || existing?.documentUid,
        garbageId: existing?.garbageId || application?.id,
      };
    });
  } else {
    updatedApplication.documents = application?.documents || [];
  }

  return updatedApplication;
};

export const multiUnits = ["HOUSEHOLD_MULTI_COLLECTION", "COMMERCIAL_MULTI_COLLECTION", "MIX_PROPERTY"];