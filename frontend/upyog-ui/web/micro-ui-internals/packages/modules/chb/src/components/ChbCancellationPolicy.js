import { createPortal } from "react-dom";
import React, { useState,useEffect } from 'react';
import { CardSubHeader, Close, Loader, Modal } from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";
function BookingPolicyDialog({ title, closeLabel, onClose, children }) {
  const titleId = React.useId();

  return (
    <div role="dialog" aria-modal="true" aria-labelledby={titleId} onKeyDown={(event) => {
      if (event.key === "Escape") onClose();
    }}>
      <Modal
        headerBarMain={<h2 id={titleId} className="chb-policy-dialog-title">{title}</h2>}
        headerBarEnd={
          <button type="button" className="icon-bg-secondary chb-venue-details-close"
            aria-label={closeLabel} onClick={onClose} autoFocus>
            <Close />
          </button>
        }
        popupModuleActionBarStyles={{ display: 'none' }}
        hideSubmit
      >
        <div className="chb-policy-dialog">{children}</div>
      </Modal>
    </div>
  );
}

/**
 * ChbCancellationPolicy Component
 * 
 * This component is responsible for displaying the cancellation policy, price breakup, and demand estimation for community hall bookings in the CHB module.
 * It provides modals to show detailed information about each of these aspects.
 * 
 * Props:
 * - `slotDetail`: Object containing details of the booking slots.
 * 
 * State Variables:
 * - `showCancellationPolicy`: Boolean state to manage the visibility of the cancellation policy modal.
 * - `showPriceBreakup`: Boolean state to manage the visibility of the price breakup modal.
 * - `showdemandEstimation`: Boolean state to manage the visibility of the demand estimation modal.
 * 
 * Hooks:
 * - `useTranslation`: Provides the `t` function for internationalization.
 * - `Digit.Hooks.useEnabledMDMS`: Custom hook to fetch MDMS (Master Data Management System) data for community halls.
 * 
 * Variables:
 * - `stateId`: The state ID fetched using the `Digit.ULBService.getStateId` function.
 * - `tenantId`: The tenant ID fetched using the `Digit.ULBService.getCitizenCurrentTenant` or `Digit.ULBService.getCurrentTenantId` function.
 * - `cancelpolicyData`: Data fetched from MDMS for community halls, formatted for use in the component.
 * 
 * Functions:
 * - `DateConvert`: Converts a date object to a formatted string. Returns an empty string if the date is invalid.
 * 
 * Logic:
 * - Fetches cancellation policy data using the `useEnabledMDMS` hook.
 * - Formats the fetched data for easier use in the component.
 * - Manages the visibility of modals for cancellation policy, price breakup, and demand estimation using state variables.
 * 
 * Returns:
 * - A component that displays modals for cancellation policy, price breakup, and demand estimation.
 * - Includes a close button to hide the modals.
 */
