import React from "react";
import getNdcAcknowledgementData from "../getNdcAcknowledgementData";

/**
 * Converts a millisecond epoch timestamp to a `dd/MM/yyyy` formatted date string.
 *
 * @param {number|string|null|undefined} dateEpoch - Epoch timestamp in milliseconds.
 * @returns {string|null} Formatted `dd/MM/yyyy` string, or `null` when falsy.
 */
export const convertEpochToDate = (dateEpoch) => {
    // Returning null in else case because new Date(null) returns initial date from calender
    if (dateEpoch) {
        const dateFromApi = new Date(dateEpoch);
        let month = dateFromApi.getMonth() + 1;
        let day = dateFromApi.getDate();
        let year = dateFromApi.getFullYear();
        month = (month > 9 ? "" : "0") + month;
        day = (day > 9 ? "" : "0") + day;
        return `${day}/${month}/${year}`;
    } else {
        return null;
    }
};

/**
 * Replaces every occurrence of `searcher` inside `str` with `replaceWith`.
 *
 * @param {string} [str=""] - Source string.
 * @param {string} [searcher=""] - Substring to search for.
 * @param {string} [replaceWith=""] - Replacement string.
 * @returns {string} String with all matches replaced.
 */
export const stringReplaceAll = (str = "", searcher = "", replaceWith = "") => {
    if (searcher === "") return str;
    while (str.includes(searcher)) {
      str = str.replace(searcher, replaceWith);
    }
    return str;
  };

/**
 * Returns the active business services available to the logged-in user's roles.
 *
 * @param {boolean} [isCode=false] - When `true`, returns only service code strings instead of full descriptors.
 * @returns {Array<string|Object>} Matching business service codes or descriptor objects.
 */
export const businessServiceList = (isCode= false) => {
    let isSearchScreen = window.location.href.includes("/search");
    const availableBusinessServices = [{
        code: isSearchScreen ? "FIRE_NOC" : "FIRE_NOC_SRV",
        active: true,
        roles: ["FIRE_NOC_APPROVER"],
        i18nKey: "WF_FIRE_NOC_FIRE_NOC_SRV",
    }, {
        code: isSearchScreen ? "AIRPORT_AUTHORITY" : "AIRPORT_NOC_SRV",
        active: true,
        roles: ["AIRPORT_AUTHORITY_APPROVER"],
        i18nKey: "WF_FIRE_NOC_AIRPORT_NOC_SRV"
    }];

    const newAvailableBusinessServices = [];
    const loggedInUserRoles = Digit.UserService.getUser().info.roles;
    availableBusinessServices.map(({ roles }, index) => {
        roles.map((role) => {
            loggedInUserRoles.map((el) => {
                if (el.code === role) {
                    isCode ? newAvailableBusinessServices.push(availableBusinessServices?.[index]?.code) : newAvailableBusinessServices.push(availableBusinessServices?.[index])
                }
            })
        })
    });

    return newAvailableBusinessServices;
}

/**
 * Extracts the original (non-thumbnail) file download URL from a filestore URL map.
 *
 * @param {Object} [documents={}] - Map of `fileStoreId` to comma-separated URL variants.
 * @param {string} [fileStoreId=""] - Target filestore ID key.
 * @param {string} [format=""] - Optional requested size/format identifier (reserved).
 * @returns {string} Primary download URL or empty string.
 */
export const pdfDownloadLink = (documents = {}, fileStoreId = "", format = "") => {
    /* Need to enhance this util to return required format*/
  
    let downloadLink = documents[fileStoreId] || "";
    let differentFormats = downloadLink?.split(",") || [];
    let fileURL = "";
    differentFormats.length > 0 &&
      differentFormats.map((link) => {
        if (!link.includes("large") && !link.includes("medium") && !link.includes("small")) {
          fileURL = link;
        }
      });
    return fileURL;
  };

