import { Card, CardSubHeader, Row, StatusTable, SubmitBar, CardText } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";
import ChbCancellationPolicy from "../../../components/ChbCancellationPolicy";
import CHBRequiredDoc from "../../../pageComponents/CHBRequiredDoc";

/**
 * Shows the selected venue, booking terms, and required documents beside the form.
 * @param {Object} props Sidebar props.
 * @param {Object} props.venue Selected venue, booking slots, and search details.
 * @param {function(string): string} props.t Translates booking labels.
 * @param {Function} props.onSearch Returns the user to venue search.
 * @param {HTMLElement|null} [props.priceTarget] Optional container for the price breakdown.
 * @returns {React.ReactElement} The booking sidebar.
 */
export default function BookingSidebar({ venue, t, onSearch, priceTarget }) {
  return (
      <aside className="chb-flow-aside">
        <Card className="chb-flow-card chb-flow-panel">
          <CardText className="chb-flow-accent small">{t("CHB_SELECTED_VENUE")}</CardText>
          <div className="chb-sidebar-venue-heading" role="heading" aria-level={2}>
            <CardSubHeader>{venue.venueName?.value}</CardSubHeader>
          </div>
          <CardText className="p">{venue.venueName?.address}</CardText>
          <div className="chb-sidebar-venue-facts">
            <StatusTable>
              <Row label={t("CHB_BOOKING_DATE")} text={venue.bookingSlotDetails.map((slot) => slot.bookingDate).join(", ")} />
              <Row label={t("CHB_VENUE_SLOTS")} text={[venue.searchData?.fromTime, venue.searchData?.toTime].join(" – ")} />
              <Row label={t("CHB_HALL_CODE_LABEL")} text={venue.searchData?.unitCode} />
            </StatusTable>
          </div>
          <ChbCancellationPolicy slotDetail={venue.bookingSlotDetails} SlotSearchData={venue} priceTarget={priceTarget} />
          <SubmitBar className="chb-flow-link" onSubmit={onSearch} label={t("CHB_CHANGE_VENUE_OR_DATE")} />
        </Card>
        <CHBRequiredDoc embedded t={t} formData={{ slotlist: venue }} />
      </aside>
  );
}
