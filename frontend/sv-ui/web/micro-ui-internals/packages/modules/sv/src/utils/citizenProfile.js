const normalize = (value) => String(value ?? "").trim();
const dateInput = (value) => {
  if (typeof value === "number") return new Date(value).toISOString().slice(0, 10);
  const date = normalize(value);
  const match = date.match(/^(\d{2})[/-](\d{2})[/-](\d{4})$/);
  return match ? `${match[3]}-${match[2]}-${match[1]}` : date.slice(0, 10);
};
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
  return profile;
}

export function prefillCitizenProfile(profile) {
  const [permanent, current] = addressesOf(profile);
  const addressFields = (address) => address ? {
    addressline1: address.address,
    addressline2: address.address2,
    houseNo: address.houseNumber,
    landmark: address.landmark,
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
        fatherName: profile.fatherName || profile.fatherOrHusbandName || "",
        userCategory: option(profile.userCategory),
      },
    },
    address: addressFields(permanent),
    correspondenceAddress: {
      caddressline1: currentAddress.addressline1,
      caddressline2: currentAddress.addressline2,
      chouseNo: currentAddress.houseNo,
      clandmark: currentAddress.landmark,
      cpincode: currentAddress.pincode,
      ccity: currentAddress.city,
      clocality: currentAddress.locality,
    },
  };
}

export function getCitizenProfileChanges(profile, values) {
  const vendor = values.owner?.vendorDetails || {};
  const defaults = prefillCitizenProfile(profile).owner.vendorDetails;
  const fields = {
    name: [vendor.vendorName, defaults.vendorName],
    emailId: [vendor.email, defaults.email],
    fatherName: [vendor.fatherName, defaults.fatherName],
    dob: [dateInput(vendor.vendorDateOfBirth), defaults.vendorDateOfBirth],
    gender: [genderCode(vendor.gender?.code), defaults.gender?.code],
  };
  const demographics = Object.fromEntries(Object.entries(fields)
    .filter(([, [current, previous]]) => normalize(current) !== normalize(previous))
    .map(([key, [current]]) => [key, normalize(current)]));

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
      pinCode: normalize(value.pincode),
      city: normalize(value.city?.code),
      locality: normalize(value.locality?.code),
    };
    const changed = Object.entries(address).some(([key, entry]) => key !== "addressType" && entry !== normalize(previous?.[key]));
    return { previous, address, changed };
  });

  return { demographics, addresses, changed: Object.keys(demographics).length > 0 || addresses.some(({ changed }) => changed) };
}

export async function saveCitizenProfileChanges(profile, changes, tenantId) {
  if (Object.keys(changes.demographics).length) {
    const { dob, ...demographics } = changes.demographics;
    await request("profile/_update", {
      profile: {
        uuid: profile.uuid,
        tenantId,
        ...demographics,
        ...(dob ? { dob: dob.split("-").reverse().join("/") } : {}),
      },
    });
  }

  const ids = [];
  for (const { previous, address, changed } of changes.addresses) {
    if (!changed) {
      ids.push(previous?.uuid);
      continue;
    }
    const changesLockedField = ["city", "locality", "houseNumber", "pinCode"].some((key) =>
      normalize(previous?.[key]) !== address[key]);
    const addressId = changesLockedField ? undefined : previous?.uuid;
    const response = await request(addressId ? "address/_update" : "address/_create", {
      uuid: profile.uuid,
      addressId,
      address: { ...address, tenantId, ...(addressId && previous?.filestoreId ? { filestoreId: previous.filestoreId } : {}) },
    });
    const id = response?.address?.[0]?.uuid;
    if (!id) throw new Error("The updated address ID was not returned");
    ids.push(id);
  }
  return { vendorUuid: profile.uuid, permanentAddressId: ids[0], correspondenceAddressId: ids[1] };
}
