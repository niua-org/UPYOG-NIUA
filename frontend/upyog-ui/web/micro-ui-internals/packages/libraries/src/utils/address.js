const checkForNotNull = (value = "") => value !== null && value !== undefined && value !== "";

const checkForNA = (value = "") => (checkForNotNull(value) ? value : "COMMON_NA");

/**
 * Builds an AddressV2 payload object from the given address.
 *
 * @param {Object} [address={}] Source address form object.
 * @param {string} [address.houseNo] House or door number.
 * @param {string} [address.houseName] House or building name.
 * @param {string} [address.streetName] Street name.
 * @param {string} [address.addressLine1] Primary address line.
 * @param {string} [address.addressLine2] Secondary address line.
 * @param {string} [address.landmark] Nearby landmark.
 * @param {{ city?: { name?: string } }} [address.city] City selection object.
 * @param {string} [address.ward] Ward identifier.
 * @param {string} [address.pincode] Postal / PIN code.
 * @param {string} [address.type] Address type enum value (defaults to `"OTHER"`).
 * @param {{ code?: string }} [address.locality] Locality selection object.
 * @returns {{
 *   houseNumber: string,
 *   houseName: string,
 *   streetName: string,
 *   address: string,
 *   address2: string,
 *   landmark: string,
 *   city: string,
 *   ward: string,
 *   pinCode: string,
 *   type: string,
 *   locality: string
 * }|null} Normalized AddressV2 payload object, or `null` if `address` is not an object.
 */
export const getAddressPayload = (address = {}) => {
  if (!address || typeof address !== "object") {
    return null;
  }

  return {
    houseNumber: address.houseNo,
    houseName: address.houseName,
    streetName: address.streetName,
    address: address.addressLine1,
    address2: address.addressLine2,
    landmark: address.landmark,
    city: address.city?.city?.name,
    ward: address.ward,
    pinCode: address.pincode,
    type: address.type || "OTHER",
    locality: address.locality?.code,
  };
};

const DEFAULT_ADDRESS_LABELS = {
  houseNumber: "COMMON_HOUSE_NO",
  houseName: "COMMON_HOUSE_NAME",
  streetName: "COMMON_STREET_NAME",
  address: "COMMON_ADDRESS_LINE1",
  address2: "COMMON_ADDRESS_LINE2",
  city: "COMMON_CITY",
  locality: "COMMON_LOCALITY",
  ward: "COMMON_WARD",
  pinCode: "COMMON_ADDRESS_PINCODE",
  landmark: "COMMON_LANDMARK",
};

/**
 * Returns formatted address display items for UI tables and acknowledgement PDFs.
 *
 * @param {Object} [address={}] Source AddressV2 object.
 * @param {Function} t Translation function from `useTranslation`.
 * @returns {Array<{ key: string, title: string, value: string }>} Formatted address rows.
 */
export const getAddressDisplayRows = (address = {}, t) =>
  Object.keys(DEFAULT_ADDRESS_LABELS).map((key) => ({
    key,
    title: t(DEFAULT_ADDRESS_LABELS[key]),
    value: t(checkForNA(address?.[key])),
  }));
