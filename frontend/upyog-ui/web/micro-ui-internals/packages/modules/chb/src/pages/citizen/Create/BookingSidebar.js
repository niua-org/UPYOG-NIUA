import React from "react";
import ChbCancellationPolicy from "../../../components/ChbCancellationPolicy";
import CHBRequiredDoc from "../../../pageComponents/CHBRequiredDoc";

// Booking Details and Summary share the same selected venue, terms, and document guidance.
export default function BookingSidebar({ venue, t, onSearch, priceTarget }) {
  return (
      <aside className="chb-flow-aside">
        <section className="chb-flow-card chb-flow-panel">
          <small className="chb-flow-accent">YOUR SELECTED VENUE</small>
          <h2>{venue.venueName?.value}</h2>
          <p>{venue.venueName?.address}</p>
          <dl>
            <div><dt>Booking Date</dt><dd>{venue.bookingSlotDetails.map((slot) => slot.bookingDate).join(", ")}</dd></div>
            <div><dt>Venue Slots</dt><dd>{venue.searchData?.fromTime} – {venue.searchData?.toTime}</dd></div>
            <div><dt>Venue Codes</dt><dd>{venue.searchData?.unitCode}</dd></div>
          </dl>
          <ChbCancellationPolicy slotDetail={venue.bookingSlotDetails} SlotSearchData={venue} priceTarget={priceTarget} />
          <button type="button" className="chb-flow-link" onClick={onSearch}>← Change Venue Or Date</button>
        </section>
        <CHBRequiredDoc embedded t={t} formData={{ slotlist: venue }} />
      </aside>
  );
}