/**
 * Extracts a human-readable filename from a filestore URL, falling back to `Document - N`.
 *
 * @param {string} [documentLink=""] - Presigned filestore URL.
 * @param {number} [index=0] - Zero-based document index used in the fallback name.
 * @returns {string} Decoded document display name.
 */
  export const pdfDocumentName = (documentLink = "", index = 0) => {
    let documentName = decodeURIComponent(documentLink.split("?")[0].split("/").pop().slice(13)) || `Document - ${index + 1}`;
    return documentName;
  };

/**
 * Hook helper that resolves an employee's details (code, id, name, department, designation)
 * by employee code or name fallback.
 *
 * @param {string} tenantId - ULB tenant ID.
 * @param {string} approver - Employee code or name of the approver/assigner.
 * @returns {{officer: {code: string, id: number, name: string, department: string, designation: string}|null}} Resolved officer metadata.
 */
  export const EmployeeData = (tenantId, approver) => {
  const employeeDataByCode = Digit.Hooks.useEmployeeSearch(tenantId, { codes: approver, isActive: true }, { enabled: !!approver });
  const employeeDataByName = Digit.Hooks.useEmployeeSearch( tenantId, { names: approver, isActive: true }, { enabled: !!approver && !employeeDataByCode?.data?.Employees?.length } );
  const employeeData = employeeDataByCode?.data?.Employees?.length ? employeeDataByCode : employeeDataByName;
  const officerRaw = employeeData?.data?.Employees?.[0];
  const officerAssignment = officerRaw?.assignments?.[0];

  const officer = officerRaw
    ? {
        code: officerRaw?.code,
        id: officerRaw?.id,
        name: officerRaw?.user?.name,
        department: officerAssignment?.department,
        designation: officerAssignment?.designation,
      }
    : null;

  return { officer };
};

/**
 * Generates and downloads the client-side NDC acknowledgement PDF for an application.
 *
 * @param {Object} application - NDC application payload or search response wrapper.
 * @param {Array<Object>} tenants - Tenant metadata list from init store.
 * @param {Function} t - `i18next` translation function.
 * @returns {Promise<void>} Resolves once PDF generation is triggered.
 */
export const downloadNDCAcknowledgement = async (application, tenants, t) => {
  const appData = application?.Applications?.[0] || application?.data?.Applications?.[0] || application;
  const tenantInfo = tenants?.find((tenant) => tenant.code === appData?.tenantId);
  const ackData = await getNdcAcknowledgementData(application, tenantInfo, t);
  Digit.Utils.pdf.generate(ackData);
};

/**
 * Generates (when `fileStoreId` is absent) and opens the NDC payment receipt PDF in a new tab.
 *
 * @param {string} tenantId - ULB tenant ID.
 * @param {Object|Array<Object>} payments - Payment record or array of payment records.
 * @param {Object} application - Associated NDC application object or response wrapper.
 * @returns {Promise<void>} Resolves after opening the printed receipt URL.
 */
export const downloadNDCReceipt = async (tenantId, payments, application) => {
  const paymentList = Array.isArray(payments) ? payments : [payments];
  let response;
  if (paymentList[0]?.fileStoreId) {
    response = { filestoreIds: [paymentList[0].fileStoreId] };
  } else {
    response = await Digit.PaymentService.generatePdf(
      tenantId,
      {
        Payments: [
          {
            ...(paymentList[0] || {}),
            ...(application?.Applications?.[0] || application || {}),
          },
        ],
      },
      "ndc-receipt"
    );
  }
  const fileStore = await Digit.PaymentService.printReciept(tenantId, { fileStoreIds: response.filestoreIds[0] });
  window.open(fileStore[response.filestoreIds[0]], "_blank", "noopener,noreferrer");
};

/**
 * Returns whether a Water, Sewerage, or Trade License row has completed a bill lookup
 * (either `billData.id` is present or `billData.totalAmount` is a valid numeric value).
 *
 * @param {Object} row - Service row from `PropertyDetails`.
 * @returns {boolean} `true` when bill status was checked; `false` when unchecked.
 */
