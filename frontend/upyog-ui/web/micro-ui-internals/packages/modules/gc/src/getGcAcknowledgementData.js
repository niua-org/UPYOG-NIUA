const capitalize = (text = "") => text.charAt(0).toUpperCase() + text.slice(1);

const getTenantName = (tenantInfo, t) => {
  const ulbName = tenantInfo?.i18nKey ? t(tenantInfo.i18nKey) : "";
  const ulbGrade = tenantInfo?.city?.ulbGrade;

  if (!ulbGrade) return ulbName;

  const translatedGrade = t(`ULBGRADE_${ulbGrade.toUpperCase().replace(/ |\./g, "_")}`);
  const formattedGrade = translatedGrade.toLowerCase().split(" ").map(capitalize).join(" ");
  return `${ulbName} ${formattedGrade}`.trim();
};

const getValue = (value, t) => {
  if (value === null || value === undefined || value === "") return t("CS_NA");

  if (typeof value === "object") {
    const translatedValue = value.i18nKey || value.code || value.value || value.name;
    return translatedValue ? t(translatedValue) : t("CS_NA");
  }

  return t(String(value));
};

/**
 * Shapes a Garbage Collection application into the common acknowledgement-PDF format.
 * Supports both single & multi-application payloads as per UPYOG Garbage Service HLD.
 */
const getGcAcknowledgementData = async (application = {}, tenantInfo, t) => {
  const appObj = application?.garbageApplications?.[0] || application || {};
  const applicant = appObj?.applicantDetails?.[0] || {};
  const propertyLocation = appObj?.propertyLocation || {};
  const garbageSpec = appObj?.garbageSpecification || {};
  const oldGarbageId = appObj?.oldGarbageNo || garbageSpec?.oldGarbageNo;
  const floorNo = garbageSpec?.floorNo;

  return {
    t,
    tenantId: tenantInfo?.code || appObj?.tenantId,
    name: getTenantName(tenantInfo, t),
    email: getValue(tenantInfo?.emailId, t),
    applicationNumber: getValue(appObj?.applicationNo, t),
    phoneNumber: getValue(tenantInfo?.contactNumber, t),
    heading: t("GC_APPLICATION_DETAILS"),
    details: [
      {
        title: t("ES_APPLICANT_DETAILS"),
        values: [
          { title: t("GC_APPLICANT_NAME"), value: getValue(applicant?.name, t) },
          { title: t("GC_MOBILE_NUMBER"), value: getValue(applicant?.mobileNumber, t) },
          { title: t("GC_ALT_MOBILE_NUMBER"), value: getValue(applicant?.alternateNumber, t) },
          { title: t("GC_EMAIL_ID"), value: getValue(applicant?.emailId, t) },
        ],
      },
      {
        title: t("GC_PROPERTY_LOCATION_DETAILS"),
        values: [
          { title: t("GC_PROPERTY_ID"), value: getValue(appObj?.propertyId || propertyLocation?.propertyId, t) },
          { title: t("GC_HOUSE_NO"), value: getValue(propertyLocation?.houseNo, t) },
          { title: t("GC_BUILDING_NAME"), value: getValue(propertyLocation?.houseName, t) },
          { title: t("GC_STREET_NAME"), value: getValue(propertyLocation?.streetName, t) },
          { title: t("GC_ADDRESS_LINE1"), value: getValue(propertyLocation?.addressline1, t) },
          { title: t("GC_ADDRESS_LINE2"), value: getValue(propertyLocation?.addressline2, t) },
          { title: t("GC_LANDMARK"), value: getValue(propertyLocation?.landmark, t) },
          { title: t("GC_CITY"), value: getValue(propertyLocation?.city, t) },
          { title: t("GC_LOCALITY"), value: getValue(propertyLocation?.locality, t) },
          { title: t("GC_ADDRESS_PINCODE"), value: getValue(propertyLocation?.pincode, t) },
        ],
      },
      {
        title: t("GC_GARBAGE_SPECIFICATIONS"),
        values: [
          { title: t("GC_OLD_GARBAGE_ID"), value: getValue(oldGarbageId, t) },
          { title: t("GC_TYPE_OF_COLLECTION"), value: getValue(garbageSpec?.collectionType, t) },
          { title: t("GC_OWNER_OR_TENANT"), value: getValue(garbageSpec?.propertyType, t) },
          ...(floorNo
            ? [{
                title: t("GC_FLOOR_UNIT") || "Assigned Floor",
                value: getValue(
                  floorNo === "0"
                    ? (t("GC_FLOOR_GROUND") || "Ground Floor")
                    : floorNo === "0-B"
                    ? (t("GC_FLOOR_0_UNIT_2") || "Ground Floor - Portion / Unit 2 (0-B)")
                    : `${floorNo} Floor`,
                  t
                ),
              }]
            : []),
          { title: t("GC_NAME"), value: getValue(applicant?.name, t) },
          { title: t("GC_PHONE_NUMBER"), value: getValue(applicant?.mobileNumber, t) },
          { title: t("GC_GENDER"), value: getValue(applicant?.gender, t) },
          { title: t("GC_EMAIL"), value: getValue(applicant?.emailId, t) },
          { title: t("GC_CATEGORY"), value: getValue(garbageSpec?.category, t) },
          { title: t("GC_SUB_CATEGORY"), value: getValue(garbageSpec?.subCategory, t) },
          { title: t("GC_SUB_CATEGORY_TYPE"), value: getValue(garbageSpec?.subCategoryType, t) },
          { title: t("GC_SPECIAL_CATEGORY"), value: getValue(garbageSpec?.specialCategory, t) },
          { title: t("GC_IS_INHERITANCE"), value: garbageSpec?.isInheritance ? t("YES") : t("NO") },
          { title: t("GC_NO_OF_UNITS"), value: getValue(garbageSpec?.no_of_units, t) },
        ],
      },
    ],
  };
};

export default getGcAcknowledgementData;
