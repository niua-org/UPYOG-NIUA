import { formatFloor, formatDobDisplay } from "./utils";

const capitalize = (text = "") => text.charAt(0).toUpperCase() + text.slice(1);

const getTenantName = (tenantInfo, t) => {
  const ulbName = tenantInfo?.i18nKey ? t(tenantInfo.i18nKey) : "";
  const ulbGrade = tenantInfo?.city?.ulbGrade;

  if (!ulbGrade) return ulbName;

  const translatedGrade = t(`ULBGRADE_${ulbGrade.toUpperCase().replace(/ |\./g, "_")}`);
  const formattedGrade = translatedGrade.toLowerCase().split(" ").map(capitalize).join(" ");
  return `${ulbName} ${formattedGrade}`.trim();
};

const getValue = (value, t) => (value !== null && value !== undefined && value !== "" ? t(String(value)) : t("CS_NA"));

/**
 * Shapes a Garbage Collection application into the common acknowledgement-PDF format.
 * Supports both single & multi-application payloads as per UPYOG Garbage Service HLD.
 */
const getGcAcknowledgementData = async (application = {}, tenantInfo, t) => {
  const allApps =
    Array.isArray(application?.garbageApplications) && application.garbageApplications.length > 0
      ? application.garbageApplications
      : [application || {}];
  const appObj = allApps[0] || {};
  const tenantApps =
    allApps.length > 1
      ? allApps.slice(1)
      : Array.isArray(appObj?.childGarbageApplications)
      ? appObj.childGarbageApplications
      : [];

  const applicant = appObj?.ownerDetails?.[0] || {};
  const propertyLocation = appObj?.propertyLocation || {};
  const garbageSpec = appObj?.garbageSpecification || {};
  const isTenantApplication =
    appObj?.isOwner === false || String(garbageSpec?.propertyType || garbageSpec?.propertyOwnerType || "").toUpperCase() === "TENANT";
  const oldGarbageId = garbageSpec?.oldGarbageNo || garbageSpec?.oldGarbageId;
  const collectionType = garbageSpec?.collectionType || garbageSpec?.typeOfCollection;
  const propertyType = garbageSpec?.propertyType || garbageSpec?.propertyOwnerType;
  const unitCount = garbageSpec?.no_of_units ?? garbageSpec?.noOfUnits;
  const floorNo = appObj?.floorNo;
  const coOwners = Array.isArray(appObj?.additionalDetail?.coOwners) ? appObj.additionalDetail.coOwners : [];
  const primaryCoOwner = coOwners.find((o) => o?.isPrimary);
  const ownerAddress =
    applicant?.permanentAddress ||
    primaryCoOwner?.permanentAddress ||
    [propertyLocation?.houseNo, propertyLocation?.streetName, propertyLocation?.locality, propertyLocation?.city, propertyLocation?.pincode]
      .filter(Boolean)
      .join(", ");
  const relationship = applicant?.relationShipType || primaryCoOwner?.relationship || primaryCoOwner?.relationShipType;

  const details = [
    {
      title: t("GC_APPLICATION_DETAILS"),
      values: [
        { title: t("GC_APPLICATION_NUMBER_LABEL"), value: getValue(appObj?.applicationNo, t) },
        ...(appObj?.garbageNo ? [{ title: t("GC_GARBAGE_NUMBER_LABEL"), value: getValue(appObj.garbageNo, t) }] : []),
        { title: t("GC_PROPERTY_ID"), value: getValue(appObj?.propertyId, t) },
        { title: t("GC_APPLICATION_STATUS_LABEL"), value: appObj?.status ? t(`GC_STATUS_${appObj.status}`) : t("CS_NA") },
        ...(appObj?.connectionStatus
          ? [{ title: t("GC_CONNECTION_STATUS"), value: t(`GC_STATUS_${appObj.connectionStatus}`) }]
          : []),
        { title: t("GC_OWNER_OR_TENANT"), value: getValue(propertyType, t) },
        ...(floorNo !== null && floorNo !== undefined && floorNo !== ""
          ? [{ title: t("GC_FLOOR_UNIT"), value: formatFloor(floorNo, t) }]
          : []),
      ],
    },
    {
      title: t(isTenantApplication ? "GC_TENANT_DETAILS" : "GC_OWNER_DETAILS"),
      values: [
        { title: t(isTenantApplication ? "GC_TENANT_NAME" : "GC_OWNER_NAME"), value: getValue(applicant?.applicantName || appObj?.name, t) },
        { title: t(isTenantApplication ? "GC_TENANT_MOBILE_NO" : "GC_MOBILE_NUMBER"), value: getValue(applicant?.mobileNumber || appObj?.mobileNumber, t) },
        ...(applicant?.alternateNumber
          ? [{ title: t("GC_ALT_MOBILE_NUMBER"), value: getValue(applicant.alternateNumber, t) }]
          : []),
        { title: t(isTenantApplication ? "GC_TENANT_EMAIL_ID" : "GC_EMAIL_ID"), value: getValue(applicant?.emailId || appObj?.emailId, t) },
        { title: t("GC_DOB"), value: formatDobDisplay(applicant?.dateOfBirth) || t("CS_NA") },
        {
          title: t("GC_GENDER"),
          value: applicant?.gender ? t(`COMMON_GENDER_${applicant.gender}`) : t("CS_NA"),
        },
        { title: t("GC_GUARDIAN_NAME"), value: getValue(applicant?.guardianName, t) },
        {
          title: t("GC_RELATIONSHIP"),
          value: relationship ? t(`GC_RELATION_${relationship}`) : t("CS_NA"),
        },
        { title: t("GC_ADDRESS"), value: getValue(ownerAddress, t) },
      ],
    },
    {
      title: t("GC_GARBAGE_SPECIFICATIONS"),
      values: [
        ...(oldGarbageId ? [{ title: t("GC_OLD_GARBAGE_ID"), value: getValue(oldGarbageId, t) }] : []),
        { title: t("GC_TYPE_OF_COLLECTION"), value: getValue(collectionType, t) },
        { title: t("GC_CATEGORY"), value: getValue(garbageSpec?.category, t) },
        { title: t("GC_SUB_CATEGORY"), value: getValue(garbageSpec?.subCategory, t) },
        { title: t("GC_SUB_CATEGORY_TYPE"), value: getValue(garbageSpec?.subCategoryType, t) },
        { title: t("GC_SPECIAL_CATEGORY"), value: getValue(garbageSpec?.specialCategory, t) },
        { title: t("GC_NO_OF_UNITS"), value: getValue(unitCount, t) },
        { title: t("GC_IS_INHERITANCE"), value: garbageSpec?.isInheritance ? t("YES") : t("NO") },
      ],
    },
    ...tenantApps.map((tApp, idx) => {
      const tApplicant = tApp?.ownerDetails?.[0] || {};
      const tSpec = tApp?.garbageSpecification || {};
      const tFloor = tApp?.floorNo;
      return {
        title: `${t("GC_TENANT_APPLICATION")} ${idx + 1} - ${tApplicant?.applicantName || t("CS_NA")}`,
        values: [
          { title: t("GC_APPLICATION_NUMBER_LABEL"), value: getValue(tApp?.applicationNo, t) },
          ...(tApp?.garbageNo ? [{ title: t("GC_GARBAGE_NUMBER_LABEL"), value: getValue(tApp.garbageNo, t) }] : []),
          ...(tFloor !== null && tFloor !== undefined && tFloor !== ""
            ? [{ title: t("GC_FLOOR_UNIT"), value: formatFloor(tFloor, t) }]
            : []),
          { title: t("GC_TENANT_NAME"), value: getValue(tApplicant?.applicantName, t) },
          { title: t("GC_TENANT_MOBILE_NO"), value: getValue(tApplicant?.mobileNumber, t) },
          { title: t("GC_TENANT_EMAIL_ID"), value: getValue(tApplicant?.emailId, t) },
          { title: t("GC_APPLICATION_STATUS_LABEL"), value: tApp?.status ? t(`GC_STATUS_${tApp.status}`) : t("CS_NA") },
          ...(tApp?.connectionStatus
            ? [{ title: t("GC_CONNECTION_STATUS"), value: t(`GC_STATUS_${tApp.connectionStatus}`) }]
            : []),
          { title: t("GC_TYPE_OF_COLLECTION"), value: getValue(tSpec?.collectionType, t) },
          { title: t("GC_CATEGORY"), value: getValue(tSpec?.category, t) },
          { title: t("GC_SUB_CATEGORY"), value: getValue(tSpec?.subCategory, t) },
          { title: t("GC_SUB_CATEGORY_TYPE"), value: getValue(tSpec?.subCategoryType, t) },
        ],
      };
    }),
  ];

  return {
    t,
    tenantId: tenantInfo?.code || appObj?.tenantId,
    name: getTenantName(tenantInfo, t),
    email: getValue(tenantInfo?.emailId, t),
    applicationNumber: getValue(appObj?.applicationNo, t),
    phoneNumber: getValue(tenantInfo?.contactNumber, t),
    heading: t("GC_APPLICATION_DETAILS"),
    details,
  };
};

export default getGcAcknowledgementData;
