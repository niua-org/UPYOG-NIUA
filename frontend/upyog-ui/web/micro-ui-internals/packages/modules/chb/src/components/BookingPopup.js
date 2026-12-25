import React, { useEffect, useRef, useState } from "react";
import { Close, Modal } from "@nudmcdgnpm/digit-ui-react-components";
import { ExistingBookingDetails } from "./ExistingBookingDetails";

/**
 * Lets the citizen reuse an existing booking's details or start a new booking.
 * @param {Object} props Dialog props.
 * @param {function(string): string} props.t Translates dialog labels.
 * @param {string} props.tenantId Tenant used for slot lookup.
 * @param {Function} props.closeModal Closes the dialog.
 * @param {Function} props.onSubmit Advances the booking flow.
 * @param {Function} props.setExistingDataSet Stores the selected booking data or new draft details.
 * @param {Object} props.searchData Selected venue, booking dates, and time slot.
 * @returns {React.ReactElement} The booking options dialog.
 */
const BookingPopup = ({ t, tenantId, closeModal, onSubmit, setExistingDataSet, searchData }) => {
  const [showExistingBookingDetails, setShowExistingBookingDetails] = useState(false);
  const [isDataSet, setIsDataSet] = useState(false);
  const closeButton = useRef(null);

  const { refetch } = Digit.Hooks.chb.useChbSlotSearch({
    tenantId,
    filters: {
      bookingId: "",
      venueCode: searchData.venueCode,
      bookingStartDate: searchData.bookingStartDate,
      bookingEndDate: searchData.bookingEndDate,
      unitCode: searchData.unitCode,
      isTimerRequired: true,
      fromTime: searchData.fromTime,
      toTime: searchData.toTime,
    },
    enabled: false,
  });

  async function startNewBooking() {
    const result = await refetch();
    setExistingDataSet({
      timervalue: { timervalue: result?.data?.timerValue || 0 },
      draftId: result?.data?.draftId || "",
    });
    setIsDataSet(true);
  }

  useEffect(() => {
    if (isDataSet) {
      onSubmit();
      setIsDataSet(false);
    }
  }, [isDataSet, onSubmit]);

  useEffect(() => {
    closeButton.current?.focus();
  }, [showExistingBookingDetails]);

  return (
    <div role="dialog" aria-modal="true" aria-labelledby="chb-booking-popup-title"
      onKeyDown={(event) => { if (event.key === "Escape") closeModal(); }}>
      <Modal
        headerBarMain={<h2 id="chb-booking-popup-title">{t(showExistingBookingDetails ? "CHB_MY_APPLICATION_HEADER" : "CHB_BOOKING_DETAILS")}</h2>}
        headerBarEnd={(
          <button className="icon-bg-secondary chb-venue-details-close" type="button"
            aria-label={t("CS_COMMON_CLOSE")} onClick={closeModal} ref={closeButton}>
            <Close />
          </button>
        )}
        popupModuleActionBarStyles={{ display: "none" }}
        hideSubmit
      >
        <div className="chb-booking-picker">
          {showExistingBookingDetails ? (
            <>
              <ExistingBookingDetails onSubmit={onSubmit} setExistingDataSet={setExistingDataSet} Searchdata={searchData} />
              <button type="button" className="chb-flow-button chb-booking-picker-back"
                onClick={() => setShowExistingBookingDetails(false)}>{t("CS_COMMON_BACK")}</button>
            </>
          ) : (
            <div className="chb-booking-picker-actions">
              <button type="button" className="chb-flow-button" onClick={() => setShowExistingBookingDetails(true)}>{t("USE_EXISTING_DETAILS")}</button>
              <button type="button" className="chb-flow-button chb-flow-primary" onClick={startNewBooking}>{t("FILL_NEW_DETAILS")}</button>
            </div>
          )}
        </div>
      </Modal>
    </div>
  );
};

export default BookingPopup;