const ChbCancellationPolicy = ({ slotDetail, SlotSearchData, priceTarget }) => {
  const [showCancellationPolicy, setShowCancellationPolicy] = useState(false);
  const [showPriceBreakup, setShowPriceBreakup] = useState(false);
  const [showdemandEstimation,setShowDemandEstimation]=useState(false);
  const { t } = useTranslation();
  const stateId = Digit.ULBService.getStateId();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const { data: cancelpolicyData } = Digit.Hooks.useEnabledMDMS(tenantId, "CHB", [{ name: `${SlotSearchData?.venueTypes?.parentMasterType}` }],
    {
      select: (data) => {
        const formattedData = data?.["CHB"]?.[`${SlotSearchData?.venueTypes?.parentMasterType}`];
        return formattedData;
      },
  });


  const DateConvert = (date) => {
    if (!date) return "";
    const [day, month, year] = date.split("-");
    return `${year}-${month}-${day}`; // For the <input type="date" /> format
  };

  const hallDetails = slotDetail?.map((slot) => ({
      unitCode: SlotSearchData?.searchData?.unitCode,
      bookingDate: DateConvert(slot.bookingDate),
      bookingFromTime: SlotSearchData?.searchData?.fromTime,
      bookingToTime: SlotSearchData?.searchData?.toTime,
      status: "BOOKING_CREATED"
    })) || [];

  const mutation = Digit.Hooks.chb.useDemandEstimation();
      let formdata = {
        tenantId:tenantId,
        bookingSlotDetails:hallDetails,
        venueCode: SlotSearchData?.searchData?.venueCode
        
      };

  useEffect(() => {
    if (!showdemandEstimation && hallDetails?.length) {
      mutation.mutate(formdata);
      setShowDemandEstimation(true);
    }
  }, [showdemandEstimation]);
  
  const handleCancellationPolicyClick = () => {
    setShowCancellationPolicy(!showCancellationPolicy);
  };

  const handlePriceBreakupClick = () => {
    setShowPriceBreakup(!showPriceBreakup);
  };

  const policy = cancelpolicyData?.[0]?.termsAndCondition;
  const policyLines = policy?.split(/\r?\n/).map((line) => line.trim()).filter(Boolean) ?? [];
  const closeLabel = t("CS_COMMON_CLOSE");

  // The sidebar and inline Summary panel share the same demand estimate.
  const charges = mutation.data?.demands?.[0]?.demandDetails;
  // Calculate the total once for both the original modal and the wizard panels.
  const totalAmount = charges?.reduce((total, item) => total + item.taxAmount, 0);
  const formatAmount = (amount) => new Intl.NumberFormat("en-IN", {
    style: "currency", currency: "INR", maximumFractionDigits: 2, minimumFractionDigits: 0,
  }).format(amount);
  return (
    <div>
      {priceTarget && createPortal(<div className="chb-flow-charges" id="chb-flow-price-breakup">
        <div className="chb-flow-actions">
          <h3>{t("CHB_PRICE_BREAKUPS")}</h3>
          <button type="button" className="chb-flow-link" onClick={handlePriceBreakupClick} aria-expanded={showPriceBreakup}>
            {showPriceBreakup ? t("CHB_HIDE_PRICE_DETAILS") : t("CHB_VIEW_PRICE_DETAILS")}
          </button>
        </div>
        {showPriceBreakup && <ul>{charges?.map((charge, index) =>
          <li className="chb-flow-actions" key={index}><span>{t(charge.taxHeadMasterCode)}</span><span>{formatAmount(charge.taxAmount)}</span></li>
        )}</ul>}
        <div className="chb-flow-actions chb-flow-estimate"><strong>{t("CHB_ESTIMATED_GRAND_TOTAL")}</strong>
          <strong>{charges ? formatAmount(totalAmount) : "—"}</strong></div>
      </div>, priceTarget)}
      <CardSubHeader className="chb-chb-cancellation-policy-header">
        {t("CHB_TOTAL_BOOKING_AMOUNT")}
      </CardSubHeader>
      <div className="chb-chb-cancellation-policy-flex-row">
        <div className="chb-chb-cancellation-policy-spacing-2">
          {totalAmount == null ? t("CHB_LOADING_CHARGES") : formatAmount(totalAmount)}
        </div>
        <div 
          onClick={() => {
            if (priceTarget) {
              setShowPriceBreakup(true);
              priceTarget.scrollIntoView({ block: "center" });
            } else handlePriceBreakupClick();
          }}
          className="chb-chb-cancellation-policy-clickable"
        >
          {t("CHB_PRICE_BREAKUP")}
        </div>
        <div 
          onClick={handleCancellationPolicyClick} 
          className="chb-chb-cancellation-policy-clickable-2"
        >
          {t("CHB_TERMS_CONDITION")}
        </div>
      </div>

      {showCancellationPolicy && (
        <BookingPolicyDialog title={t("CHB_TERMS_AND_CONDITIONS")} closeLabel={closeLabel} onClose={handleCancellationPolicyClick}>
          {policyLines.length ? (
            <div className="chb-policy-terms">
              {policyLines.map((line, index) => <p key={index}>{line}</p>)}
            </div>
          ) : cancelpolicyData ? <p>{t("CS_NA")}</p> : <Loader />}
        </BookingPolicyDialog>
      )}
      {showPriceBreakup && !priceTarget && (
        <BookingPolicyDialog title={t("CHB_PRICE_BREAKUP")} closeLabel={closeLabel} onClose={handlePriceBreakupClick}>
          {charges ? (
            <dl className="chb-policy-prices">
              {charges.map((charge, index) => (
                <div key={index}>
                  <dt>{t(charge.taxHeadMasterCode)}</dt>
                  <dd>{formatAmount(charge.taxAmount)}</dd>
                </div>
              ))}
              <div className="chb-policy-total">
                <dt>{t("CHB_TOTAL")}</dt>
                <dd>{formatAmount(totalAmount)}</dd>
              </div>
            </dl>
          ) : mutation.isPending ? <Loader /> : <p>{t("CS_NA")}</p>}
        </BookingPolicyDialog>
      )}
    </div>
  );
};

export default ChbCancellationPolicy;
