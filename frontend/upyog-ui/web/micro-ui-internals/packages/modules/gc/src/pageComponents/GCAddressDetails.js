import React, { useState, useEffect } from "react";
import { FormStep, CardLabel, TextInput } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * GCAddressDetails Component
 *
 * Step 3 in the GC Application Wizard:
 * Displays the read-only Property Address in a single disabled TextInput field,
 * pre-filled from the PT Property selected in Step 1 while preserving structured
 * location attributes in the underlying form payload.
 */
const GCAddressDetails = ({ t, config = {}, onSelect, formData, addressData }) => {
  const [fullAddress, setFullAddress] = useState(
    () => addressData?.fullAddress || formData?.gcpropertylocdetails?.fullAddress || ""
  );

  useEffect(() => {
    const nextAddress = formData?.gcpropertylocdetails?.fullAddress || addressData?.fullAddress;
    if (nextAddress) {
      setFullAddress(nextAddress);
    }
  }, [addressData?.fullAddress, formData?.gcpropertylocdetails?.fullAddress]);

  const goNext = () => {
    const trimmedAddress = String(fullAddress || "").trim();
    const baseAddress = {
      ...(formData?.[config.key] || {}),
      ...(addressData || {}),
    };
    onSelect(
      config.key,
      {
        ...baseAddress,
        fullAddress: trimmedAddress,
        addressLine1: trimmedAddress,
      },
      false
    );
  };

  const isDisabled = !String(fullAddress || "").trim();

  return (
    <FormStep config={config} onSelect={goNext} t={t} isDisabled={isDisabled}>
      <div className="gc-wrapper">
        <div className="gc-address-input-wrap">
          <CardLabel>
            {t("GC_ADDRESS")} <span className="astericColor">*</span>
          </CardLabel>
          <TextInput
            name="fullAddress"
            value={fullAddress}
            onChange={(e) => setFullAddress(e.target.value)}
            disabled={false}
          />
        </div>
      </div>
    </FormStep>
  );
};

export default GCAddressDetails;
