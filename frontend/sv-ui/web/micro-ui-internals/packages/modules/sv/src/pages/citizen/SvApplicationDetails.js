import { ArrowLeft, Card, Header, ExternalLinkIcon, GenericFileIcon, Loader } from "@nudmcdgnpm/digit-ui-react-components";
import Button from "../../../../../react-components/src/atoms/Button";
import React, { useEffect } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate, useParams } from "react-router-dom";
import ViewTimeline from "../../components/ViewTimeline";
import { hasReviewValue, ReviewFacts } from "../../components/ReviewFacts";
import SVDetailsDownload from "../../components/SVDetailsDownload";
import getSVAcknowledgementData from "../../utils/getSVAcknowledgementData";



const SvApplicationDetails = () => {
  const { t } = useTranslation();
  const { applicationNo, tenantId } = useParams();
  const navigate = useNavigate();
  const { data: storeData } = Digit.Hooks.useStore.getInitData();
  const { tenants } = storeData || {};

  const { isLoading, error, data } = Digit.Hooks.sv.useSvSearchApplication(
    {
      tenantId,
      detail: true,
      filters: { applicationNumber: applicationNo, isDraftApplication: false },
    },
  );

  const application = data?.SVDetail?.[0];

  useEffect(() => {
    if (application) sessionStorage.setItem("streetvending", JSON.stringify(application));
  }, [application]);

  const { data: reciept_data, isLoading: recieptDataLoading } = Digit.Hooks.useRecieptSearch(
    {
      tenantId: tenantId,
      businessService: "sv-services",
      consumerCodes: applicationNo,
      isEmployee: false,
    },
    { enabled: applicationNo ? true : false }
  );
  // Step 1: Prepare document list safely
  const getApplicationDocs = application?.documentDetails?.map((doc) => ({
    ...doc,
    module: "StreetVending",
  })) || [];

  // Step 2: Fetch PDF details only if documents exist
  const { data: pdfDetails } = Digit.Hooks.useDocumentSearch(getApplicationDocs, { enabled: getApplicationDocs.length > 0 });

  // Step 3: Extract only StreetVending PDFs
  const applicationDocs = pdfDetails?.pdfFiles?.filter((pdf) => pdf?.module === "StreetVending") || [];

  const workflowApplication = application && {
    ...application,
    workflow: application.workflow || { businessService: "street-vending" },
  };

  const getAcknowledgementData = async () => {
    const applications = application || {};
    const tenantInfo = tenants?.find((tenant) => tenant.code === applications.tenantId);
    const acknowldgementDataAPI = await getSVAcknowledgementData({ ...applications }, tenantInfo, t);
    Digit.Utils.pdf.generate(acknowldgementDataAPI);
  };


  async function getRecieptSearch({ tenantId, payments, ...params }) {
    let response = { filestoreIds: [payments?.fileStoreId] };
    response = await Digit.PaymentService.generatePdf(tenantId, { Payments: [{ ...payments }] }, "svservice-receipt");
    const fileStore = await Digit.PaymentService.printReciept(tenantId, { fileStoreIds: response.filestoreIds[0] });
    window.open(fileStore[response?.filestoreIds[0]], "_blank");
  };

  const printCertificate = async () => {
    let response = await Digit.PaymentService.generatePdf(tenantId, { SVDetail: [data?.SVDetail?.[0]] }, "svcertificate");
    const fileStore = await Digit.PaymentService.printReciept(tenantId, { fileStoreIds: response.filestoreIds[0] });
    window.open(fileStore[response?.filestoreIds[0]], "_blank");
  };
  const printIdCard = async () => {
    let response = await Digit.PaymentService.generatePdf(tenantId, { SVDetail: [data?.SVDetail?.[0]] }, "svidentitycard");
    const fileStore = await Digit.PaymentService.printReciept(tenantId, { fileStoreIds: response.filestoreIds[0] });
    window.open(fileStore[response?.filestoreIds[0]], "_blank");
  };

  let downloadOptions = [];
  downloadOptions.push({
    label: t("SV_ACKNOWLEDGEMENT"),
    onClick: () => getAcknowledgementData(),
  });


  if (reciept_data && reciept_data?.Payments?.length > 0 && recieptDataLoading == false)
    downloadOptions.push({
      label: t("SV_FEE_RECIEPT"),
      onClick: () => getRecieptSearch({ tenantId: reciept_data?.Payments[0]?.tenantId, payments: reciept_data?.Payments[0] }),
    });
  if (reciept_data && reciept_data?.Payments?.length > 0 && recieptDataLoading == false)
    downloadOptions.push({
      label: t("SV_CERTIFICATE"),
      onClick: () => printCertificate(),
    });

  if (reciept_data && reciept_data?.Payments?.length > 0 && recieptDataLoading == false)
    downloadOptions.push({
      label: t("SV_ID_CARD"),
      onClick: () => printIdCard(),
    });

  const vendor = application?.vendorDetail?.find(({ relationshipType }) => relationshipType === "VENDOR") || {};
  const address = application?.addressDetails?.[0] || {};
  const sections = [
    ["SV_VENDOR_PERSONAL_DETAILS", [
      ["SV_VENDOR_NAME", vendor.name],
      ["SV_FATHER_NAME", vendor.fatherName],
      ["SV_REGISTERED_MOB_NUMBER", vendor.mobileNo],
      ["SV_DATE_OF_BIRTH", vendor.dob],
      ["SV_EMAIL", vendor.emailId],
    ]],
    ["SV_ADDRESS_DETAILS", [
      ["SV_HOUSE_NO", address.houseNo],
      ["SV_ADDRESS_LINE1", address.addressLine1],
      ["SV_ADDRESS_LINE2", address.addressLine2],
      ["STREET_NAME", address.streetName],
      ["SV_ADDRESS_PINCODE", address.pincode],
      ["SV_CITY", address.city],
      ["SV_LOCALITY", address.locality],
    ]],
    ["SV_VENDOR_BUSINESS_DETAILS", [
      ["SV_VENDING_ZONES", application?.vendingZoneValue],
      ["SV_VENDING_LOCALITY", application?.localityValue],
      ["SV_VENDING_TYPE", application?.vendingActivity && t(application.vendingActivity)],
      ["SV_AREA_REQUIRED", application?.vendingArea],
      ["SV_LOCAL_AUTHORITY_NAME", application?.localAuthorityName],
      ["SV_CATEGORY", application?.disabilityStatus && t(application.disabilityStatus)],
    ]],
  ];
  const schemes = (application?.benificiaryOfSocialSchemes || []).filter(({ schemeName, enrollmentId }) => schemeName || enrollmentId);

  return (
    <div className="sv-citizen-surface sv-citizen-details sv-review">
      <Button
        className="sv-application-back"
        onButtonClick={() => navigate(-1)}
        label={t("CS_COMMON_BACK")}
        icon={<span aria-hidden="true"><ArrowLeft /></span>}
      />
      <div className="sv-citizen-details-header">
        <div role="heading" aria-level={1}><Header>{t("SV_APPLICATION_DETAILS")}</Header></div>
        {application && (
          <SVDetailsDownload options={downloadOptions} label={t("CS_COMMON_DOWNLOAD")} />
        )}
      </div>
      {isLoading ? <Loader /> : !application ? (
        <p className="sv-citizen-application-notice" role={error ? "alert" : undefined}>
          {t(error ? "CS_SOMETHING_WENT_WRONG" : "SV_NO_APPLICATION_FOUND")}
        </p>
      ) : (
        <>
          <Card className="sv-review-card sv-review-body">
            <ReviewFacts t={t} fields={[
              ["SV_APPLICATION_NUMBER", application.applicationNo],
              ["SV_APPLICATION_STATUS", application.applicationStatus && t(application.applicationStatus)],
              ["SV_VALIDITY_DATE", application.validityDate || application.validTo],
              ["SV_CERTIFICATE_NUMBER", application.certificateNo],
            ]} />
          </Card>
          {sections.filter(([, fields]) => fields.some(([, value]) => hasReviewValue(value))).map(([title, fields]) => (
            <Card className="sv-review-card" key={title}>
              <header><h2>{t(title)}</h2></header>
              <div className="sv-review-body"><ReviewFacts fields={fields} t={t} /></div>
            </Card>
          ))}
          {schemes.length > 0 && (
            <Card className="sv-review-card">
              <header><h2>{t("SV_ADDITIONAL_DETAILS")}</h2></header>
              <div className="sv-review-body sv-details-schemes">
                {schemes.map((item, index) => <ReviewFacts key={index} t={t} fields={[
                  ["SV_BENEFICIARY_SCHEMES", item.schemeName && t(item.schemeName)],
                  ["SV_ENROLLMENT_APPLICATION_NUMBER", item.enrollmentId],
                ]} />)}
              </div>
            </Card>
          )}
          {getApplicationDocs.length > 0 && (
            <Card role="region" className="sv-review-card" aria-labelledby="sv-application-documents">
              <header><h2 id="sv-application-documents">{t("SV_DOCUMENT_DETAILS_LABEL")}</h2></header>
              <div className="sv-review-body">
                <ul className="sv-details-documents">
                  {getApplicationDocs.map((doc, index) => {
                    const url = applicationDocs.find(({ fileStoreId }) => fileStoreId === doc.fileStoreId)?.url;
                    const title = t(doc.documentType || "SV_DOCUMENT_DETAILS_LABEL");
                    const content = (
                      <>
                        <span className="sv-details-document-icon" aria-hidden="true"><GenericFileIcon /></span>
                        <span>{title}</span>
                      </>
                    );

                    return (
                      <li key={index}>
                        {url ? (
                          <a className="sv-details-document-tile" href={url} target="_blank" rel="noopener noreferrer">
                            {content}
                            <span className="sv-details-document-external" aria-hidden="true"><ExternalLinkIcon /></span>
                          </a>
                        ) : <div className="sv-details-document-tile">{content}</div>}
                      </li>
                    );
                  })}
                </ul>
              </div>
            </Card>
          )}
          <Card role="region" className="sv-review-card" aria-labelledby="sv-application-timeline">
            <header><h2 id="sv-application-timeline">{t("CS_APPLICATION_DETAILS_APPLICATION_TIMELINE")}</h2></header>
            <div className="sv-review-body">
              <ViewTimeline application={workflowApplication} id={application.applicationNo} userType="citizen" hideHeading />
            </div>
          </Card>
        </>
      )}
    </div>
  );
};

export default SvApplicationDetails;
