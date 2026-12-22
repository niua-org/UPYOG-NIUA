import React from "react";
import FormStep from "./FormStep";

const AddressCell = ({ label, value }) => (
  <div className="property-address-details-cell">
    <p className="property-address-details-label">{label}</p>
    <p className="property-address-details-value">{value}</p>
  </div>
);

/**
 * Read-only property address card.
 * Pass the PT `property.address` object as `propertyAddress`.
 *
 * Usage:
 * <PropertyAddressDetails t={t} propertyAddress={property.address} labels={labels} />
 *
 * Wizard usage:
 * <PropertyAddressDetails t={t} propertyAddress={property.address} labels={labels} config={config} onSelect={goNext} />
 */
const PropertyAddressDetails = ({
  t,
  propertyAddress,
  labels,
  config,
  onSelect,
  isDisabled,
}) => {
  const locality = propertyAddress.locality;
  const localityCode = typeof locality === "object" ? locality.code : locality;
  const localityText = localityCode ? t(localityCode) : "";

  const card = (
    <div className="property-address-details-card">
      <div className="property-address-details-grid">
        {propertyAddress.doorNo && <AddressCell label={t(labels.doorNo)} value={propertyAddress.doorNo} />}
        {propertyAddress.buildingName && <AddressCell label={t(labels.buildingName)} value={propertyAddress.buildingName} />}
        {propertyAddress.street && <AddressCell label={t(labels.street)} value={propertyAddress.street} />}
        {localityText && <AddressCell label={t(labels.locality)} value={localityText} />}
        {propertyAddress.landmark && <AddressCell label={t(labels.landmark)} value={propertyAddress.landmark} />}
        {propertyAddress.city && <AddressCell label={t(labels.city)} value={propertyAddress.city} />}
        {propertyAddress.pincode && <AddressCell label={t(labels.pincode)} value={propertyAddress.pincode} />}
      </div>
    </div>
  );

  if (config && onSelect) {
    return (
      <FormStep config={config} onSelect={onSelect} t={t} isDisabled={isDisabled}>
        {card}
      </FormStep>
    );
  }

  return card;
};

export default PropertyAddressDetails;
