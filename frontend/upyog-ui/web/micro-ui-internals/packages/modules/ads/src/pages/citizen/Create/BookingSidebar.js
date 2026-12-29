import React from "react";
import { CardSubHeader, LinkButton } from "@nudmcdgnpm/digit-ui-react-components";
import ADSCartAndCancellationPolicyDetails from "../../../components/ADSCartAndCancellationPolicyDetails";
import ADSRequiredDoc from "../../../pageComponents/ADSRequiredDoc";

// Booking Details and Summary share the same selected ad cart, policy, and document guidance.
export default function BookingSidebar({ adslist, t, onSearch }) {
  const cartDetails = adslist?.cartDetails || [];

  return (
    <aside className="ads-flow-aside">
      <section className="ads-flow-card ads-flow-panel">
        <small className="ads-flow-accent">
          {t("ADS_SELECTED_SLOTS")}
        </small>
        <CardSubHeader>{t("ADS_CART_DETAILS")} ({cartDetails.length})</CardSubHeader>
        <dl>
          {cartDetails.map((slot, idx) => (
            <div key={`${slot.addTypeCode || slot.addType}-${slot.bookingDate}-${idx}`}>
              <dt>{slot.addType} — {slot.location}</dt>
              <dd>{slot.bookingDate}</dd>
            </div>
          ))}
        </dl>
        <ADSCartAndCancellationPolicyDetails embedded />
        <LinkButton label={t("ADS_CHANGE_SLOT_OR_DATE")} className="ads-flow-link" onClick={onSearch} />
      </section>
      <ADSRequiredDoc embedded t={t} formData={{ adslist }} />
    </aside>
  );
}
