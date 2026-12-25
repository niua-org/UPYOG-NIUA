import { Card, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useState } from "react";

import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";


/**
 * ChbApplication Component
 * 
 * This component is responsible for rendering the details of a specific CHB application in the citizen portal.
 * It displays application details, handles slot search functionality, and manages toast notifications.
 * 
 * Props:
 * - `application`: The application object containing details such as booking ID, tenant ID, community hall code, and booking slot details.
 * - `tenantId`: The tenant ID associated with the application.
 * - `buttonLabel`: The label for the action button displayed in the component.
 * 
 * Hooks:
 * - `useTranslation`: Provides the `t` function for internationalization.
 * - `useHistory`: Provides navigation functionality within the application.
 * - `Digit.Hooks.chb.useChbSlotSearch`: Custom hook to fetch slot search data for the given application.
 * 
 * State Variables:
 * - `showToast`: State variable to manage the visibility of toast notifications.
 * 
 * Variables:
 * - `slotSearchData`: The fetched slot search data for the application.
 * - `refetch`: Function to manually trigger the slot search data fetch.
 * 
 * Logic:
 * - Initializes the `showToast` state to manage toast notifications.
 * - Uses the `useChbSlotSearch` hook to fetch slot search data based on the application details.
 *    - Filters include booking ID, community hall code, booking dates, and hall code.
 *    - The `enabled` flag is set to `false` to disable automatic fetching.
 * - Placeholder for timer logic to manage time remaining for the application (commented out).
 * 
 * Returns:
 * - A card component displaying the application details, with an action button and toast notifications.
 */
