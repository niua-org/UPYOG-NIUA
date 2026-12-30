import { GCServices } from "../../elements/GC";
import { formatDobDisplay } from "../../atoms/Utils/Date";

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

  BookingDetails: ({ application, t }) => {
    const app = application || {};
    const address = app?.propertyLocation || {};
    const collectionUnit = app?.garbageSpecification || {};
    const applicant = app?.ownerDetails?.[0] || {};
    const coOwners = Array.isArray(app?.additionalDetail?.coOwners) ? app.additionalDetail.coOwners : [];
    const primaryCoOwner = coOwners.find((co) => co?.isPrimary) || coOwners[0] || {};
    const propertyTypeCode = String(collectionUnit?.propertyType || collectionUnit?.propertyOwnerType || "").toUpperCase();
    const isTenantApp = app?.isOwner === false || propertyTypeCode === "TENANT";
    const ownerName = applicant?.applicantName || app?.name || primaryCoOwner?.name || t("CS_NA");
    const ownerMobile = applicant?.mobileNumber || app?.mobileNumber || primaryCoOwner?.mobileNumber || t("CS_NA");
    const ownerAltMobile = applicant?.alternateNumber || primaryCoOwner?.alternateNumber || primaryCoOwner?.altContactNumber || "";
    const ownerEmail = applicant?.emailId || app?.emailId || primaryCoOwner?.emailId || t("CS_NA");
    const ownerGender = applicant?.gender || primaryCoOwner?.gender || "";
    const ownerDob = formatDobDisplay(applicant?.dateOfBirth || primaryCoOwner?.dateOfBirth || primaryCoOwner?.dob);
    const ownerGuardian = applicant?.guardianName || primaryCoOwner?.guardianName || primaryCoOwner?.fatherOrHusbandName || "";
    const ownerRelationship = applicant?.relationShipType || primaryCoOwner?.relationship || primaryCoOwner?.relationShipType || "";
    const formattedAddress = [
      address?.houseNo,
      address?.streetName,
      address?.locality,
      address?.city,
      address?.pincode,
    ]
      .filter(Boolean)
      .join(", ");
    const ownerAddress = applicant?.permanentAddress || primaryCoOwner?.permanentAddress || address?.addressline1 || formattedAddress;

    const connStatus = app?.connectionStatus || null;
    const activeConnLog =
      (app?.connectionLogs || []).find((l) => l?.status === "INITIATED") ||
      (app?.connectionLogs || [])[0] ||
      null;
    const propertyType = collectionUnit?.propertyType || collectionUnit?.propertyOwnerType;
    const collectionType = collectionUnit?.collectionType || collectionUnit?.typeOfCollection;
    const unitCount = collectionUnit?.no_of_units ?? collectionUnit?.noOfUnits;
    const oldGarbageNo = collectionUnit?.oldGarbageNo || collectionUnit?.oldGarbageId;
    const floorNo = app?.floorNo;
    // Treat floor "0" (Ground Floor) as a valid floor rather than falsy.
    const hasFloor = floorNo !== null && floorNo !== undefined && String(floorNo) !== "";
    const formatSingleFloor = (val) => {
      const s = String(val).trim();
      if (s === "0") return t("GC_FLOOR_GROUND");
      if (s === "0-B") return t("GC_FLOOR_0_UNIT_2");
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
          { title: "GC_PROPERTY_ID", value: app?.propertyId || t("CS_NA") },
          ...(activeConnLog?.requestNo ? [{ title: "GC_REQUEST_NO", value: activeConnLog.requestNo }] : []),
          ...(activeConnLog?.requestType ? [{ title: "GC_REQUEST_TYPE", value: activeConnLog.requestType }] : []),
          ...(activeConnLog?.reason ? [{ title: "GC_REASON", value: t(`GC_REASON_${activeConnLog.reason}`) }] : []),
          ...(app?.garbageNo ? [{ title: "GC_GARBAGE_NUMBER_LABEL", value: app.garbageNo }] : []),
          ...(connStatus ? [{ title: "GC_CONNECTION_STATUS", value: t(`GC_STATUS_${connStatus}`) }] : []),
          { title: "GC_PROPERTY_TYPE", value: propertyType || t("CS_NA") },
          ...(hasFloor ? [{ title: "GC_FLOOR_UNIT", value: floorDisplay }] : []),
          ...(app.paymentAmount != null ? [{ title: "GC_PAYMENT_AMOUNT", value: `₹ ${app.paymentAmount}` }] : []),
          ...(app?.dueDate ? [{ title: "GC_DUE_DATE", value: app.dueDate }] : []),
          ...(app?.paymentStatus ? [{ title: "GC_PAYMENT_STATUS", value: app.paymentStatus }] : []),
        ],
      },
      {
        title: isTenantApp ? "GC_TENANT_DETAILS" : "GC_OWNER_DETAILS",
        asSectionHeader: true,
        values: [
          { title: isTenantApp ? "GC_TENANT_NAME" : "GC_OWNER_NAME", value: ownerName },
          { title: isTenantApp ? "GC_TENANT_MOBILE_NO" : "GC_MOBILE_NUMBER", value: ownerMobile },
          ...(ownerAltMobile ? [{ title: "GC_ALT_MOBILE_NUMBER", value: ownerAltMobile }] : []),
          { title: isTenantApp ? "GC_TENANT_EMAIL_ID" : "GC_EMAIL_ID", value: ownerEmail },
          { title: "GC_DOB", value: ownerDob || t("CS_NA") },
          { title: "GC_GENDER", value: ownerGender ? t(`COMMON_GENDER_${ownerGender}`) : t("CS_NA") },
          { title: "GC_GUARDIAN_NAME", value: ownerGuardian || t("CS_NA") },
          { title: "GC_RELATIONSHIP", value: ownerRelationship ? t(`GC_RELATION_${ownerRelationship}`) : t("CS_NA") },
          { title: "GC_ADDRESS", value: ownerAddress || t("CS_NA") },
        ],
      },
      {
        title: "GC_GARBAGE_SPECIFICATIONS",
        asSectionHeader: true,
        values: [
          { title: "GC_OLD_GARBAGE_ID", value: oldGarbageNo || t("CS_NA") },
          { title: "GC_TYPE_OF_COLLECTION", value: collectionType ? t(collectionType) : t("CS_NA") },
          { title: "GC_OWNER_OR_TENANT", value: propertyType || t("CS_NA") },
          { title: "GC_CATEGORY", value: collectionUnit?.category ? t(collectionUnit.category) : t("CS_NA") },
          { title: "GC_SUB_CATEGORY", value: collectionUnit?.subCategory ? t(collectionUnit.subCategory) : t("CS_NA") },
          { title: "GC_SUB_CATEGORY_TYPE", value: collectionUnit?.subCategoryType ? t(collectionUnit.subCategoryType) : t("CS_NA") },
          ...["HOUSEHOLD_MULTI_COLLECTION", "COMMERCIAL_MULTI_COLLECTION", "MIX_PROPERTY"].includes(collectionType)
            ? [{ title: "GC_NO_OF_UNITS", value: unitCount ?? t("CS_NA") }]
            : [],
          { title: "GC_SPECIAL_CATEGORY", value: collectionUnit?.specialCategory ? t(collectionUnit.specialCategory) : t("CS_NA") },
          { title: "GC_IS_INHERITANCE", value: collectionUnit?.isInheritance ? t("YES") : t("NO") },
        ],
      },
      ...(app?.documents?.length > 0
        ? [
            {
              title: "GC_GARBAGE_DOCUMENTS",
              additionalDetails: {
                documents: [
                  {
                    values: app.documents.map((document) => ({
                      title: document?.documentType,
                      documentType: document?.documentType,
                      documentUid: document?.documentUid,
                      fileStoreId: document?.fileStoreId,
                      status: document?.status,
                    })),
                  },
                ],
              },
            },
          ]
        : []),
    ];
  },

  applicationDetails: async (t, tenantId, applicationNo, userType, args) => {
    const response = await GCSearch.application(tenantId, { applicationNumber: applicationNo, ...args });

    return {
      tenantId: response?.tenantId,
      applicationDetails: GCSearch.BookingDetails({ application: response, t }),
      applicationData: response,
      transformToAppDetailsForEmployee: GCSearch.BookingDetails,
    };
  },
};

export default GCSearch;
