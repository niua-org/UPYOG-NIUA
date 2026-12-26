import { bookingSections } from "../../../config/Create/citizenconfig";
import BookingSidebar from "./BookingSidebar";
import {
  Card,
  // CardHeader,
  // CardSectionHeader,
  CardSubHeader,
  CardText,
  CheckBox,
  Header,
  // LinkButton,
  Row,
  StatusTable,
  SubmitBar
} from "@nudmcdgnpm/digit-ui-react-components";
import React, { useState } from "react";
import { useTranslation } from "react-i18next";

// import { checkForNA } from "../../../utils";
// import Timeline from "../../../components/CHBTimeline";
import ApplicationTable from "../../../components/inbox/ApplicationTable";
import CHBDocument from "../../../pageComponents/CHBDocument";
// import { TimerValues } from "../../../components/TimerValues";

// Standalone edit links are inactive. Summary now calls onEdit to reopen the matching accordion.
// const ActionButton = ({ jumpTo }) => {
//   const { t } = useTranslation();
//   const navigate = Digit.Hooks.useCustomNavigate();
//   function routeTo() {
//     navigate(jumpTo);
//   }
//
//   return <LinkButton label={t("CS_COMMON_CHANGE")} className="check-page-link-button" onClick={routeTo} />;
// };

/**
 * Displays translated field labels alongside saved values.
 * @param {Object} props Field list props.
 * @param {Array<[string, React.ReactNode]>} props.fields Label keys paired with values.
 * @param {function(string): string} props.t Translates field labels.
 * @returns {React.ReactElement} The review field list.
 */
function SummaryFields({ fields, t }) {
  return (
    <div className="chb-summary-fields">
      <StatusTable>
        {fields.map(([label, value]) => (
          <Row key={label} label={t(label)} text={value == null || value === "" ? t("CS_NA") : value} />
        ))}
      </StatusTable>
    </div>
  );
}

/**
 * Reviews the saved booking draft and forwards edit and submission actions to the wizard.
 * @param {Object} props Review screen props.
 * @param {Object} [props.value] Saved booking draft.
 * @param {Function} props.onEdit Opens the requested Booking Details section.
 * @param {Function} props.onBack Returns to venue search.
 * @param {Function} props.onSubmit Submits the reviewed booking.
 * @param {boolean} props.pending Indicates that submission is in progress.
 * @param {React.ReactNode} props.desktopTimer Reservation timer for desktop layouts.
 * @returns {React.ReactElement} The wizard's Summary screen.
 */
