import React, { useState } from "react";
import { CardLabel, CardLabelDesc, CardSubHeader, CloseSvg, Modal,CardText,DeleteIcon } from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";
import ApplicationTable from "./ApplicationTable";

// Close button component

const CloseBtn = ({
  onClick
}) => <div className="icon-bg-secondary" onClick={onClick}>
    <CloseSvg />
  </div>;

/**
 * ADSCartAndCancellationPolicyDetails Component
 *
 * This component displays cart details and cancellation policy information for an ADS booking.
 * It features a toggle for viewing the cart and another for displaying the terms and conditions
 * associated with the booking. The component uses modals to present detailed information and
 */

const ADSCartAndCancellationPolicyDetails = ({ embedded = false }) => {
  const [showCancellationPolicy, setShowCancellationPolicy] = useState(false);
  const [showViewCart, setShowViewCart] = useState(false);
  const {
    t
  } = useTranslation();
  const [params, setParams] = Digit.Hooks.useSessionStorage("ADS_CREATE", {});
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const [showdemandEstimation, setShowDemandEstimation] = useState(false);
  const [showPriceBreakup, setShowPriceBreakup] = useState(false);
  const {
    data: cancelpolicyData
  } = Digit.Hooks.useCustomMDMS("pg", "Advertisement", [{
    name: "AdvServices"
  }], {
    select: data => data?.["Advertisement"]?.["AdvServices"] || []
  });
  const handleDelete = index => {
    // Make a shallow copy of the current params state to ensure immutability
    const updatedParams = {
      ...params
    };

    // Check if adslist exists and if cartDetails is an array
    if (updatedParams?.adslist?.cartDetails) {
      // Create a new array with the item at the given index removed
      updatedParams.adslist.cartDetails = updatedParams.adslist.cartDetails.filter((_, idx) => idx !== index);
    }

    // Update the state with the modified params
    setParams(updatedParams);
  };
  const columns = [{
    Header: t("S_NO"),
    accessor: "sNo",
    Cell: ({ row }) => <div>{row.index + 1}</div>
  }, {
    Header: t("ADD_TYPE"),
    accessor: "addType"
  }, {
    Header: t("FACE_AREA"),
    accessor: "faceArea"
  }, {
    Header: t("ADS_NIGHT_LIGHT"),
    accessor: "nightLight",
    Cell: ({
      value
    }) => <div>{value ? t("Yes") : t("No")}</div>
  }, {
    Header: t("BOOKING_DATE"),
    accessor: "bookingDate"
  }, {
    Header: t("DELETE_KEY"),
    accessor: "delete",
    Cell: ({
      row
    }) => <button type="button" className="ads-cart-details-delete-btn" onClick={() => handleDelete(row.index)}>
          <DeleteIcon className="delete" fill="var(--primary-main)" />
        </button>
  }
  // { Header: t("TOTAL_PRICE"), accessor: "price" },
  ];
  let cartDetails = params?.adslist?.cartDetails?.map((details) => {
    return {
      addType:details.addTypeCode,
      faceArea:details.faceAreaCode,
      location:details.locationCode,
      nightLight:details.nightLight,
      bookingDate:details.bookingDate,
      bookingFromTime: "06:00",
      bookingToTime: "05:59",
      status: "BOOKING_CREATED"
    };
  });
  let formdata = {
    tenantId: tenantId,
    cartDetails: cartDetails
  };
  let mutation = Digit.Hooks.ads.useADSDemandEstimation();

  React.useEffect(() => {
    if (showdemandEstimation === false && cartDetails?.length > 0) {
      mutation.mutate(formdata);
      setShowDemandEstimation(true);
    }
  }, [showdemandEstimation]);

  const handleCartClick = () => {
    setShowViewCart(prev => !prev);
  };
  const handlePriceBreakupClick = () => {
    setShowPriceBreakup(!showPriceBreakup);
  };
  const handleCancellationPolicyClick = () => {
    setShowCancellationPolicy(prev => !prev);
  };
  const renderCancellationPolicy = policy => {
    return <ol className="ads-cart-and-cancellation-policy-details-indent-20">
        {policy.split("\n").filter(line => line.trim() !== "").map((line, index) => <li key={index} className="ads-cart-and-cancellation-policy-details-mb-sm">
              <CardLabelDesc>{line.trim()}</CardLabelDesc>
            </li>)}
      </ol>;
  };
  const calculateTotalAmount = CalculationType => {
    return CalculationType.reduce((total, item) => total + item.taxAmount, 0);
  };

  // Sample total booking amount
  const totalBookingAmount = mutation.data?.demands[0] && mutation.data?.demands[0]?.additionalDetails; // Replace with actual amount

  return <div>
      {!embedded && <CardSubHeader className="ads-cart-and-cancellation-policy-details-subheader-red">Cart Details</CardSubHeader>}

      {embedded ? (
        <div className="ads-sidebar-policy">
          <button type="button" className="ads-sidebar-amount-btn" onClick={handlePriceBreakupClick}>
            <span>Total Booking Amount</span>
            <strong>{totalBookingAmount ?? 0} INR</strong>
          </button>
          <div className="ads-sidebar-actions">
            <button type="button" className="ads-sidebar-action-btn" onClick={handleCartClick}>
              <span>View Cart</span>
              <span className="ads-sidebar-count">{params?.adslist?.cartDetails?.length || 0}</span>
            </button>
            <button type="button" className="ads-sidebar-action-btn" onClick={handleCancellationPolicyClick}>
              <span>Terms and Conditions</span>
            </button>
          </div>
        </div>
      ) : (
        <div className="ads-cart-and-cancellation-policy-details-subheader-full-width-row-between">
          <div>
            <div onClick={handleCartClick} className="ads-cart-and-cancellation-policy-details-btn-title-md-red">
              <div class="container" className="ads-cart-and-cancellation-policy-details-item">            <div className="ads-cart-and-cancellation-policy-details-relative">
                <div className="ads-cart-and-cancellation-policy-details-absolute-center-text">
                <div> {params?.adslist?.cartDetails.length}</div>

                </div>
              </div>
            </div> 
              View Cart
              
            </div>
             
                    <div onClick={handleCancellationPolicyClick} className="ads-cart-and-cancellation-policy-details-btn-title-md-red">
              Terms and Conditions
            </div>
          </div>
          <div onClick={handlePriceBreakupClick} className="ads-cart-and-cancellation-policy-details-btn-title-md-red-2">
            Total Booking Amount: <strong>{totalBookingAmount} INR</strong>
          </div>
        </div>
      )}
      {showCancellationPolicy && (
        <Modal
          headerBarMain={<CardSubHeader className="ads-adscart-and-cancellation-policy-details-header">Terms and Conditions</CardSubHeader>}
          headerBarEnd={<CloseBtn onClick={handleCancellationPolicyClick} />}
          popupStyles={{
            backgroundColor: "var(--white)",
            position: "relative",
            maxHeight: "90vh",
            width: "80%",
            overflowY: "auto",
          }}
          children={
            <div>
              {cancelpolicyData?.length > 0 ? (
                renderCancellationPolicy(cancelpolicyData[0].termsAndCondition)
              ) : (
                <CardLabel className="ads-adscart-and-cancellation-policy-details-card">Loading...</CardLabel>
              )}
            </div>
          }
          actionCancelLabel={null}
          actionCancelOnSubmit={null}
          actionSaveLabel={null}
          actionSaveOnSubmit={null}
          actionSingleLabel={null}
          actionSingleSubmit={null}
          error={null}
          setError={() => {}}
          formId="modalForm"
          isDisabled={false}
          hideSubmit={true}
          popupModuleMianStyles={{ padding: "10px" }}
          headerBarMainStyle={{ position: "sticky", top: 0, backgroundColor: "var(--neutral-100)" }}
          isOBPSFlow={false}
          popupModuleActionBarStyles={{ display: "none" }}
          isOpen={showCancellationPolicy}
          onClose={handleCancellationPolicyClick}
        />
      )}
      {showViewCart && (
        <Modal
          headerBarMain={<CardSubHeader className="ads-adscart-and-cancellation-policy-details-header">My Cart</CardSubHeader>}
          headerBarEnd={<CloseBtn onClick={handleCartClick} />}
          popupStyles={{ backgroundColor: "var(--white)", position: "relative", maxHeight: "85vh", overflowY: "auto" }}
          popupModuleMianStyles={{ padding: "16px" }}
          hideSubmit={true}
          headerBarMainStyle={{ position: "sticky", top: 0, backgroundColor: "var(--neutral-100)" }}
          formId="modal-action"
        >
          <div className="ads-cart-details-table-container">
            <ApplicationTable
              t={t}
              data={params?.adslist?.cartDetails}
              columns={columns}
              getCellProps={() => ({
                style: {
                  padding: "12px 14px",
                  fontSize: "14px",
                },
              })}
              isPaginationRequired={false}
              totalRecords={params?.adslist?.cartDetails?.length || 0}
            />
          </div>
        </Modal>
      )}
      {showPriceBreakup && (
        <Modal
          headerBarMain={<CardSubHeader className="ads-adscart-and-cancellation-policy-details-header">Price Breakup</CardSubHeader>}
          headerBarEnd={<CloseBtn onClick={handlePriceBreakupClick} />}
          popupStyles={{ backgroundColor: "var(--white)", position: 'relative', maxHeight: '90vh', width: '60%', overflowY: 'auto' }}
          children={
            <div>
              <CardLabelDesc className="ads-adscart-and-cancellation-policy-details-card-2">Estimate Price Details</CardLabelDesc>
              <ul>
                {mutation.data?.demands[0]?.demandDetails && mutation.data?.demands[0]?.demandDetails.map((demands, index) => <li key={index} className="ads-cart-and-cancellation-policy-details-label-row-between-flex">
                    <CardText>{t(`${demands.taxHeadMasterCode}`)}</CardText>
                    <CardText>Rs {demands.taxAmount}</CardText>
                  </li>)}
              </ul>
              <hr />
              <div className="ads-cart-and-cancellation-policy-details-row-between-flex">
                <CardLabelDesc>Total</CardLabelDesc>
                <CardLabelDesc>Rs {mutation.data?.demands[0]?.demandDetails && calculateTotalAmount(mutation.data?.demands[0]?.demandDetails)}</CardLabelDesc>
              </div>
            </div>} actionCancelLabel={null} // Hide Cancel button
    actionCancelOnSubmit={null} // No action for Cancel
    actionSaveLabel={null} // Hide Save button
    actionSaveOnSubmit={null} // No action for Save
    actionSingleLabel={null} // Hide Submit button
    actionSingleSubmit={null} // No action for Submit
    error={null} setError={() => {}} formId="modalForm" isDisabled={false} hideSubmit={true} // Ensure submit is hidden
    // popupModuleMianStyles={{ padding: "10px" }}
    headerBarMainStyle={{
      position: "sticky",
      top: 0,
      backgroundColor: "var(--neutral-100)"
    }} isOBPSFlow={false} popupModuleActionBarStyles={{
      display: 'none'
    }} // Hide Action Bar
    isOpen={showPriceBreakup} // Pass isOpen prop
    onClose={handlePriceBreakupClick} // Pass onClose prop
    className="" />)}
    </div>;
};
export default ADSCartAndCancellationPolicyDetails;
