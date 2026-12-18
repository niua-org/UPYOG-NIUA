import React, { useEffect, useState } from "react";
import { prefillCitizenProfile } from "../../../utils/citizenProfile";

export default function SVSavedAddress({ addresses, section, savedValue, review, renderForm, t }) {
  const [selection, setSelection] = useState(savedValue?.isAddressSame ? "same" : savedValue?.savedAddressId != null ? String(savedValue.savedAddressId) : savedValue ? "new" : "");
  const [previousSelection, setPreviousSelection] = useState("");
  const [newAddress, setNewAddress] = useState(savedValue?.savedAddressId ? {} : savedValue || {});
  const selected = addresses.find((address) => String(address.id) === selection);
  const isCurrent = section === "correspondenceAddress";
  const permanent = review.permanentAddress;
  const sameAsPermanent = isCurrent && selection === "same";
  const value = sameAsPermanent && permanent ? {
    caddressline1: permanent.addressline1,
    caddressline2: permanent.addressline2,
    chouseNo: permanent.houseNo,
    clandmark: permanent.landmark,
    cstreetName: permanent.streetName,
    cpincode: permanent.pincode,
    ccity: permanent.city,
    clocality: permanent.locality,
    isAddressSame: true,
  } : selected && {
    ...prefillCitizenProfile({
      addresses: [{ ...selected, addressType: isCurrent ? "CORRESPONDENCE" : "PERMANENT" }],
    })[section],
    savedAddressId: selected.id,
  };

  useEffect(() => {
    if (selection === "new") return;
    return review.register(section, () => {
      if (!value) return false;
      review.collect(section, value);
      return true;
    });
  }, [selection, value, section, review.register, review.collect]);

  useEffect(() => {
    if (!isCurrent && selection !== "new") review.setPermanentAddress(value || null);
  }, [isCurrent, selection, selected, review.setPermanentAddress]);

  return (
    <div className="sv-saved-address">
      <fieldset>
        <div className="sv-saved-address-actions">
          {isCurrent && (
            <label className="sv-booking-participation sv-saved-address-same">
              <input type="checkbox" checked={sameAsPermanent} onChange={({ target }) => {
                if (target.checked) setPreviousSelection(selection);
                setSelection(target.checked ? "same" : previousSelection);
              }} />
              <span>{t("SV_SAME_AS_PERMANENT_ADDRESS")}</span>
            </label>
          )}
          {!sameAsPermanent && (
            <label>
              <input type="radio" name={section + "-choice"} checked={selection === "new"}
                onChange={() => { setNewAddress({}); setSelection("new"); }} />
              <span>{t("SV_ADD_NEW_ADDRESS", { defaultValue: "Add new address" })}</span>
            </label>
          )}
        </div>
        {sameAsPermanent && (
          <div className="sv-saved-address-preview" role="status">
            {permanent ? [...new Set([
              permanent.houseNo, permanent.addressline1, permanent.addressline2, permanent.streetName,
              permanent.locality?.name || permanent.locality?.code, permanent.city?.name || permanent.city?.code, permanent.pincode,
            ].filter(Boolean))].join(", ") || t("SV_SELECT_PERMANENT_ADDRESS", { defaultValue: "Choose or enter a permanent address first." })
              : t("SV_SELECT_PERMANENT_ADDRESS", { defaultValue: "Choose or enter a permanent address first." })}
          </div>
        )}
        {!sameAsPermanent && (
          <div className="sv-saved-address-options">
            {addresses.map((address) => {
              const street = [...new Set([address.houseNumber, address.address, address.address2, address.streetName].filter(Boolean))].join(", ");
              const locality = [...new Set([address.locality, address.city, address.pinCode].filter(Boolean))].join(", ");
              return (
                <label key={address.id}>
                  <input type="radio" name={section + "-choice"} checked={selection === String(address.id)}
                    onChange={() => setSelection(String(address.id))} />
                  <span className="sv-saved-address-text">
                    <strong>{street || locality || t("SV_ADDRESS_DETAILS")}</strong>
                    {street && locality && <span>{locality}</span>}
                  </span>
                </label>
              );
            })}
          </div>
        )}
      </fieldset>
      {selection === "new"
        ? renderForm(newAddress)
        : <form data-sv-incomplete={!value} onSubmit={(event) => event.preventDefault()} />}
    </div>
  );
}
