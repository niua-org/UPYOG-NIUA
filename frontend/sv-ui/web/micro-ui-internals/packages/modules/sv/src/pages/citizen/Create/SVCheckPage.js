/* Custom Component to to show all the form details filled by user. All the details are coming through the value, 
In Parent Component,  we are passing the data as a props coming through params (data in params comes through session storage) into the value.
*/
import { Card, CardHeader, CardSubHeader, CheckBox, LinkButton, Row, StatusTable, SubmitBar, EditIcon } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useState, useMemo, Fragment } from "react";
import { useTranslation } from "react-i18next";
import { Link, useLocation } from "react-router-dom";
import { checkForNA, getOrderDocuments } from "../../../utils";
import ApplicationTable from "../../../components/inbox/ApplicationTable";
import { SVDocumnetPreview } from "../../../utils";
import Timeline from "../../../components/Timeline";
import { formatTime } from "../../../utils";
import { UPYOG_CONSTANTS } from "../../../utils";
import _ from "lodash";
import { hasReviewValue, ReviewFacts } from "../../../components/ReviewFacts";


//function for edit button with edit icon and functioanality of redirecting to differnt URL's
const ActionButton = ({ step, applicationWizard, sectionTitle }) => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const { pathname } = useLocation();
  function routeTo() {
    const parts = pathname.split("/");
    const applyIndex = parts.indexOf("apply");
    const basePath = applyIndex !== -1 ? parts.slice(0, applyIndex + 1).join("/") : "/sv-ui/citizen/sv/apply";
    sessionStorage.setItem("isEditFromSummary", "true");
    navigate(`${basePath}/${step}`, applicationWizard ? { state: { reviewSection: step } } : undefined);
  }
  if (applicationWizard) {
    return (
      <button type="button" className="sv-application-summary-edit" aria-label={`${t("CS_COMMON_CHANGE")} ${sectionTitle}`} onClick={routeTo}>
        {t("CS_COMMON_CHANGE")}
      </button>
    );
  }

  return <LinkButton
    label={<EditIcon style={{ marginTop: "-30px", float: "right", position: "relative", bottom: "32px" }} />}
    className="check-page-link-button" onClick={routeTo} />;
};

const prepareDocuments = (editdata, documents, category) => {
  const improvedDoc = [];

  // Process editdata documents
  if (editdata?.documentDetails?.length) {
    editdata.documentDetails.forEach(data => {
      improvedDoc.push({ ...data, module: UPYOG_CONSTANTS.MODULE_NAME });
    });
  }

  // Process documents if editdata is empty
  if (_.isEmpty(editdata)) {
    // Add documents from documents?.documents
    documents?.documents?.forEach(appDoc => {
      const isDuplicate = improvedDoc.some(doc => doc.documentType === appDoc.documentType);
      if (!isDuplicate) {
        improvedDoc.push({ ...appDoc, module: UPYOG_CONSTANTS.MODULE_NAME });
      }
    });

    // Add documents from storedData
    const parsedStoredData = category?.uploadedFile ? [{
      documentType: category.ownerCategory?.code,
      fileStoreId: category.uploadedFile,
    }] : JSON.parse(sessionStorage.getItem(UPYOG_CONSTANTS.DOCUMENT)) || [];
    parsedStoredData.forEach(data => {
      const isDuplicate = improvedDoc.some(doc => doc.documentType === data.documentType);
      if (!isDuplicate) {
        improvedDoc.push({ ...data, module: UPYOG_CONSTANTS.MODULE_NAME });
      }
    });
  }

  return improvedDoc;
};


