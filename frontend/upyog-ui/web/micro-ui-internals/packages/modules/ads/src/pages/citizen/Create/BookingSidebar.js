import React from "react";
import { Card, CardSubHeader, LinkButton } from "@nudmcdgnpm/digit-ui-react-components";
import ADSCartAndCancellationPolicyDetails from "../../../components/ADSCartAndCancellationPolicyDetails";
import ADSRequiredDoc from "../../../pageComponents/ADSRequiredDoc";

/**
 * Shared sidebar for Booking Details and Summary showing selected ad slots,
 * policy/price actions, and required document guidance.
 *
 * @param {Object} props Component props.
 * @param {Object} props.adslist Selected advertisement cart state.
 * @param {Function} props.t Translation function.
 * @param {Function} props.onSearch Callback to return to slot search.
 * @returns {React.ReactElement} Sidebar panel.
 */
export default function BookingSidebar({ adslist, t, onSearch }) {
  const cartDetails = adslist?.cartDetails || [];

  return (
    <aside className="ads-flow-aside">
      <Card className="ads-flow-card ads-flow-panel">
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
      </Card>
      <ADSRequiredDoc embedded t={t} formData={{ adslist }} />
    </aside>
  );
}
