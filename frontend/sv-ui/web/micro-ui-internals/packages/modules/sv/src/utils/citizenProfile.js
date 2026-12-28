const normalize = (value) => String(value ?? "").trim();
const dateInput = (value) => {
  const date = normalize(value);
  if (typeof value === "number" || /^-?\d{10,13}$/.test(date)) {
    const timestamp = new Date(Number(value));
    if (!Number.isFinite(timestamp.getTime())) return "";
    const month = String(timestamp.getMonth() + 1).padStart(2, "0");
    const day = String(timestamp.getDate()).padStart(2, "0");
    return `${timestamp.getFullYear()}-${month}-${day}`;
  }
  const dayFirst = date.match(/^(\d{2})[/-](\d{2})[/-](\d{4})(?:$|[ T])/);
  if (dayFirst) return `${dayFirst[3]}-${dayFirst[2]}-${dayFirst[1]}`;
  return date.match(/^\d{4}-\d{2}-\d{2}(?:$|[ T])/) ? date.slice(0, 10) : "";
};
const parentName = (profile) =>
  normalize(profile?.fatherName) || normalize(profile?.fatherOrHusbandName) || normalize(profile?.guardian);
const genderCode = (value) => {
  const code = normalize(value).toUpperCase();
  return ({ M: "MALE", F: "FEMALE", O: "OTHERS", T: "TRANSGENDER" })[code] || code;
};
const option = (code, name = code) => code ? { code, name, value: name, i18nKey: name } : "";
const addressesOf = (profile) => ["PERMANENT", "CORRESPONDENCE"].map((type) =>
  (profile.addresses || []).find((address) => (address.addressType || address.type) === type));

const request = (path, data) => Digit.CustomService.getResponse({ url: `/user/${path}`, data, useCache: false });

/**
 * Loads the citizen from profile search. When demographics are requested, missing
 * DOB or parent name is looked up through user search. If that lookup fails,
 * the available profile is returned.
 * @param {string} uuid Citizen UUID.
 * @param {string} tenantId Tenant for the profile lookup.
 * @param {Object} [options] Sections to request.
 * @param {boolean} [options.addressOnly=false] Request addresses and skip demographic lookup.
 * @returns {Promise<Object>} The matching citizen record and requested sections.
 * @throws {Error} If profile search fails or returns no matching citizen.
 */
export async function loadCitizenProfile(uuid, tenantId, { addressOnly = false } = {}) {
  const response = await request("profile/_search", { uuid, tenantId, include: addressOnly ? ["ADDRESS"] : ["PROFILE", "ADDRESS"] });
  const profile = response?.user?.find((item) => item.uuid === uuid);
  if (!profile || response.errors?.length) throw new Error("Citizen profile could not be loaded completely");
  if (addressOnly) return profile;

  const dob = dateInput(profile.dob);
  const fatherName = parentName(profile);
  if (dob && fatherName) return profile;

  // My Profile reads the user search endpoint, which can still carry these fields on older deployments.
  try {
    const legacyResponse = await Digit.UserService.userSearch(Digit.ULBService.getCurrentTenantId() || tenantId, { uuid: [uuid] }, {});
    const legacyProfile = legacyResponse?.user?.find((item) => item.uuid === uuid);
    return {
      ...profile,
      dob: dob || dateInput(legacyProfile?.dob),
      fatherName: fatherName || parentName(legacyProfile),
    };
  } catch {
    return profile;
  }
}

/**
 * Maps citizen profile data to Street Vending form defaults.
 * @param {Object} profile Citizen record with demographics and saved addresses.
 * @returns {{owner: {vendorDetails: Object}, address: Object, correspondenceAddress: Object}}
 * Vendor and address defaults, including streetName and cstreetName when present.
 */
