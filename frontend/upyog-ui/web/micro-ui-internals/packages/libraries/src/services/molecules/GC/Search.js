import { GCServices } from "../../elements/GC";

/**
 * GCSearch
 *
 * Provides helper methods to search and format Garbage Collection (GC) application data
 * similar to the CHB module's Search.js implementation.
 */
export const GCSearch = {
  all: async (tenantId, filters = {}) => {
    const response = await GCServices.search({ tenantId, filters });
    return response?.garbageApplications || [];
  },

  application: async (tenantId, filters = {}) => {
    const response = await GCServices.search({ tenantId, filters });
    return response?.garbageApplications?.[0] || null;
  },

  BookingDetails: ({ application, garbageApplications, t }) => {
    const app = application || garbageApplications || {};
    const address = app?.propertyLocation || {};
    const collectionUnit = app?.garbageSpecification || {};
    const applicant = app?.applicantDetails?.[0] || {};

    const appNo = app?.applicationNo || t("CS_NA");
    const appStatus = app?.status || null;
    const connStatus = app?.connectionStatus || null;
    const activeConnLog =
      (app?.connectionLogs || []).find((l) => l?.status === "INITIATED") ||
      (app?.connectionLogs || [])[0] ||
      null;
    const propertyType = collectionUnit?.propertyType || "OWNER";
    const floorNo = collectionUnit?.floorNo ?? app?.floorNo;
    // Treat floor "0" (Ground Floor) as a valid floor rather than falsy.
    const hasFloor = floorNo !== null && floorNo !== undefined && String(floorNo) !== "";
    const formatSingleFloor = (val) => {
      const s = String(val).trim();
      if (s === "0") return t("GC_FLOOR_GROUND");
      if (s === "0-B") return t("GC_FLOOR_0_UNIT_2") || "Ground Floor - Portion / Unit 2 (0-B)";
      const num = Number(s);
      if (!Number.isNaN(num) && String(num) === s) {
        const suffix = num === 1 ? "st" : num === 2 ? "nd" : num === 3 ? "rd" : "th";
        return `${num}${suffix} Floor`;
      }
      return `${s} Floor`;
    };
    const floorDisplay = hasFloor
      ? String(floorNo)
          .split(",")
          .map((s) => s.trim())
          .filter(Boolean)
          .map(formatSingleFloor)
          .join(", ")
      : "";

    return [
      {
        title: "GC_APPLICATION_DETAILS",
        asSectionHeader: true,
        values: [
          { title: "GC_APPLICATION_NUMBER_LABEL", value: appNo },
          ...(activeConnLog?.requestNo ? [{ title: "GC_REQUEST_NO", value: activeConnLog.requestNo }] : []),
          ...(activeConnLog?.requestType ? [{ title: "GC_REQUEST_TYPE", value: activeConnLog.requestType }] : []),
          ...(activeConnLog?.reason ? [{ title: "GC_REASON", value: t(`GC_REASON_${activeConnLog.reason}`) }] : []),
          ...(app?.garbageNo ? [{ title: "GC_GARBAGE_NUMBER_LABEL", value: app.garbageNo }] : []),
          { title: "GC_APPLICATION_STATUS_LABEL", value: appStatus ? t(`GC_STATUS_${appStatus}`) : t("CS_NA") },
          ...(connStatus ? [{ title: "GC_CONNECTION_STATUS", value: t(`GC_STATUS_${connStatus}`) || connStatus }] : []),
          { title: "GC_PROPERTY_TYPE", value: propertyType },
          ...(hasFloor ? [{ title: "GC_FLOOR_UNIT", value: floorDisplay }] : []),
          ...(app?.dueDate ? [{ title: "GC_DUE_DATE", value: app.dueDate }] : []),
          ...(app?.paymentStatus ? [{ title: "GC_PAYMENT_STATUS", value: app.paymentStatus }] : []),
        ],
      },
      {
        title: "ES_APPLICANT_DETAILS",
        asSectionHeader: true,
        values: [
          { title: "GC_APPLICANT_NAME", value: applicant?.name || applicant?.applicantName || t("CS_NA") },
          { title: "GC_MOBILE_NUMBER", value: applicant?.mobileNumber || t("CS_NA") },
          { title: "GC_ALT_MOBILE_NUMBER", value: applicant?.alternateNumber || t("CS_NA") },
          { title: "GC_EMAIL_ID", value: applicant?.emailId || t("CS_NA") },
          { title: "GC_GENDER", value: applicant?.gender ? t(applicant.gender) : t("CS_NA") },
          { title: "GC_DOB", value: applicant?.dateOfBirth || t("CS_NA") },
          { title: "GC_GUARDIAN_NAME", value: applicant?.guardianName || t("CS_NA") },
          { title: "GC_RELATIONSHIP", value: applicant?.relationShipType ? t(applicant.relationShipType) : t("CS_NA") },
        ],
      },
      {
        title: "GC_PROPERTY_LOCATION_DETAILS",
        asSectionHeader: true,
        values: [
          { title: "GC_PROPERTY_ID", value: app?.propertyId || address?.propertyId || t("CS_NA") },
          { title: "GC_PINCODE", value: address?.pincode || t("CS_NA") },
          { title: "GC_CITY", value: address?.city ? t(address.city) : t("CS_NA") },
          { title: "GC_LOCALITY", value: address?.locality ? t(address.locality) : t("CS_NA") },
          { title: "GC_STREET_NAME", value: address?.streetName || t("CS_NA") },
          { title: "GC_HOUSE_NO", value: address?.houseNo || t("CS_NA") },
          { title: "GC_BUILDING_NAME", value: address?.houseName || t("CS_NA") },
          { title: "GC_ADDRESS_LINE1", value: address?.addressline1 || t("CS_NA") },
          { title: "GC_ADDRESS_LINE2", value: address?.addressline2 || t("CS_NA") },
          { title: "GC_LANDMARK", value: address?.landmark || t("CS_NA") },
        ],
      },
      {
        title: "GC_GARBAGE_SPECIFICATIONS",
        asSectionHeader: true,
        values: [
          { title: "GC_OLD_GARBAGE_ID", value: app?.oldGarbageNo || collectionUnit?.oldGarbageNo || t("CS_NA") },
          { title: "GC_TYPE_OF_COLLECTION", value: collectionUnit?.collectionType ? t(collectionUnit.collectionType) : t("CS_NA") },
          { title: "GC_OWNER_OR_TENANT", value: propertyType },
          { title: "GC_CATEGORY", value: collectionUnit?.category ? t(collectionUnit.category) : t("CS_NA") },
          { title: "GC_SUB_CATEGORY", value: collectionUnit?.subCategory ? t(collectionUnit.subCategory) : t("CS_NA") },
          { title: "GC_SUB_CATEGORY_TYPE", value: collectionUnit?.subCategoryType ? t(collectionUnit.subCategoryType) : t("CS_NA") },
          ...["HOUSEHOLD_MULTI_COLLECTION", "COMMERCIAL_MULTI_COLLECTION", "MIX_PROPERTY"].includes(collectionUnit?.collectionType)
            ? [{ title: "GC_NO_OF_UNITS", value: collectionUnit?.no_of_units || t("CS_NA") }]
            : [],
          { title: "GC_SPECIAL_CATEGORY", value: collectionUnit?.specialCategory ? t(collectionUnit.specialCategory) : t("CS_NA") },
          { title: "GC_IS_INHERITANCE", value: collectionUnit?.isInheritance ? t("YES") : t("NO") },
        ],
      },
      {
        title: "GC_GARBAGE_DOCUMENTS",
        additionalDetails: {
          documents: [
            {
              values: app?.documents?.map((document) => ({
                title: `GC_${document?.documentType?.split(".").slice(0, 5).join("_")}`,
                documentType: document?.documentType,
                documentUid: document?.documentUid,
                fileStoreId: document?.fileStoreId,
                status: document?.status,
              })) || [],
            },
          ],
        },
      },
    ];
  },

  applicationDetails: async (t, tenantId, applicationNo, userType, args) => {
    const response = await GCSearch.application(tenantId, { applicationNumber: applicationNo, ...args });

    return {
      tenantId: response?.tenantId || tenantId,
      applicationDetails: GCSearch.BookingDetails({ application: response, t }),
      applicationData: response,
      transformToAppDetailsForEmployee: GCSearch.BookingDetails,
    };
  },
};

export default GCSearch;
