const checkForNotNull = (value = "") => value !== null && value !== undefined && value !== "";

const checkForNA = (value = "") => (checkForNotNull(value) ? value : "COMMON_NA");

/**
 * Builds an AddressV2 payload object from the given address.
 *
 * @param {Object} [address={}] Source AddressV2 object.
 * @param {string} [address.houseNumber] House or door number.
 * @param {string} [address.houseName] House or building name.
 * @param {string} [address.streetName] Street name.
 * @param {string} [address.address] Primary address line.
 * @param {string} [address.address2] Secondary address line.
 * @param {string} [address.landmark] Nearby landmark.
 * @param {string} [address.city] City code or name.
 * @param {string} [address.ward] Ward identifier.
 * @param {string} [address.pinCode] Postal / PIN code.
 * @param {string} [address.type] Address type enum value (e.g., `"HOME"`, `"WORK"`, `"OTHER"`).
 * @param {string} [address.locality] Locality code.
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
    houseNumber: checkForNA(address.houseNumber),
    houseName: checkForNA(address.houseName),
    streetName: checkForNA(address.streetName),
    address: checkForNA(address.address),
    address2: checkForNA(address.address2),
    landmark: checkForNA(address.landmark),
    city: checkForNA(address.city),
    ward: checkForNA(address.ward),
    pinCode: checkForNA(address.pinCode),
    type: address.type || "OTHER",
    locality: checkForNA(address.locality),
  };
};