const CheckPage = ({ onEdit, onBack, pending, onSubmit, value = {}, desktopTimer }) => {
  const { t } = useTranslation();

  
  const {
    bankdetails,
    slots,
    slotlist,
    // isEditCHB, Used by the inactive standalone edit routes.
    // isUpdateCHB, Used by the inactive standalone edit routes.
    ownerss,
    documents,
    address
   
  } = value;

  // const typeOfApplication = !isEditCHB && !isUpdateCHB ? `bookHall` : `editbookHall`;
  const columns = [
    { Header: t("CHB_VENUE_NAME_LABEL"), accessor: "name" },
    { Header: `${t("CHB_ADDRESS")}`, accessor: "address" },
    { Header: t("CHB_HALL_CODE_LABEL") || t("CHB_HALL_CODE"), accessor: "hallCode" },
    { Header: `${t("CHB_BOOKING_DATE")}`, accessor: "bookingDate" },
    { Header: `${t("CHB_BOOKING_TIME")}`, accessor: "time" }
  ];
  const slotlistRows = slotlist?.bookingSlotDetails?.map((slot) => (
    {
      name: slot.name,
      address:slot.address,
      hallCode:slot.venueCode,
      bookingDate:slot.bookingDate,
      time:slotlist.searchData.fromTime+" - "+slotlist.searchData.toTime
    }
  )) || [];

  const [agree, setAgree] = useState(false);
  const setdeclarationhandler = () => {
    setAgree(!agree);
  };
 
  // The selected-venue sidebar renders its existing estimate into this Summary panel.
  const [priceTarget, setPriceTarget] = useState(null);
  // The wizard groups saved values into cards and uses the same final declaration.
  const mask = (number) => number ? "••••" + String(number).slice(-4) : "";
  const optionLabel = (option) => {
    const key = option?.i18nKey || (option?.code && `CHB_${option.code}`);
    return key ? t(key, { defaultValue: option.value || option.name || option.code }) : option?.value || option?.name;
  };
  const sectionContents = {
    "applicant-details": <SummaryFields t={t} fields={[
      ["CHB_APPLICANT_NAME", ownerss?.applicantName],
      ["CHB_EMAIL_ID", ownerss?.emailId],
      ["CHB_MOBILE_NUMBER", ownerss?.mobileNumber],
      ["CHB_ALT_MOBILE_NUMBER", ownerss?.alternateNumber],
    ]} />,
    "event-details": <SummaryFields t={t} fields={[
      ["CHB_SPECIAL_CATEGORY", optionLabel(slots?.specialCategory)],
      ["CHB_PURPOSE", optionLabel(slots?.purpose)],
      ["CHB_PURPOSE_DESCRIPTION", slots?.purposeDescription],
    ]} />,
    "address-details": <SummaryFields t={t} fields={[
      ["CHB_HOUSE_NO", address?.houseNo],
      ["CHB_STREET_NAME", address?.streetName],
      ["CHB_LOCALITY", address?.locality?.name],
      ["CHB_CITY", address?.city?.city?.name],
      ["CHB_PINCODE", address?.pincode],
      ["CHB_LANDMARK", address?.landmark],
    ]} />,
    "bank-details": <SummaryFields t={t} fields={[
      ["CHB_ACCOUNT_HOLDER_NAME", bankdetails?.accountHolderName],
      ["CHB_BANK_NAME", bankdetails?.bankName],
      ["CHB_BANK_BRANCH_NAME", bankdetails?.bankBranchName],
      ["CHB_IFSC_CODE", bankdetails?.ifscCode],
      ["CHB_ACCOUNT_NUMBER", mask(bankdetails?.accountNumber)],
      ["CHB_CONFIRM_ACCOUNT_NUMBER", mask(bankdetails?.confirmAccountNumber)],
    ]} />,
    "documents": <ul className="chb-summary-documents">
      {documents?.documents?.map((doc) => {
        const codes = doc.documentType.split(".");
        const groupKey = `CHB_${codes.slice(0, 2).join("_")}`;
        const typeKey = `CHB_${codes.join("_")}`;
        return (
          <li key={doc.fileStoreId}>
            <div>
              <CardText className="strong">{t(groupKey)}</CardText>
              {typeKey !== groupKey && <p>{t(typeKey, { defaultValue: codes.slice(2).join(" ").replaceAll("_", " ") })}</p>}
            </div>
            <CHBDocument value={[doc]} Code={doc.documentType} linkLabel={t("CS_COMMON_VIEW")} />
          </li>
        );
      })}
    </ul>,
  };
  // New CHB_REVIEW_* messages describe the review state and pending submission.
  return <>
    <div className="chb-flow-heading chb-flow-actions">
      <div>
        <div role="heading" aria-level={1}><Header>{t("CHB_CHECK_YOUR_DETAILS")}</Header></div>
        <CardText>{t("CHB_REVIEW_ESTIMATED_CHARGES")}</CardText>
      </div>
      {desktopTimer}
    </div>
    <div className="chb-flow-notice chb-flow-success">
      <CardText className="strong">{t("CHB_REVIEW_READY")}</CardText>
      <div>{t("CHB_CHECK_CHECK_YOUR_ANSWERS_TEXT")}</div></div>
    <div className="chb-flow-columns">
      <div>
        {bookingSections.map(({ route, title }, index) => <Card className="chb-flow-card chb-flow-review-card" key={route}>
          <div className="chb-flow-card-heading chb-flow-actions">
            <div role="heading" aria-level={2}>
              <CardSubHeader className="chb-review-section-heading"><span className="chb-flow-number">{index + 1}</span>{t(title)}</CardSubHeader>
            </div>
            <button type="button" className="chb-flow-link" onClick={() => onEdit(route)} disabled={pending}>{t("CS_COMMON_CHANGE")}</button>
          </div>
          <div className="chb-flow-panel">{sectionContents[route]}</div>
        </Card>)}
        <Card className="chb-flow-card chb-flow-review-card">
          <div className="chb-flow-card-heading">
            <div role="heading" aria-level={2}>
              <CardSubHeader className="chb-review-section-heading"><span className="chb-flow-number">6</span>{t("CHB_SUMMARY")}</CardSubHeader>
            </div>
          </div>
          <div className="chb-flow-panel">
            <div className="chb-flow-table"><ApplicationTable t={t} data={slotlistRows} columns={columns}
              isPaginationRequired={false} totalRecords={slotlistRows.length} /></div>
            <div ref={setPriceTarget} />
            <CheckBox label={t("CHB_FINAL_DECLARATION_MESSAGE")} onChange={setdeclarationhandler}
              className="chb-check-box height override for declaration checkbox-auto-height" />
          </div>
        </Card>
        <div className="chb-flow-actions chb-flow-form-actions">
          <SubmitBar className="chb-flow-primary" onSubmit={onSubmit} disabled={!agree || pending}
            label={pending ? t("CHB_REVIEW_SUBMITTING") : t("CHB_COMMON_BUTTON_SUBMIT")} />
        </div>
      </div>
      <BookingSidebar venue={slotlist} t={t} onSearch={onBack} priceTarget={priceTarget} />
    </div>
  </>;

  // Standalone review retained for reference. The wizard owns the timer, edit routing, and submission.
  // return (
  //   <React.Fragment>
  //    {window.location.href.includes("/citizen") ? <Timeline currentStep={6}/> : null}
  //   <Card>
  //     <div className="chb-chbaddress-details-fullwidth">
  //       <CardHeader>{t("CHB_CHECK_YOUR_DETAILS")}</CardHeader>
  //       <CardSubHeader>
  //         <TimerValues timerValues={slotlist?.existingDataSet?.timervalue?.timervalue} SlotSearchData={slotlist?.searchData} draftId={slotlist?.existingDataSet?.draftId} />
  //       </CardSubHeader>
  //     </div>
  //     <div>
  //     <CardText>{t("CHB_CHECK_CHECK_YOUR_ANSWERS_TEXT")}</CardText>
  //       <CardSubHeader className="chb-subheader-lg">{t("CHB_APPLICANT_DETAILS")}</CardSubHeader>
  //       <StatusTable>
  //       <Row
  //           label={t("CHB_APPLICANT_NAME")}
  //           text={`${t(checkForNA(ownerss?.applicantName))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/applicant-details`} />}
  //
  //       />
  //
  //       <Row
  //           label={t("CHB_MOBILE_NUMBER")}
  //           text={`${t(checkForNA(ownerss?.mobileNumber))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/applicant-details`} />}
  //
  //       />
  //       <Row
  //           label={t("CHB_ALT_MOBILE_NUMBER")}
  //           text={`${t(checkForNA(ownerss?.alternateNumber))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/applicant-details`} />}
  //
  //       />
  //
  //       <Row
  //           label={t("CHB_EMAIL_ID")}
  //           text={`${t(checkForNA(ownerss?.emailId))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/applicant-details`} />}
  //
  //       />
  //       </StatusTable>
  //       {/* <CardSubHeader className="custom-style">{t("SLOT_DETAILS")}</CardSubHeader>
  //       <StatusTable>
  //       <Row
  //           label={t("CHB_COMMUNITY_HALL_NAME")}
  //           text={`${t(checkForNA(slotlist?.bookingSlotDetails[0]?.name))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/searchHall`} />}
  //
  //       />
  //       <Row
  //           label={t("CHB_BOOKING_DATE")}
  //           text={`${t(checkForNA(getBookingDateRange(slotlist?.bookingSlotDetails)))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/searchHall`} />}
  //
  //       />
  //      <Row
  //         label={t("CHB_BOOKING_TIME")} // Label for the row, presumably fetched from translations
  //         text={(checkForNA(getBookingTimeRange(slotlist?.bookingSlotDetails)))} // Text to display, likely the formatted time range
  //         actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/searchHall`} />} // Action button component
  //       />
  //       </StatusTable> */}
  //       <CardSubHeader className="chb-subheader-lg">{t("CHB_EVENT_DETAILS")}</CardSubHeader>
  //       <StatusTable>
  //       <Row
  //           label={t("CHB_SPECIAL_CATEGORY")}
  //           text={`${t(checkForNA(slots?.specialCategory?.value))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/event-details`} />}
  //
  //       />
  //
  //       <Row
  //           label={t("CHB_PURPOSE")}
  //           text={`${t(checkForNA(slots?.purpose?.value))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/event-details`} />}
  //
  //       />
  //       <Row
  //           label={t("CHB_PURPOSE_DESCRIPTION")}
  //           text={`${t(checkForNA(slots?.purposeDescription))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/event-details`} />}
  //
  //       />
  //
  //       </StatusTable>
  //       <CardSubHeader className="chb-subheader-lg">{t("CHB_BANK_DETAILS")}</CardSubHeader>
  //       <StatusTable>
  //       <Row
  //           label={t("CHB_ACCOUNT_NUMBER")}
  //           text={`${t(checkForNA(bankdetails?.accountNumber))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/bank-details`} />}
  //
  //       />
  //        <Row
  //           label={t("CHB_CONFIRM_ACCOUNT_NUMBER")}
  //           text={`${t(checkForNA(bankdetails?.confirmAccountNumber))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/bank-details`} />}
  //
  //       />
  //        <Row
  //           label={t("CHB_IFSC_CODE")}
  //           text={`${t(checkForNA(bankdetails?.ifscCode))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/bank-details`} />}
  //
  //       />
  //
  //        <Row
  //           label={t("CHB_BANK_NAME")}
  //           text={`${t(checkForNA(bankdetails?.bankName))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/bank-details`} />}
  //       />
  //        <Row
  //           label={t("CHB_BANK_BRANCH_NAME")}
  //           text={`${t(checkForNA(bankdetails?.bankBranchName))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/bank-details`} />}
  //       />
  //        <Row
  //           label={t("CHB_ACCOUNT_HOLDER_NAME")}
  //           text={`${t(checkForNA(bankdetails?.accountHolderName))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/bank-details`} />}
  //       />
  //
  //       </StatusTable>
  //       <CardSubHeader className="chb-subheader-lg">{t("CHB_ADDRESS_DETAILS")}</CardSubHeader>
  //       <StatusTable>
  //       <Row
  //           label={t("CHB_PINCODE")}
  //           text={`${t(checkForNA(address?.pincode))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/address-details`} />}
  //
  //       />
  //        <Row
  //           label={t("CHB_CITY")}
  //           text={`${t(checkForNA(address?.city?.city?.name))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/address-details`} />}
  //
  //       />
  //        <Row
  //           label={t("CHB_LOCALITY")}
  //           text={`${t(checkForNA(address?.locality?.name))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/address-details`} />}
  //
  //       />
  //
  //        <Row
  //           label={t("CHB_STREET_NAME")}
  //           text={`${t(checkForNA(address?.streetName))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/address-details`} />}
  //       />
  //        <Row
  //           label={t("CHB_HOUSE_NO")}
  //           text={`${t(checkForNA(address?.houseNo))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/address-details`} />}
  //       />
  //        <Row
  //           label={t("CHB_LANDMARK")}
  //           text={`${t(checkForNA(address?.landmark))}`}
  //           actionButton={<ActionButton jumpTo={`/upyog-ui/citizen/chb/${typeOfApplication}/address-details`} />}
  //       />
  //       </StatusTable>
  //       <CardSubHeader className="chb-subheader-lg">{t("SLOT_DETAILS")}</CardSubHeader>
  //       <ApplicationTable
  //             t={t}
  //             data={slotlistRows}
  //             columns={columns}
  //             getCellProps={(cellInfo) => ({
  //               className: "chb-table-cell",
  //             })}
  //             isPaginationRequired={false}
  //             totalRecords={slotlistRows.length}
  //           />
  //       <CardSubHeader className="chb-subheader-lg">{t("CHB_DOCUMENTS_DETAILS")}</CardSubHeader>
  //       <StatusTable>
  //       <Card className="chb-doc-card">
  //         {documents && documents?.documents.map((doc, index) => (
  //           <div key={`doc-${index}`} className="chb-doc-item">
  //             <div>
  //               <CardSectionHeader>{t("CHB_" + (doc?.documentType?.split('.').slice(0,2).join('_')))}</CardSectionHeader>
  //               <CHBDocument value={value} Code={doc?.documentType} index={index} />
  //             </div>
  //           </div>
  //         ))}
  //       </Card>
  //       </StatusTable>
  //
  //       <CheckBox
  //         label={t("CHB_FINAL_DECLARATION_MESSAGE")}
  //         onChange={setdeclarationhandler}
  //         className="chb-check-box height override for declaration checkbox-auto-height"
  //         //disabled={!agree}
  //       />
  //     </div>
  //     <SubmitBar label={t("CHB_COMMON_BUTTON_SUBMIT")} onSubmit={onSubmit} disabled={!agree} />
  //   </Card>
  //  </React.Fragment>
  // );
};

export default CheckPage;
