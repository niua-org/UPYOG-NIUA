import React, { useId, useState } from "react";
import { createPortal } from "react-dom";
import { LocationSearch, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";

const GIS = ({ t, formData = {}, onClose, onSave }) => {
  const [location, setLocation] = useState(formData?.address?.location || {});
  const tenants = Digit.Hooks.sv.useTenants();
  const titleId = useId();

  const handleLocationChange = (code, selectedLocation) => {
    const inServiceArea = tenants?.some((tenant) => tenant.pincode?.some((pincode) => pincode == code));
    setLocation(inServiceArea ? selectedLocation : {});
  };

  const handleKeyDown = (event) => {
    if (event.key === "Escape" && event.target.tagName !== "INPUT") onClose();
  };

  return createPortal(
    <div className="sv-citizen-map-overlay" onKeyDown={handleKeyDown}>
      <section className="sv-citizen-dialog sv-citizen-map" role="dialog" aria-modal="true" aria-labelledby={titleId}>
        <div className="sv-citizen-dialog-header">
          <h2 id={titleId}>{t("SV_GIS_LABEL")}</h2>
          <button
            type="button"
            className="sv-citizen-dialog-close"
            aria-label={t("CS_COMMON_CLOSE")}
            onClick={onClose}
            autoFocus
          >×</button>
        </div>
        <div className="sv-citizen-dialog-body">
          <LocationSearch onChange={handleLocationChange} position={location} isPlaceRequired />
          <div className="sv-citizen-actions">
            <SubmitBar label={t("SV_PIN_LOCATION_LABEL")} onSubmit={() => onSave(location)} />
          </div>
        </div>
      </section>
    </div>,
    document.body
  );
};

export default GIS;
