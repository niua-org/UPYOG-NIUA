import { Card, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";
import ChbCancellationPolicy from "../../../components/ChbCancellationPolicy";
import CHBRequiredDoc from "../../../pageComponents/CHBRequiredDoc";

// Booking Details and Summary share the same selected venue, terms, and document guidance.
export default function BookingSidebar({ venue, t, onSearch, priceTarget }) {
  return (
      <aside className="chb-flow-aside">
        <Card className="chb-flow-card chb-flow-panel">
          <small className="chb-flow-accent">{t("CHB_SELECTED_VENUE")}</small>
          <h2>{venue.venueName?.value}</h2>
          <p>{venue.venueName?.address}</p>
          <dl>
            <div><dt>{t("CHB_BOOKING_DATE")}</dt><dd>{venue.bookingSlotDetails.map((slot) => slot.bookingDate).join(", ")}</dd></div>
            <div><dt>{t("CHB_VENUE_SLOTS")}</dt><dd>{venue.searchData?.fromTime} – {venue.searchData?.toTime}</dd></div>
            <div><dt>{t("CHB_HALL_CODE_LABEL")}</dt><dd>{venue.searchData?.unitCode}</dd></div>
          </dl>
          <ChbCancellationPolicy slotDetail={venue.bookingSlotDetails} SlotSearchData={venue} priceTarget={priceTarget} />
          <SubmitBar className="chb-flow-link" onSubmit={onSearch} label={t("CHB_CHANGE_VENUE_OR_DATE")} />
        </Card>
        <CHBRequiredDoc embedded t={t} formData={{ slotlist: venue }} />
      </aside>
  );
}
