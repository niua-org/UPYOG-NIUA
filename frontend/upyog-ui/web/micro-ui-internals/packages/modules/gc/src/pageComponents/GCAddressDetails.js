import React from "react";
import { PropertyAddressDetails } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * GCAddressDetails Component
 *
 * Step 3 in the GC Application Wizard.
 * Shows the PT property address through the shared PropertyAddressDetails card.
 */
const GCAddressDetails = ({ t, config, onSelect, formData }) => {
  const location = formData.gcpropertylocdetails;
  const propertyAddress = location.propertyDetails.address;
  const fullAddress = location.fullAddress;

  const goNext = () => {
    onSelect(
      config.key,
      {
        ...formData[config.key],
        fullAddress,
        addressLine1: fullAddress,
      },
      false
    );
  };

  return (
    <PropertyAddressDetails
      t={t}
      propertyAddress={propertyAddress}
      labels={{
        doorNo: "GC_DOOR_NO",
        buildingName: "GC_BUILDING_NAME",
        street: "GC_STREET_NAME",
        locality: "GC_LOCALITY",
        landmark: "GC_LANDMARK",
        city: "GC_CITY",
        pincode: "GC_PINCODE",
      }}
      config={config}
      onSelect={goNext}
      isDisabled={!fullAddress}
    />
  );
};

export default GCAddressDetails;