const WizardReview = ({ value, documents, previews, agree, onDeclarationChange, onSubmit, t }) => {
  const { owner = {}, businessDetails: business = {}, address = {}, correspondenceAddress: current = {}, bankdetails: bank = {}, specialCategoryData: special = {} } = value;
  const vendor = owner.vendorDetails || {};
  const spouse = owner.spouseDetails || {};
  const translated = (text) => text ? t(text) : undefined;
  const option = (item) => translated(typeof item === "string" ? item : item?.i18nKey || item?.name || item?.value || item?.code);
  const nameWithInvolvement = (name, involved) => hasReviewValue(name) ? (
    <span>{name} <span className="astericColor">({t(involved ? "INVOLVED" : "NOT INVOLVED")})</span></span>
  ) : undefined;
  const addressFields = (details) => [
    ["SV_HOUSE_NO", details.houseNo],
    ["SV_ADDRESS_LINE1", details.addressline1],
    ["SV_ADDRESS_LINE2", details.addressline2],
    ["STREET_NAME", details.streetName],
    ["SV_CITY", option(details.city?.city || details.city)],
    ["SV_LOCALITY", option(details.locality)],
    ["SV_ADDRESS_PINCODE", details.pincode],
    ["SV_LANDMARK", details.landmark],
  ];
  const documentValue = (document) => {
    const name = translated(document.documentType) || t("SV_DOCUMENT_DETAILS_LABEL");
    const url = previews.find(({ fileStoreId }) => fileStoreId === document.fileStoreId)?.url;
    return url ? <a href={url} target="_blank" rel="noopener noreferrer">{name}</a> : name;
  };
  const categoryFile = special.uploadedFile;
  const documentFields = documents
    .filter(({ fileStoreId }) => fileStoreId && fileStoreId !== categoryFile)
    .map((document) => [document.documentType, documentValue(document)]);
  const selectedDays = (business.daysOfOperation || []).filter(({ isSelected }) => isSelected);
  const dependents = owner.dependentDetails || [];
  const schemes = (special.beneficiaryList || []).filter(({ schemeName, enrollmentId }) =>
    hasReviewValue(schemeName) || hasReviewValue(enrollmentId));
  const sections = [
    {
      route: "applicant-details",
      title: "SV_VENDOR_PERSONAL_DETAILS",
      fields: [
        ["SV_VENDOR_NAME", vendor.vendorName],
        ["SV_OWNER_CATEGORY", option(vendor.userCategory)],
        ["SV_REGISTERED_MOB_NUMBER", vendor.mobileNumber],
        ["SV_EMAIL", vendor.email ?? vendor.emailId],
        ["SV_DATE_OF_BIRTH", vendor.vendorDateOfBirth],
        ["SV_FATHER_NAME", vendor.fatherName],
        ["SV_GENDER", option(vendor.gender)],
        ["SV_SPOUSE_NAME", nameWithInvolvement(spouse.spouseName, owner.spouseDependentChecked)],
        ["SV_SPOUSE_DATE_OF_BIRTH", spouse.spouseDateBirth],
      ],
      extra: dependents.map((dependent, index) => [dependent.dependentName, dependent.dependentDateBirth, option(dependent.dependentGender)].some(hasReviewValue) && (
        <section className="sv-review-group" key={index}>
          <h3>{t("SV_BOOKING_DEPENDENT", { number: index + 1 })}</h3>
          <ReviewFacts t={t} fields={[
            ["SV_DEPENDENT_NAME", index === 0 ? nameWithInvolvement(dependent.dependentName, owner.dependentNameChecked) : dependent.dependentName],
            ["SV_DEPENDENT_DATE_OF_BIRTH", dependent.dependentDateBirth],
            ["SV_DEPENDENT_GENDER", option(dependent.dependentGender)],
          ]} />
        </section>
      )),
    },
    {
      route: "business-details",
      title: "SV_VENDOR_BUSINESS_DETAILS",
      fields: [
        ["SV_VENDING_TYPE", option(business.vendingType)],
        ["SV_VENDING_LOCALITY", option(business.vendorLocality)],
        ["SV_VENDING_ZONES", option(business.vendingZones)],
        ["SV_LOCATION", business.location],
        ["SV_AREA_REQUIRED", business.areaRequired],
        ["SV_LOCAL_AUTHORITY_NAME", business.nameOfAuthority],
        ["SV_VENDING_PAYMENT", option(business.vendingPayment)],
        ["SV_VENDING_LISCENCE", business.vendingLiscence],
      ],
      extra: selectedDays.length > 0 && (
        <section className="sv-review-group">
          <h3>{t("SV_DAY_HOUR_OPERATION")}</h3>
          <table className="sv-review-hours">
            <thead><tr><th scope="col">{t("SV_DAY")}</th><th scope="col">{t("SV_FROM_TIME")}</th><th scope="col">{t("SV_TO_TIME")}</th></tr></thead>
            <tbody>
              {selectedDays.map((day) => (
                <tr key={day.name}>
                  <th scope="row">{t(day.name)}</th>
                  <td>{day.startTime ? formatTime(day.startTime) : "—"}</td>
                  <td>{day.endTime ? formatTime(day.endTime) : "—"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      ),
    },
    { route: "address-details", title: "SV_ADDRESS_DETAILS", fields: addressFields(address) },
    {
      route: "correspondence-address-details",
      title: "SV_CORRESPONDENCE_ADDRESS_DETAILS",
      fields: [
        ...addressFields(current.isAddressSame ? { ...address, streetName: current.cstreetName ?? address.streetName } : {
          houseNo: current.chouseNo, addressline1: current.caddressline1, addressline2: current.caddressline2, streetName: current.cstreetName,
          city: current.ccity, locality: current.clocality, pincode: current.cpincode, landmark: current.clandmark,
        }),
      ],
    },
    {
      route: "bank-details",
      title: "SV_BANK_DETAILS",
      fields: [
        ["SV_ACCOUNT_NUMBER", bank.accountNumber],
        ["SV_CONFIRM_ACCOUNT_NUMBER", bank.confirmAccountNumber],
        ["SV_IFSC_CODE", bank.ifscCode],
        ["SV_BANK_NAME", bank.bankName],
        ["SV_BANK_BRANCH_NAME", bank.bankBranchName],
        ["SV_ACCOUNT_HOLDER_NAME", bank.accountHolderName],
      ],
    },
    { route: "document-details", title: "SV_BOOKING_UPLOAD_DOCUMENTS", fields: documentFields },
    {
      route: "special-category",
      title: "SV_SPECIAL_CATEGORY_DETAILS",
      fields: [
        ["SV_CATEGORY", option(special.ownerCategory)],
        ...(special.ownerCategory?.code && special.ownerCategory.code !== "NONE" && categoryFile ? [["SV_DOCUMENT_DETAILS_LABEL", documentValue({
          fileStoreId: categoryFile, documentType: special.ownerCategory?.value || special.ownerCategory?.code,
        })]] : []),
      ],
      extra: schemes.length > 0 && (
        <section className="sv-review-group">
          <h3>{t("SV_BENEFICIARY_SCHEMES")}</h3>
          {schemes.map((scheme, index) => (
            <ReviewFacts key={index} t={t} fields={[
              ["SV_BOOKING_SCHEME", option(scheme.schemeName)],
              ["SV_ENROLLMENT_APPLICATION_NUMBER", scheme.enrollmentId],
            ]} />
          ))}
        </section>
      ),
    },
  ];

  return (
    <div className="sv-review">
      <header className="sv-review-heading">
        <h1>{t("SV_BOOKING_REVIEW_TITLE")}</h1>
        <p>{t("SV_BOOKING_REVIEW_INTRO")}</p>
      </header>
      <div className="sv-review-notice">
        <strong>{t("SV_BOOKING_REVIEW_READY")}</strong>
        <p>{t("SV_BOOKING_REVIEW_GUIDANCE")}</p>
      </div>
      {sections
        .filter(({ fields, extra }) => fields.some(([, value]) => hasReviewValue(value)) || React.Children.toArray(extra).length > 0)
        .map(({ route, title, fields, extra }, index) => (
          <section className="sv-review-card" key={route} aria-labelledby={`sv-review-${route}`}>
            <header>
              <span className="sv-review-number" aria-hidden="true">{index + 1}</span>
              <h2 id={`sv-review-${route}`}>{t(title)}</h2>
              <ActionButton applicationWizard step={route} sectionTitle={t(title)} />
            </header>
            <div className="sv-review-body">
              <ReviewFacts fields={fields} t={t} />
              {extra}
            </div>
          </section>
        ))}
      <div className="sv-review-declaration">
        <CheckBox label={t("SV_FINAL_DECLARATION_MESSAGE")} onChange={onDeclarationChange} />
        <SubmitBar label={t("SV_COMMON_BUTTON_SUBMIT")} onSubmit={onSubmit} disabled={!agree} />
      </div>
    </div>
  );
};

const SVCheckPage = ({ onSubmit, editdata, value = {}, renewalData, applicationWizard }) => {
  const { t } = useTranslation();
  const { owner, businessDetails, address, bankdetails, documents, specialCategoryData } = value;
  const [agree, setAgree] = useState(false);
  const isRenew = window.location.href.includes("renew") ? true : false; // creating common variable so that i dont have to write this much long condition every where
  const isMakePayment = window.location.href.includes("makePayment") ? true : false;

  const email = isRenew && isMakePayment
    ? renewalData?.vendorDetail?.[0]?.emailId
    : owner?.vendorDetails?.email ?? owner?.vendorDetails?.emailId;

  const setdeclarationhandler = () => {
    setAgree(!agree);
  };

  const columnName = useMemo(() => ([
    { Header: t("SV_WEEK_DAYS"), accessor: "name" },
    { Header: t("SV_START_TIME"), accessor: "startTime" },
    { Header: t("SV_END_TIME"), accessor: "endTime" }
  ]), []);

  const operationRows = useMemo(() => {
    if (isRenew) {
      return renewalData?.vendingOperationTimeDetails?.map(renew_data => ({
        name: renew_data?.dayOfWeek,
        startTime: formatTime(renew_data?.fromTime),
        endTime: formatTime(renew_data?.toTime)
      })) || [];
    }

    return businessDetails?.daysOfOperation
      ?.filter(day_time => day_time.isSelected)
      ?.map(day_time => ({
        name: day_time?.name,
        startTime: formatTime(day_time?.startTime),
        endTime: formatTime(day_time?.endTime)
      })) || [];
  }, [isRenew, renewalData, businessDetails]);

  // Process documents
  const improvedDoc = useMemo(() =>
    prepareDocuments(editdata, documents, applicationWizard ? specialCategoryData : undefined),
    [editdata, documents, applicationWizard, specialCategoryData]
  );

  const { data: pdfDetails, isLoading: pdfLoading } = Digit.Hooks.useDocumentSearch(
    improvedDoc,
    { enabled: improvedDoc?.length > 0 }
  );

  const applicationDocs = useMemo(() =>
    pdfDetails?.pdfFiles?.filter(doc => doc?.module === UPYOG_CONSTANTS.MODULE_NAME) || [],
    [pdfDetails]
  );

  if (applicationWizard) {
    return <WizardReview value={value} documents={improvedDoc} previews={applicationDocs} agree={agree}
      onDeclarationChange={setdeclarationhandler} onSubmit={onSubmit} t={t} />;
  }

  // Determine the gender value for display based on renewalData.
  // If gender is "M", set as "Male"; if "F", set as "Female"; otherwise, set as "Transgender".
  let gender;
  if (renewalData?.vendorDetail?.length > 0) {
    gender = renewalData?.vendorDetail[0]?.gender === "M" ? "Male" : renewalData?.vendorDetail?.gender === "F" ? "Female" : "Transgender";
  }

  /**
   *  This React component renders the Street Vendor Application Summary Page. 
   * It includes a timeline indicating the current step in the application process, followed by sections for 
   * Vendor Personal Details,
   * Business Details, 
   * Bank Details, 
   * Address Details, 
   * and Document Preview. 
   * Each section displays relevant information using the Row component, and includes action buttons for navigation to edit details. 
   * The page also features radio buttons for selecting disability status and beneficiary schemes, along with a checkbox for the final declaration.
   */



  return (
    <React.Fragment>
      {!isRenew ? <Timeline currentStep={7} /> : null}
      <Card>
        <CardHeader>{(isRenew) ? t("SV_RENEWAL_DETAILS") : t("SV_SUMMARY_PAGE")}</CardHeader>
        <div>
          <CardSubHeader>{t("SV_VENDOR_PERSONAL_DETAILS")}</CardSubHeader>
          <StatusTable style={applicationWizard ? undefined : { marginTop: "30px", marginBottom: "30px" }}>
            <Row
              label={t("SV_VENDOR_NAME")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.vendorDetail?.[0]?.name : owner?.vendorDetails?.vendorName))}`}
              actionButton={(isRenew) ? null : <ActionButton applicationWizard={applicationWizard} step="applicant-details" />}
            />
            <Row
              label={t("SV_REGISTERED_MOB_NUMBER")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.vendorDetail?.[0]?.mobileNo : owner?.vendorDetails?.mobileNumber))}`}
            />

            <Row
              label={t("SV_DATE_OF_BIRTH")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.vendorDetail?.[0]?.dob : owner?.vendorDetails?.vendorDateOfBirth))}`}
            />

            <Row
              label={t("SV_GENDER")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? gender : owner?.vendorDetails?.gender?.code))}`}
            />
            <Row
              label={t("SV_FATHER_NAME")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.vendorDetail?.[0]?.fatherName : owner?.vendorDetails?.fatherName))}`}
            />
            {
              email ?
                <Row
                  label={t("SV_EMAIL")}
                  text={email}
                /> : null
            }
            {owner?.spouseDetails?.spouseName && (
              <Row
                label={t("SV_SPOUSE_NAME")}
                text={
                  <span>
                    {t(checkForNA(owner?.spouseDetails?.spouseName))}
                    {" "}
                    <span className="astericColor">
                      ({t(owner?.spouseDependentChecked ? "INVOLVED" : "NOT INVOLVED")})
                    </span>
                  </span>
                }
              />
            )}
            {
              owner?.spouseDetails?.spouseDateBirth ?
                <Row
                  label={t("SV_SPOUSE_DATE_OF_BIRTH")}
                  text={`${t(checkForNA(owner?.spouseDetails?.spouseDateBirth))}`}
                /> : null
            }
            {owner?.dependentDetails?.[0]?.dependentName && (
              <Row
                label={t("SV_DEPENDENT_NAME")}
                text={
                  <span>
                    {t(checkForNA(owner?.dependentDetails?.[0]?.dependentName))}
                    {" "}
                    <span className="astericColor">
                      ({t(owner?.dependentNameChecked ? "INVOLVED" : "NOT INVOLVED")})
                    </span>
                  </span>
                }
              />
            )}
            {
              owner?.dependentDetails?.[0]?.dependentDateBirth ?
                <Row
                  label={t("SV_DEPENDENT_DATE_OF_BIRTH")}
                  text={`${t(checkForNA(owner?.dependentDetails?.[0]?.dependentDateBirth))}`}
                /> : null
            }
            {
              owner?.dependentDetails?.[0]?.dependentGender ?
                <Row
                  label={t("SV_DEPENDENT_GENDER")}
                  text={`${t(checkForNA(owner?.dependentDetails?.[0]?.dependentGender?.code))}`}
                /> : null
            }
          </StatusTable>
          <CardSubHeader>{t("SV_VENDOR_BUSINESS_DETAILS")}</CardSubHeader>
          <StatusTable style={applicationWizard ? undefined : { marginTop: "30px", marginBottom: "30px" }}>
            <Row
              label={t("SV_VENDING_TYPE")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.vendingActivity : businessDetails?.vendingType?.code))}`}
              actionButton={(isRenew) ? null : <ActionButton applicationWizard={applicationWizard} step="business-details" />}
            />
            <Row
              label={t("SV_VENDING_LOCALITY")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.localityValue : businessDetails?.vendorLocality?.name))}`}
            />
            <Row
              label={t("SV_VENDING_ZONES")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.vendingZoneValue : businessDetails?.vendingZones?.i18nKey))}`}
            />
            <Row
              label={t("SV_VENDING_PAYMENT")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.vendorPaymentFrequency : businessDetails?.vendingPayment?.value))}`}
            />
            <Row
              label={t("SV_AREA_REQUIRED")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.vendingArea : businessDetails?.areaRequired))}`}
            />
            <Row
              label={t("SV_LOCAL_AUTHORITY_NAME")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.localAuthorityName : businessDetails?.nameOfAuthority))}`}
            />
            {
              (renewalData?.vendingLicenseId || businessDetails?.vendingLiscence) ?
                <Row
                  label={t("SV_VENDING_LISCENCE")}
                  text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.vendingLicenseId : businessDetails?.vendingLiscence))}`}
                /> : null
            }

            <span style={{ marginTop: "5px", fontSize: "18px", fontWeight: "bold" }}>{t("SV_DAY_HOUR_OPERATION")}</span>
            <ApplicationTable
              t={t}
              data={operationRows}
              columns={columnName}
              getCellProps={(cellInfo) => ({
                style: {
                  minWidth: "150px",
                  padding: "10px",
                  fontSize: "16px",
                  paddingLeft: "20px",
                },
              })}
              isPaginationRequired={false}
              totalRecords={operationRows.length}
            />
          </StatusTable>
          {bankdetails?.accountNumber &&
            bankdetails?.ifscCode &&
            bankdetails?.bankName &&
            bankdetails?.bankBranchName &&
            bankdetails?.accountHolderName && (
              <React.Fragment>
                <CardSubHeader>{t("SV_BANK_DETAILS")}</CardSubHeader>
                <StatusTable style={applicationWizard ? undefined : { marginTop: "30px", marginBottom: "30px" }}>
                  <Row
                    label={t("SV_ACCOUNT_NUMBER")}
                    text={`${t(checkForNA(bankdetails?.accountNumber))}`}
                    actionButton={(isRenew) ? null : <ActionButton applicationWizard={applicationWizard} step="bank-details" />}
                  />
                  <Row
                    label={t("SV_IFSC_CODE")}
                    text={`${t(checkForNA(bankdetails?.ifscCode))}`}
                  />
                  <Row
                    label={t("SV_BANK_NAME")}
                    text={`${t(checkForNA(bankdetails?.bankName))}`}
                  />
                  <Row
                    label={t("SV_BANK_BRANCH_NAME")}
                    text={`${t(checkForNA(bankdetails?.bankBranchName))}`}
                  />
                  <Row
                    label={t("SV_ACCOUNT_HOLDER_NAME")}
                    text={`${t(checkForNA(bankdetails?.accountHolderName))}`}
                  />
                </StatusTable>
              </React.Fragment>
            )}
          <CardSubHeader>{t("SV_ADDRESS_DETAILS")}</CardSubHeader>
          <StatusTable style={applicationWizard ? undefined : { marginTop: "30px", marginBottom: "30px" }}>
            <Row
              label={t("SV_ADDRESS_LINE1")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.addressDetails?.[0]?.addressLine1 : address?.addressline1))}`}
              actionButton={(isRenew) ? null : <ActionButton applicationWizard={applicationWizard} step="address-details" />}
            />
            <Row
              label={t("SV_ADDRESS_LINE2")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.addressDetails?.[0]?.addressLine2 : address?.addressline2))}`}
            />
            <Row
              label={t("STREET_NAME")}
              text={checkForNA((isRenew && isMakePayment) ? renewalData?.addressDetails?.[0]?.streetName : address?.streetName)}
            />
            <Row
              label={t("SV_CITY")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.addressDetails?.[0]?.city : address?.city?.city?.name))}`}
            />
            <Row
              label={t("SV_LOCALITY")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.addressDetails?.[0]?.locality : address?.locality?.i18nKey))}`}
            />
            <Row
              label={t("SV_ADDRESS_PINCODE")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.addressDetails?.[0]?.pincode : address?.pincode))}`}
            />
            {(renewalData?.addressDetails?.[0]?.landmark || address?.landmark) ?
              <Row
                label={t("SV_LANDMARK")}
                text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.addressDetails?.[0]?.landmark : address?.landmark))}`}
              /> : null
            }
          </StatusTable>

          <CardSubHeader>{t("SV_ADDITIONAL_DETAILS")}</CardSubHeader>
          <StatusTable style={applicationWizard ? undefined : { marginBottom: "30px" }}>
            <Row
              label={t("SV_CATEGORY")}
              text={`${t(checkForNA((isRenew && isMakePayment) ? renewalData?.disabilityStatus : specialCategoryData?.ownerCategory?.value))}`}
              actionButton={(isRenew) ? null : <ActionButton applicationWizard={applicationWizard} step="special-category" />}
            />
            {/* Handles rendering of beneficiaryList based on renew data or the data from normal flow of code */}
            {specialCategoryData?.beneficiaryList[0]?.schemeName ?
              specialCategoryData?.beneficiaryList.map((item, i) => (
                <Fragment key={i}>
                  <Row
                    label={t("SV_BENEFICIARY_SCHEMES")}
                    text={`${t(checkForNA(item?.schemeName))}`}
                  />

                  < Row
                    label={t("SV_ENROLLMENT_APPLICATION_NUMBER")}
                    text={`${t(checkForNA(item?.enrollmentId))}`}
                  />
                </Fragment>
              ))
              : renewalData?.benificiaryOfSocialSchemes?.map((item, index) => (
                <Fragment key={index}>
                  <Row
                    label={t("SV_BENEFICIARY_SCHEMES")}
                    text={`${t(checkForNA(item?.schemeName))}`}
                  />

                  < Row
                    label={t("SV_ENROLLMENT_APPLICATION_NUMBER")}
                    text={`${t(checkForNA(item?.enrollmentId))}`}
                  />
                </Fragment>
              )
              )
            }
          </StatusTable>

          <CardSubHeader>{t("SV_DOCUMENT_DETAILS_LABEL")}</CardSubHeader>
          {<SVDocumnetPreview documents={getOrderDocuments(applicationDocs)} svgStyles={{}} isSendBackFlow={false} titleStyles={{ fontSize: "18px", "fontWeight": 700, marginBottom: "10px" }} />}
          <br></br>

          <CheckBox
            label={t("SV_FINAL_DECLARATION_MESSAGE")}
            onChange={setdeclarationhandler}
            styles={{ height: "auto", marginBottom: "30px", marginTop: "10px" }}
          />
        </div>

        {/* If Make Payment application, renders Make payment button otherwise renders the submit button */}
        {
          !isMakePayment ?
            <SubmitBar label={t("SV_COMMON_BUTTON_SUBMIT")} onSubmit={onSubmit} disabled={!agree} />
            :
            <Link to={{ pathname: `/sv-ui/citizen/payment/my-bills/sv-services/${renewalData?.applicationNo}`, state: { tenantId: renewalData?.tenantId, applicationNumber: renewalData?.applicationNo } }}>
              <SubmitBar label={t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")} disabled={!agree} />
            </Link>
        }
      </Card>
    </React.Fragment>
  );
};

export default React.memo(SVCheckPage);