export const isBillChecked = (row) => {
  const amt = row?.billData?.totalAmount;
  const hasNumericAmount =
    typeof amt === "number"
      ? !Number.isNaN(amt)
      : typeof amt === "string" && amt.trim() !== "" && !Number.isNaN(Number(amt));
  return hasNumericAmount || Boolean(row?.billData?.id);
};

/**
 * Deduplicates `NdcDetails` entries by normalized `businessService` + `consumerCode`
 * (or `uuid` fallback when service/code are absent), keeping the latest occurrence
 * so repeated backend rows with distinct `uuid`s are rendered or submitted once.
 *
 * @param {Object[]} [list=[]] - Raw `NdcDetails` array.
 * @returns {Object[]} Deduplicated `NdcDetails` entries.
 */
export const dedupeNdcDetails = (list = []) => {
  if (!Array.isArray(list)) return [];
  const map = new Map();
  list.forEach((item, index) => {
    if (!item) return;
    const service = String(item?.businessService || "").trim().toUpperCase();
    const code = String(item?.consumerCode || "").trim().toUpperCase();
    const key = service || code ? `${service}:${code}` : item?.uuid || `__idx_${index}`;
    map.set(key, item);
  });
  return Array.from(map.values());
};

/**
 * Formats an NDC workflow/application status code for display, translating via `t`
 * when an i18n entry exists and falling back to `"PT-verification pending"` for `PT-VERIFICATION`.
 *
 * @param {string} status - Raw workflow application status code.
 * @param {Function} t - i18next translation function.
 * @returns {string} Human-readable status label.
 */
export const getNDCStatusLabel = (status, t) => {
  if (!status) return "";
  const translated = typeof t === "function" ? t(status) : status;
  if (translated && translated !== status) return translated;
  if (status === "PT-VERIFICATION") return "PT-verification pending";
  return status;
};

/**
 * Checks whether the current user holds both Property Tax access and the `NDC_PT_VERIFIER` role,
 * preventing `NDC_CEMP` users (who only carry NDC roles) from acting on or seeing PT-only queues.
 *
 * @param {string[]} [userRoles=[]] - Optional precomputed role codes array.
 * @returns {boolean} `true` when user is authorized as a PT-side NDC verifier.
 */
export const hasNdcPtVerifierAccess = (userRoles = []) => {
  const roles =
    Array.isArray(userRoles) && userRoles.length > 0
      ? userRoles
      : (typeof Digit !== "undefined" ? Digit?.UserService?.getUser()?.info?.roles?.map((r) => r?.code) : []) || [];
  const hasPtAccess = typeof Digit !== "undefined" && typeof Digit?.Utils?.ptAccess === "function" ? Digit.Utils.ptAccess() : false;
  return Boolean(hasPtAccess && roles.includes("NDC_PT_VERIFIER"));
};

/**
 * Formats a Property Tax `address` object (or passes through a string address) into a
 * comma-separated display string used consistently across property search, form autofill,
 * and workflow summary/overview screens.
 *
 * @param {Object|string|null|undefined} address - Property address object from PT search or formatted string.
 * @param {Function} [t] - Translation function from `useTranslation`.
 * @returns {string} Formatted address string, or empty string when missing.
 */
export const formatPropertyAddress = (address, t) => {
  if (!address) return "";
  if (typeof address === "string") return address.trim();
  const parts = [];
  if (address.doorNo) parts.push(address.doorNo);
  if (address.street) parts.push(address.street);
  if (address.landmark) parts.push(address.landmark);
  if (address.locality?.name) {
    parts.push(address.locality.name);
  } else if (address.locality?.code && address.tenantId && typeof t === "function") {
    parts.push(t(Digit.Utils.pt.getMohallaLocale(address.locality.code, address.tenantId)));
  }
  if (address.city) {
    parts.push(address.city);
  } else if (address.tenantId && typeof t === "function") {
    parts.push(t(Digit.Utils.pt.getCityLocale(address.tenantId)));
  }
  if (address.pincode) parts.push(address.pincode);
  return parts.join(", ");
};

