const normalize = (value) => String(value ?? "").trim();
const dateInput = (value) => {
  const date = normalize(value);
  if (typeof value === "number" || /^-?\d{10,13}$/.test(date)) {
    const timestamp = new Date(Number(value));
    return Number.isFinite(timestamp.getTime()) ? timestamp.toISOString().slice(0, 10) : "";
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

export async function loadCitizenProfile(uuid, tenantId) {
  const response = await request("profile/_search", { uuid, tenantId, include: ["PROFILE", "ADDRESS"] });
  const profile = response?.user?.find((item) => item.uuid === uuid);
  if (!profile || response.errors?.length) throw new Error("Citizen profile could not be loaded completely");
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

  const permanent = values.address || {};
  const correspondence = values.correspondenceAddress || {};
  const current = correspondence.isAddressSame ? permanent : {
    addressline1: correspondence.caddressline1,
    addressline2: correspondence.caddressline2,
    houseNo: correspondence.chouseNo,
    landmark: correspondence.clandmark,
    pincode: correspondence.cpincode,
    city: correspondence.ccity,
    locality: correspondence.clocality,
  };

  const addresses = addressesOf(profile).map((previous, index) => {
    const value = index === 0 ? permanent : current;
    const address = {
      addressType: index === 0 ? "PERMANENT" : "CORRESPONDENCE",
      address: normalize(value.addressline1),
      address2: normalize(value.addressline2),
      houseNumber: normalize(value.houseNo),
      landmark: normalize(value.landmark),
      streetName: normalize(index === 0 ? permanent.streetName : correspondence.cstreetName ?? current.streetName),
      pinCode: normalize(value.pincode),
      city: normalize(value.city?.code),
      locality: normalize(value.locality?.code),
    };
    const changed = Object.entries(address).some(([key, entry]) => key !== "addressType" && entry !== normalize(previous?.[key]));
    return { previous, address, changed };
  });

  // Use inline application addresses whenever either address differs from the profile.
  const references = { vendorUuid: profile.uuid };
  if (addresses.every(({ previous, changed }) => previous?.uuid && !changed)) {
    references.permanentAddressId = addresses[0].previous.uuid;
    references.correspondenceAddressId = addresses[1].previous.uuid;
  }
  return { demographics, references };
}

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
