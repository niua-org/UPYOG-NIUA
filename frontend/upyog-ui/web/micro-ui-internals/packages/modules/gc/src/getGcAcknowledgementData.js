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

const isTenantApplication = (app) => String(app.garbageSpecification.propertyType).toUpperCase() === "TENANT";

const collectApplications = (application) => {
  const list = application.garbageApplications;
  const flattened = list.flatMap((app) => [app, ...app.childGarbageApplications]);
  const seen = new Set();
  return flattened.filter((app) => {
    if (seen.has(app.applicationNo)) return false;
    seen.add(app.applicationNo);
    return true;
  });
};

/**
 * Shapes a Garbage Collection application into the common acknowledgement-PDF format.
 * Supports both single & multi-application payloads as per UPYOG Garbage Service HLD.
 */
const getGcAcknowledgementData = async (application, tenantInfo, t) => {
  const allApps = collectApplications(application);
  const ownerApps = allApps.filter((app) => !isTenantApplication(app));
  const tenantApps = allApps.filter((app) => isTenantApplication(app));
  const appObj = ownerApps[0] ? ownerApps[0] : allApps[0];
  const isTenantOnly = ownerApps.length === 0 && tenantApps.length > 0;
  const headerApplicationNos = [...ownerApps, ...tenantApps]
    .map((app) => app.applicationNo)
    .join(", ");

  const applicant = appObj.ownerDetails[0];
  const propertyLocation = appObj.propertyLocation;
  const garbageSpec = appObj.garbageSpecification;
  const oldGarbageId = garbageSpec.oldGarbageNo;
  const collectionType = garbageSpec.collectionType;
  const propertyType = garbageSpec.propertyType;
  const unitCount = garbageSpec.no_of_units;
  const floorNo = appObj.floorNo;
  const ownerAddress = applicant.permanentAddress;
  const relationship = applicant.relationShipType;

  const identityRows = [
    ...ownerApps.flatMap((ownerApp) => [
      { title: t("GC_OWNER_APPLICATION_NUMBER"), value: getValue(ownerApp?.applicationNo, t) },
      { title: t("GC_OWNER_GARBAGE_NUMBER"), value: getValue(ownerApp?.garbageNo, t) },
    ]),
    ...tenantApps.flatMap((tenantApp) => {
      const floor = tenantApp.floorNo;
      const floorSuffix = floor !== null && floor !== undefined && floor !== "" ? ` (${t("GC_FLOOR_UNIT")}: ${formatFloor(floor, t)})` : "";
      return [
        { title: `${t("GC_TENANT_APPLICATION_NUMBER")}${floorSuffix}`, value: getValue(tenantApp?.applicationNo, t) },
        { title: `${t("GC_TENANT_GARBAGE_NUMBER")}${floorSuffix}`, value: getValue(tenantApp?.garbageNo, t) },
      ];
    }),
  ];

  const details = [
    {
      title: t("GC_APPLICATION_DETAILS"),
      values: [
        ...identityRows,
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
      title: t(isTenantOnly ? "GC_TENANT_DETAILS" : "GC_OWNER_DETAILS"),
      values: [
        { title: t(isTenantOnly ? "GC_TENANT_NAME" : "GC_OWNER_NAME"), value: getValue(applicant.applicantName, t) },
        { title: t(isTenantOnly ? "GC_TENANT_MOBILE_NO" : "GC_MOBILE_NUMBER"), value: getValue(applicant.mobileNumber, t) },
        ...(applicant?.alternateNumber
          ? [{ title: t("GC_ALT_MOBILE_NUMBER"), value: getValue(applicant.alternateNumber, t) }]
          : []),
        { title: t(isTenantOnly ? "GC_TENANT_EMAIL_ID" : "GC_EMAIL_ID"), value: getValue(applicant.emailId, t) },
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
      const tApplicant = tApp.ownerDetails[0];
      const tSpec = tApp.garbageSpecification;
      const tFloor = tApp.floorNo;
      return {
        title: `${t("GC_TENANT_APPLICATION")} ${idx + 1} - ${tApplicant.applicantName}`,
        values: [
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
    tenantId: tenantInfo.code,
    name: getTenantName(tenantInfo, t),
    email: getValue(tenantInfo.emailId, t),
    applicationNumber: getValue(headerApplicationNos, t),
    phoneNumber: getValue(tenantInfo?.contactNumber, t),
    heading: t("GC_APPLICATION_DETAILS"),
    details,
  };
};

export default getGcAcknowledgementData;
