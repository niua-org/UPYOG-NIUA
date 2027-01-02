import { Card, CardSubHeader, SubmitBar, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import { getSlotSearchCriteria } from "../../../utils";

/**
 * Renders an individual advertisement booking summary card in My Bookings with payment and detail links.
 *
 * @param {Object} props Component props.
 * @param {Object} props.application Advertisement booking application record.
 * @param {string} props.tenantId Current tenant ID.
 * @param {string} props.buttonLabel Label for the view-details action button.
 * @returns {React.ReactElement} Booking summary card.
 */
const AdsApplication = ({ application, tenantId, buttonLabel }) => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const [showToast, setShowToast] = useState(null);
  const slotSearchData = Digit.Hooks.ads.useADSSlotSearch();

  const getBookingDateRange = (bookingSlotDetails) => {
    if (!bookingSlotDetails || bookingSlotDetails.length === 0) {
      return t("CS_NA");
    }
    const startDate = bookingSlotDetails[0]?.bookingDate;
    const endDate = bookingSlotDetails[bookingSlotDetails.length - 1]?.bookingDate;
    if (startDate === endDate) {
      return startDate;
    }
    return startDate && endDate ? `${startDate}  -  ${endDate}` : t("CS_NA");
  };

  // Fetch full application details and verify slot availability before redirecting to payment.
  const handleMakePayment = async () => {
    try {
      const detailRes = await Digit.ADSServices.detailSearch({
        tenantId,
        filters: { bookingNo: application?.bookingNo },
      });
      const fullApplication = detailRes?.bookingApplication?.[0] || application;
      const detailFormdata = {
        advertisementSlotSearchCriteria: getSlotSearchCriteria(
          fullApplication?.cartDetails,
          tenantId,
          {},
          undefined,
          fullApplication?.bookingId
        ),
      };
      const result = await slotSearchData.mutateAsync(detailFormdata);
      const SlotSearchData = {
        bookingId: fullApplication?.bookingId,
        tenantId,
        cartDetails: fullApplication?.cartDetails,
      };
      const isSlotBooked = result?.advertisementSlotAvailabiltityDetails?.some((slot) => slot.slotStaus === "BOOKED");
      const timerValue = result?.timerValue;
      if (isSlotBooked) {
        setShowToast({ error: true, label: t("ADS_ADVERTISEMENT_ALREADY_BOOKED") });
      } else {
        navigate(`/upyog-ui/citizen/payment/my-bills/${"adv-services"}/${application?.bookingNo}`, {
          state: {
            tenantId: application?.tenantId,
            bookingNo: application?.bookingNo,
            timerValue,
            SlotSearchData,
          },
        });
      }
    } catch (error) {
      setShowToast({ error: true, label: t("CS_SOMETHING_WENT_WRONG") });
    }
  };

  useEffect(() => {
    if (!showToast) return undefined;
    const timer = setTimeout(() => setShowToast(null), 2000);
    return () => clearTimeout(timer);
  }, [showToast]);

  const status = application?.bookingStatus;
  const canPay = ["BOOKING_CREATED", "PAYMENT_FAILED", "PENDING_FOR_PAYMENT"].includes(status);
  const statusClass =
    { BOOKED: "ads-flow-success", CANCELLED: "ads-flow-error", PAYMENT_FAILED: "ads-flow-error", BOOKING_EXPIRED: "ads-flow-error" }[status] ||
    "";

  return (
    <Card className="ads-flow-card ads-booking-result">
      <div className="ads-flow-card-heading ads-flow-actions">
        <div>
          <small>{t("ADS_BOOKING_NO")}</small>
          <CardSubHeader>{application?.bookingNo}</CardSubHeader>
        </div>
        {status && (
          <span className={`ads-booking-status ${statusClass}`} aria-label={`${t("PT_COMMON_TABLE_COL_STATUS_LABEL")}: ${t(status)}`}>
            {t(status)}
          </span>
        )}
      </div>

      <dl className="ads-flow-panel ads-booking-facts">
        <div>
          <dt>{t("ADS_APPLICANT_NAME")}</dt>
          <dd>{application?.applicantDetail?.applicantName || t("CS_NA")}</dd>
        </div>
        <div>
          <dt>{t("ADS_BOOKING_DATE")}</dt>
          <dd>{getBookingDateRange(application?.cartDetails)}</dd>
        </div>
      </dl>

      <div className="ads-flow-panel ads-flow-buttons ads-booking-result-actions">
        <Link className="ads-flow-button" to={`/upyog-ui/citizen/ads/application/${application?.bookingNo}/${application?.tenantId}`}>
          {buttonLabel}
        </Link>
        {canPay && (
          <SubmitBar
            className="ads-flow-primary"
            label={t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")}
            onSubmit={handleMakePayment}
          />
        )}
      </div>
      {showToast && (
        <Toast error={showToast.error} warning={showToast.warning} label={t(showToast.label)} onClose={() => setShowToast(null)} />
      )}
    </Card>
  );
};

export default AdsApplication;
