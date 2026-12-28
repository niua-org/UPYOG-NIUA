import React from "react";
import { Close, Modal } from "@nudmcdgnpm/digit-ui-react-components";

const venueFields = [
  ["CHB_VENUE_NAME", "value"],
  ["CHB_ADDRESS", "address"],
  ["CHB_GEO_LOCATION", "geoLocation"],
  ["CHB_CONTACT", "contactDetails"],
  ["CHB_DESCRIPTION", "venueDescription"],
];

const VenueDetails = ({ venueData, setShowDetails, t }) => {
  if (!venueData) return null;

  const close = () => setShowDetails(false);
  const terms = venueData.termsAndCondition?.split(/\r?\n/).map((line) => line.trim()).filter(Boolean) ?? [];

  return (
    <div role="dialog" aria-modal="true" aria-labelledby="chb-venue-details-title" onKeyDown={(event) => {
      if (event.key === "Escape") close();
    }}>
      <Modal
        headerBarMain={<h2 id="chb-venue-details-title">{t("CHB_VENUE_DETAILS")}</h2>}
        headerBarEnd={
          <button type="button" className="chb-venue-details-close icon-bg-secondary"
            aria-label={t("CS_COMMON_CLOSE")} onClick={close} autoFocus>
            <span aria-hidden="true"><Close /></span>
          </button>
        }
        popupModuleActionBarStyles={{ display: "none" }}
        hideSubmit
      >
        <div className="chb-venue-details">
          <dl className="chb-venue-details-fields">
            {venueFields.map(([label, field]) => (
              <div key={field} className={field === "value" || field === "venueDescription" ? "chb-flow-wide" : undefined}>
                <dt>{t(label)}</dt>
                <dd>{venueData[field] || t("CS_NA")}</dd>
              </div>
            ))}
          </dl>
          {terms.length > 0 && (
            <section className="chb-venue-details-terms">
              <h3>{t("CHB_TERMS_AND_CONDITIONS")}</h3>
              {terms.map((line, index) => <p key={index}>{line}</p>)}
            </section>
          )}
        </div>
      </Modal>
    </div>
  );
};

export default VenueDetails;