/**
 * Extracts the NDC reason (resolving `"OTHERS"` custom reason from PT `additionalDetails`)
 * and applicant remarks for an NDC application.
 *
 * @param {Object} application - NDC application object (`reason`, `NdcDetails`).
 * @returns {{ discountReason: string, remarks: string }} Resolved reason code/text and remarks.
 */
export const getNdcReasonAndRemarks = (application) => {
  const ptDetail = application?.NdcDetails?.find((item) => item?.businessService === "PT");
  const discountReason =
    application?.reason === "OTHERS" ? ptDetail?.additionalDetails?.reason : application?.reason;
  const remarks = ptDetail?.additionalDetails?.remarks || "N/A";
  return {
    discountReason: discountReason || "",
    remarks,
  };
};

const NDC_SERVICE_SORT_ORDER = {
  PT: 1,
  TL: 2,
  WS: 3,
  "WS.ONE_TIME_FEE": 3,
  SW: 4,
  "SW.ONE_TIME_FEE": 4,
};

/**
 * Deduplicates, normalizes business-service display keys, and sorts `NdcDetails` entries in order:
 * Property Tax (`PT`) -> Trade License (`TL`) -> Water Connection (`WS`) -> Sewerage Connection (`SW`).
 *
 * @param {Object[]} [list=[]] - Raw `NdcDetails` array from the NDC application response.
 * @returns {Object[]} Normalized and ordered `NdcDetails` display objects.
 */
export const formatOrderedNdcDetails = (list = []) => {
  const sorted = [...dedupeNdcDetails(list)].sort((a, b) => {
    const orderA = NDC_SERVICE_SORT_ORDER[String(a?.businessService || "").toUpperCase()] ?? 99;
    const orderB = NDC_SERVICE_SORT_ORDER[String(b?.businessService || "").toUpperCase()] ?? 99;
    return orderA - orderB;
  });

  return sorted.map((item) => ({
    businessService:
      item?.businessService === "WS" || item?.businessService === "WS.ONE_TIME_FEE"
        ? "NDC_WATER_SERVICE_CONNECTION"
        : item?.businessService === "SW" || item?.businessService === "SW.ONE_TIME_FEE"
          ? "NDC_SEWERAGE_SERVICE_CONNECTION"
          : item?.businessService === "PT"
            ? "NDC_PROPERTY_TAX"
            : item?.businessService,
    consumerCode: item?.consumerCode || "",
    status: item?.status || "",
    dueAmount: item?.dueAmount || 0,
    propertyType: item?.additionalDetails?.propertyType || "",
    isDuePending: item?.isDuePending,
  }));
};


/**
 * Generates and opens the NDC Certificate PDF via `pdf-service` (`ndc-certificate`).
 *
 * @param {string} tenantId - Current tenant ID (e.g. `pg.citya`).
 * @param {Object} application - Approved NDC application object from `_search`.
 * @returns {Promise<void>} Resolves once the generated PDF URL is opened.
 */
export const downloadNDCCertificate = async (tenantId, application) => {
  if (!tenantId || !application) {
    throw new Error("NDC_CERTIFICATE_DOWNLOAD_FAILED");
  }
  const response = await Digit.PaymentService.generatePdf(tenantId, { Applications: [application] }, "ndc-certificate");
  const fileStoreId = response?.filestoreIds?.[0];
  if (!fileStoreId) {
    throw new Error("NDC_CERTIFICATE_DOWNLOAD_FAILED");
  }
  const fileStore = await Digit.PaymentService.printReciept(tenantId, { fileStoreIds: fileStoreId });
  const pdfUrl = fileStore?.[fileStoreId];
  if (!pdfUrl) {
    throw new Error("NDC_CERTIFICATE_DOWNLOAD_FAILED");
  }
  window.open(pdfUrl, "_blank", "noopener,noreferrer");
};