export function prefillCitizenProfile(profile) {
  const [permanent, current] = addressesOf(profile);
  const addressFields = (address) => address ? {
    addressline1: address.address,
    addressline2: address.address2,
    houseNo: address.houseNumber,
    landmark: address.landmark,
    streetName: address.streetName,
    pincode: address.pinCode,
    city: option(address.city),
    locality: option(address.locality),
  } : {};
  const currentAddress = addressFields(current);
  return {
    owner: {
      vendorDetails: {
        vendorName: profile.name || "",
        mobileNumber: profile.mobileNumber || "",
        email: profile.emailId || "",
        vendorDateOfBirth: dateInput(profile.dob),
        gender: option(genderCode(profile.gender)),
        fatherName: parentName(profile),
        userCategory: option(profile.userCategory),
      },
    },
    address: addressFields(permanent),
    correspondenceAddress: {
      caddressline1: currentAddress.addressline1,
      caddressline2: currentAddress.addressline2,
      chouseNo: currentAddress.houseNo,
      clandmark: currentAddress.landmark,
      cstreetName: currentAddress.streetName,
      cpincode: currentAddress.pincode,
      ccity: currentAddress.city,
      clocality: currentAddress.locality,
    },
  };
}

/**
 * Collects edited demographics that were missing from the citizen profile.
 * @param {Object} profile Original profile, including the citizen UUID.
 * @param {Object} values Current application form values and original field values.
 * @returns {{demographics: Object, references: Object}} Changed demographics and
 * vendor UUID with numeric IDs for any selected saved addresses.
 */
export function getCitizenProfileChanges(profile, values) {
  const vendor = values.owner?.vendorDetails || {};
  const defaults = prefillCitizenProfile(profile).owner.vendorDetails;
  const original = values.owner?.originalVendorFields || {};
  const fields = {
    name: ["vendorName", normalize],
    emailId: ["email", normalize],
    mobileNumber: ["mobileNumber", normalize],
    userCategory: ["userCategory", (value) => normalize(value?.code)],
    fatherName: ["fatherName", normalize],
    dob: ["vendorDateOfBirth", dateInput],
    gender: ["gender", (value) => genderCode(value?.code)],
  };
  const demographics = {};
  for (const [key, [field, normalizeField]] of Object.entries(fields)) {
    if (!Object.hasOwn(original, field) || normalizeField(defaults[field])) continue;
    const current = normalizeField(vendor[field]);
    if (current && current !== normalizeField(original[field])) demographics[key] = current;
  }

  return { demographics, references: getAddressReferences(profile.uuid, values) };
}

/** Checks that a saved address identifier can be sent as a positive numeric ID. */
export function isSavedAddressId(id) {
  if (typeof id === "number") return Number.isSafeInteger(id) && id > 0;
  return typeof id === "string" && /^[1-9]\d*$/.test(id) &&
    (id.length < 19 || (id.length === 19 && id <= "9223372036854775807"));
}

export function getAddressReferences(vendorUuid, values) {
  const references = { vendorUuid: vendorUuid };
  const permanentAddressId = values.address?.savedAddressId;
  const correspondenceAddressId = values.correspondenceAddress?.isAddressSame
    ? permanentAddressId
    : values.correspondenceAddress?.savedAddressId;
  if (isSavedAddressId(permanentAddressId)) references.permanentAddressId = permanentAddressId;
  if (isSavedAddressId(correspondenceAddressId)) references.correspondenceAddressId = correspondenceAddressId;
  return references;
}

/**
 * Updates profile demographics. Address references are passed through for application submission.
 * @param {Object} profile Citizen record to update.
 * @param {{demographics: Object, references: Object}} changes Profile diff and application references.
 * @param {string} tenantId Tenant for the update.
 * @returns {Promise<Object>} Application references.
 * @throws {Error} If the profile update request fails or the API reports errors.
 */
export async function saveCitizenProfileChanges(profile, changes, tenantId) {
  if (Object.keys(changes.demographics).length) {
    const { dob, ...demographics } = changes.demographics;
    const response = await request("profile/_update", {
      profile: {
        uuid: profile.uuid,
        tenantId,
        ...demographics,
        ...(dob ? { dob: dob.split("-").reverse().join("/") } : {}),
      },
    });
    if (response?.errors?.length || response?.Errors?.length) {
      throw new Error("Citizen profile could not be updated");
    }
  }

  return changes.references;
}