const ChbApplication = ({ application, tenantId, buttonLabel }) => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const [showToast, setShowToast] = useState(null);

  const isCancelled = application?.bookingStatus === "CANCELLED";

  const { data: recieptData } = Digit.Hooks.useRecieptSearch(
    {
      tenantId: tenantId || application?.tenantId,
      businessService: "chb-services",
      consumerCodes: application?.bookingNo,
      isEmployee: false,
    },
    { enabled: !!(isCancelled && application?.bookingNo) }
  );

  const payment = recieptData?.Payments?.[0];
  const isOnlinePayment = payment?.paymentMode === "ONLINE";
  const originalTxnId = payment?.transactionNumber;

  // Use the same refund API as detail pages for accurate pipeline status (INITIATED, SUCCESS, etc.)
  // bookingNo is included in params purely as a query-key discriminator so each card
  // in the list has a unique React Query cache entry (prevents shared-key collisions).
  const { data: refundData } = Digit.Hooks.useCustomAPIHook(
    "/pg-service/refund/v1/_search",
    {
      originalTxnId: originalTxnId || "",
      tenantId: payment?.tenantId || tenantId || application?.tenantId,
      bookingNo: application?.bookingNo,
    },
    {},
    {},
    {
      enabled: !!(isCancelled && isOnlinePayment && originalTxnId),
    }
  );

  const refund = refundData?.Refund?.[0] || refundData?.Refunds?.[0] || refundData?.[0];
  // Show exact refund pipeline status from the API (INITIATED, SUCCESS, etc.)
  const refundStatus = refund?.status || refund?.refundStatus || null;

  const { data: slotSearchData, refetch } = Digit.Hooks.chb.useChbSlotSearch({
    tenantId: application?.tenantId,
    filters: {
      bookingId:application?.bookingId,
      venueCode: application?.venueCode,
      bookingStartDate: application?.bookingSlotDetails?.[0]?.bookingDate,
      bookingEndDate: application?.bookingSlotDetails?.[application.bookingSlotDetails.length - 1]?.bookingDate,
      unitCode: application?.bookingSlotDetails?.[0]?.unitCode,
      isTimerRequired:true,
      fromTime:application?.bookingSlotDetails?.[0]?.bookingFromTime,
      toTime:application?.bookingSlotDetails?.[0]?.bookingToTime
    },
    enabled: false, // Disable automatic refetch
  });
 
  const getBookingDateRange = (bookingSlotDetails) => {
    if (!bookingSlotDetails || bookingSlotDetails.length === 0) {
      return t("CS_NA");
    }
    const startDate = bookingSlotDetails[0]?.bookingDate;
    const endDate = bookingSlotDetails[bookingSlotDetails.length - 1]?.bookingDate;
    if (startDate === endDate) {
      return startDate; // Return only the start date
    } else {
      // Format date range as needed, for example: "startDate - endDate"
      return startDate && endDate ? `${startDate}  -  ${endDate}` : t("CS_NA");
    }
  };

  
  const handleMakePayment = async () => {
    try {
    const result = await refetch();
    let SlotSearchData={
      tenantId: application?.tenantId,
      bookingId:application?.bookingId,
      venueCode: application?.venueCode,
      bookingStartDate: application?.bookingSlotDetails?.[0]?.bookingDate,
      bookingEndDate: application?.bookingSlotDetails?.[application.bookingSlotDetails.length - 1]?.bookingDate,
      unitCode: application?.bookingSlotDetails?.[0]?.unitCode,
      isTimerRequired:true,
      fromTime:application?.bookingSlotDetails?.[0]?.bookingFromTime,
      toTime:application?.bookingSlotDetails?.[0]?.bookingToTime

    }
    const isSlotBooked = result?.data?.hallSlotAvailabiltityDetails?.some(
      (slot) => slot.slotStaus === "BOOKED"
    );


    if (isSlotBooked) {
      setShowToast({ error: true, label: t("CHB_COMMUNITY_HALL_ALREADY_BOOKED") });
    } else {
      navigate(`/upyog-ui/citizen/payment/my-bills/${"chb-services"}/${application?.bookingNo}`,
        {
        state: { tenantId: application?.tenantId, bookingNo: application?.bookingNo,timerValue:result?.data?.timerValue ,SlotSearchData:application },
    });
    }
  } catch (error) {
    setShowToast({ error: true, label: t("CS_SOMETHING_WENT_WRONG") });
    }
  };
  useEffect(() => {
    if (showToast) {
      const timer = setTimeout(() => {
        setShowToast(null);
      }, 2000); // Close toast after 2 seconds

      return () => clearTimeout(timer); // Clear timer on cleanup
    }
  }, [showToast]);

  const status = application?.bookingStatus;
  const canPay = ["BOOKING_CREATED", "PAYMENT_FAILED", "PENDING_FOR_PAYMENT"].includes(status);
  const statusClass = ({ BOOKED: "chb-flow-success", CANCELLED: "chb-flow-error", PAYMENT_FAILED: "chb-flow-error" })[status] || "";

  return (
    <Card className="chb-flow-card chb-booking-result" role="article">
      <div className="chb-flow-card-heading chb-flow-actions">
        <div>
          <small>{t("CHB_BOOKING_NO")}</small>
          <h3>{application?.bookingNo}</h3>
        </div>
        {status && <span className={`chb-booking-status ${statusClass}`}
          aria-label={`${t("PT_COMMON_TABLE_COL_STATUS_LABEL")}: ${t(status)}`}>{t(status)}</span>}
      </div>

      <dl className="chb-flow-panel chb-booking-facts">
        <div><dt>{t("CHB_VENUE_NAME")}</dt><dd>{application?.venueCode ? t(application.venueCode) : t("CS_NA")}</dd></div>
        <div><dt>{t("CHB_BOOKING_DATE")}</dt><dd>{getBookingDateRange(application?.bookingSlotDetails)}</dd></div>
        <div><dt>{t("CHB_APPLICANT_NAME")}</dt><dd>{application?.applicantDetail?.applicantName || t("CS_NA")}</dd></div>
        {isCancelled && (
          <div><dt>{t("CHB_REFUND_STATUS")}</dt>
            <dd>{refundStatus || t(isOnlinePayment ? "CHB_REFUND_NOT_INITIATED" : "CHB_OFFLINE_PAYMENT_NO_REFUND")}</dd>
          </div>
        )}
      </dl>

      {/* Preserve the original detail route and payment eligibility for each application. */}
      <div className="chb-flow-panel chb-flow-buttons chb-booking-result-actions">
        <Link className="chb-flow-button" to={`/upyog-ui/citizen/chb/application/${application?.bookingNo}/${application?.tenantId}`}>
          {buttonLabel}
        </Link>
        {canPay && <button className="chb-flow-primary" type="button" onClick={handleMakePayment}>
          {t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")}
        </button>}
      </div>
      {showToast && <Toast error={showToast.error} warning={showToast.warning}
        label={t(showToast.label)} onClose={() => setShowToast(null)} />}
    </Card>
  );
};

export default ChbApplication;
