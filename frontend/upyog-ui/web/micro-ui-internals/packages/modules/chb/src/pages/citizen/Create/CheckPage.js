import { bookingSections } from "../../../config/Create/citizenconfig";
import BookingSidebar from "./BookingSidebar";
import {
  Card,
  CardSubHeader,
  CardText,
  CheckBox,
  Header,
  Row,
  StatusTable,
  SubmitBar
} from "@nudmcdgnpm/digit-ui-react-components";
import React, { useState } from "react";
import { useTranslation } from "react-i18next";

import ApplicationTable from "../../../components/inbox/ApplicationTable";
import CHBDocument from "../../../pageComponents/CHBDocument";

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
    ownerss,
    documents,
    address
   
  } = value;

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

};

export default CheckPage;
