import {
  BreakLine,
  Card,
  CardSubHeader,
  CheckPoint,
  ConnectingCheckPoints,
  Loader,
  Row,
  StatusTable,
  LinkButton,
  PDFSvg
} from "@nudmcdgnpm/digit-ui-react-components";
import React, { Fragment, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import TLCaption from "./TLCaption";
import DocumentPreview from "./DocumentPreview";

/**
 * Renders application data, supporting documents, and the workflow timeline.
 *
 * @param {Object} props Component inputs.
 * @param {Object} props.applicationDetails Display sections and associated application data.
 * @param {Object} props.workflowDetails Timeline data and its loading state.
 * @param {boolean} props.isDataLoading Whether application data is loading.
 * @param {Object} props.applicationData Application record used for status and audit details.
 * @param {string} props.timelineStatusPrefix Prefix for workflow status translation keys.
 * @param {boolean} [props.showTimeLine=true] Whether to render the workflow timeline.
 * @param {boolean} [props.reviewLayout=false] Whether to render sections as review cards.
 * @param {string} [props.statusAttribute="status"] Checkpoint field used for status labels in a multi-step timeline.
 * @returns {React.ReactElement} Application details card.
 */
function ApplicationDetailsContent({
  applicationDetails,
  workflowDetails,
  isDataLoading,
  applicationData,
  timelineStatusPrefix,
  showTimeLine = true,
  reviewLayout = false,
  statusAttribute = "status"
}) {
  const { t } = useTranslation();

  const ownersSequences = applicationDetails?.applicationData?.owners

  /** Opens the full-size attachment.
   * @param {string} imageSource Source supplied by the caption callback.
   * @param {number} index Image index supplied by the caption callback.
   * @param {Object} thumbnailsToShow Attachment data with a fullImage URL array.
   * @returns {void}
   */
  function OpenImage(imageSource, index, thumbnailsToShow) {
    window.open(thumbnailsToShow?.fullImage?.[0], "_blank");
  }

  const [fetchBillData, updatefetchBillData] = useState({});

  /** Marks the empty bill-data result as loaded.
   * @param {string} tenantId Application tenant.
   * @param {string|string[]} propertyIds Property identifiers.
   * @param {Function} updatefetchBillData Setter for the bill data.
   * @param {Function} updateCanFetchBillData Setter for the bill loading state.
   * @returns {Promise<void>} Resolves after updating both states.
   */
  const setBillData = async (tenantId, propertyIds, updatefetchBillData, updateCanFetchBillData) => {
    let billData = {};
    updatefetchBillData(billData);
    updateCanFetchBillData({
      loading: false,
      loaded: true,
      canLoad: true,
    });
  };
  const [billData, updateCanFetchBillData] = useState({
    loading: false,
    loaded: false,
    canLoad: false,
  });

  if (applicationData?.status == "ACTIVE" && !billData.loading && !billData.loaded && !billData.canLoad) {
    updateCanFetchBillData({
      loading: false,
      loaded: false,
      canLoad: true,
    });
  }
  if (billData?.canLoad && !billData.loading && !billData.loaded) {
    updateCanFetchBillData({
      loading: true,
      loaded: false,
      canLoad: true,
    });
    setBillData(applicationData?.tenantId || tenantId, applicationData?.propertyId, updatefetchBillData, updateCanFetchBillData);
  }
  /** Formats an epoch timestamp as day/month/year.
   * @param {number|null} dateEpoch Timestamp in milliseconds.
   * @returns {string} Formatted date or NA for missing input.
   */
  const convertEpochToDateDMY = (dateEpoch) => {
    if (dateEpoch == null || dateEpoch == undefined || dateEpoch == "") {
      return "NA";
    }
    const dateFromApi = new Date(dateEpoch);
    let month = dateFromApi.getMonth() + 1;
    let day = dateFromApi.getDate();
    let year = dateFromApi.getFullYear();
    month = (month > 9 ? "" : "0") + month;
    day = (day > 9 ? "" : "0") + day;
    return `${day}/${month}/${year}`;
  };
  /**
   * Builds a caption from a checkpoint's assignee, comment, and attachments.
   *
   * @param {Object} checkpoint Workflow checkpoint to describe.
   * @returns {React.ReactElement} Timeline caption.
   */
  const getTimelineCaptions = (checkpoint) => {
    const caption = {
      date: convertEpochToDateDMY(applicationData?.auditDetails?.lastModifiedTime),
      name: checkpoint?.assignes?.[0]?.name,
      wfComment: checkpoint?.wfComment,
      mobileNumber: checkpoint?.assignes?.[0]?.mobileNumber,
      thumbnailsToShow: checkpoint?.thumbnailsToShow
    };
    return <TLCaption data={caption} OpenImage={OpenImage} />;
  };

  /** Translates a value unless it is marked as display text.
   * @param {string} dataValue Value or translation key.
   * @param {boolean} isNotTranslated Whether to display the value directly.
   * @returns {string} Display text.
   */
  const getTranslatedValues = (dataValue, isNotTranslated) => {
    if (dataValue) {
      return !isNotTranslated ? t(dataValue) : dataValue;
    } else {
      return t("NA");
    }
  };


  const isSV = window.location.href.includes("employee/sv");
  /** Formats a display value and appends its translated unit when present.
   * @param {Object} value Field descriptor with translation and unit options.
   * @returns {*} Formatted display value or the raw value when formatting is skipped.
   */
  const getTextValue = (value) => {
    if (value?.skip) return value.value;
    else if (value?.isUnit) return value?.value ? `${getTranslatedValues(value?.value, value?.isNotTranslated)} ${t(value?.isUnit)}` : t("N/A");
    else return value?.value ? getTranslatedValues(value?.value, value?.isNotTranslated) : t("N/A");
  };


  const [showAllTimeline, setShowAllTimeline] = useState(false);
  /**
   * Switches between the two most recent checkpoints and the full timeline.
   *
   * @returns {void}
   */
  const toggleTimeline = () => {
    setShowAllTimeline((prev) => !prev);
  }
  /**
   * Resolves a stored PDF and opens the first returned URL in a new tab.
   *
   * @param {string} fileId File store identifier.
   * @returns {void} Starts the asynchronous lookup.
   */
  const openFilePDF = (fileId) => {
    Digit.UploadServices.Filefetch([fileId], Digit.ULBService.getStateId()).then((res) => {

      // Extract the concatenated URL string
      const concatenatedUrls = res?.data?.fileStoreIds?.[0]?.url;

      if (concatenatedUrls) {
        // Split the string by commas to get individual URLs
        const urlArray = concatenatedUrls.split(',');

        // Pick the first URL (or any other logic to decide which URL to open)
        const fileUrl = urlArray[0];

        if (fileUrl) {
          window.open(fileUrl, '_blank'); // Open the file in a new tab
        } else {
          console.error('No valid URL found to open!');
        }
      } else {
        console.error('URL is missing in the response!');
      }
    }).catch((error) => {
      console.error('Error fetching file:', error);
    });
  };

  const ReviewSection = reviewLayout ? Card : "div";
  const SectionBody = reviewLayout ? "div" : Fragment;
  const sectionBodyProps = reviewLayout ? { className: "sv-review-body" } : {};
  const sections = applicationDetails?.applicationDetails ?? [];
  const visibleSections = reviewLayout
    ? sections.filter((detail) =>
        detail.values?.some(({ value }) => value != null && (typeof value !== "string" || value.trim() !== "")) ||
        detail.additionalDetails?.documents?.some(({ values }) => values?.length > 0) ||
        (detail.isTable && detail.tableRows?.length > 0) ||
        detail.Component ||
        detail.belowComponent ||
        detail.additionalDetails?.redirectUrl
      )
    : sections;

  return (
    <Card className={`application-details-content${isSV ? " employeeCard-override" : ""}`}>
      {visibleSections.map((detail, index) => (
        <React.Fragment key={index}>
          <ReviewSection className={reviewLayout ? "sv-review-card" : undefined}>
            {reviewLayout ? (
              <header>
                <h2>{t(detail.title)}</h2>
                {detail?.Component ? <detail.Component /> : null}
              </header>
            ) : index === 0 && !detail.asSectionHeader ? (
              <CardSubHeader className="application-details-subheading">{t(detail.title)}</CardSubHeader>
            ) : (
              <React.Fragment>
                <header className="card-section-header application-details-heading">
                  {t(detail.title)}
                  {detail?.Component ? <detail.Component /> : null}
                </header>
              </React.Fragment>
            )}
            <SectionBody {...sectionBodyProps}>
              {/* Here Render the table for adjustment amount details detail.isTable is true for that table*/}

              {detail?.isTable && (
                <table className="application-details-table">
                  <tr>
                    {detail?.headers.map((header, hIdx) => (
                      <th key={hIdx}>{t(header)}</th>
                    ))}
                  </tr>
                  {detail?.tableRows.map((row, index) => {
                    return <tr key={index}>
                      {row.map((element, idx) => (
                        Array.isArray(element) && element.length > 1 ? (
                          <td className="application-details-file-cell" key={idx}>
                            <div className="application-details-files">
                              {element.map((file, fileIndex) => (
                                <a
                                  key={fileIndex} // Ensure each <a> tag has a unique key
                                  onClick={() => openFilePDF(file.fileStoreId)}
                                  rel="noopener noreferrer"
                                  className="application-details-file-link"
                                >
                                  <PDFSvg />
                                </a>
                              ))}
                            </div>
                          </td>

                        ) : (
                          <td key={idx} className="application-details-value-cell">
                            {t(element)}
                          </td>
                        )
                      ))}
                    </tr>
                  })}
                </table>
              )}

              {detail?.additionalDetails?.documents && (
                <DocumentPreview documents={detail.additionalDetails.documents} reviewLayout={reviewLayout} />
              )}

              <StatusTable>
                {detail?.title &&
                  detail?.values?.map((value, index) => {
                    if (value.map === true && value.value !== "N/A") {
                      return <Row className="application-details-wrap-row" key={t(value.title)} label={t(value.title)} text={<img src={t(value.value)} alt="" privacy={value?.privacy} />} />;
                    }
                    if (value?.isLink == true) {
                      return (
                        <Row
                          key={t(value.title)}
                          label={t(value.title)}
                          text={
                            <div>
                              <Link to={value?.to}>
                                <span className="link application-details-link">
                                  {value?.value}
                                </span>
                              </Link>
                            </div>
                          }
                          last={index === detail?.values?.length - 1}
                          caption={value.caption}
                          className="border-none application-details-wrap-row"
                        />
                      );
                    }
                    return (
                      <div key={t(value.title)}>
                        {(<Row
                          key={t(value.title)}
                          label={t(value.title)}
                          text={getTextValue(value)}
                          last={index === detail?.values?.length - 1}
                          caption={value.caption}
                          className={`border-none application-details-wrap-row ${value.isBold ? "application-details-emphasized-row" : "application-details-regular-row"}`}
                          privacy={value?.privacy}
                        />
                        )}
                      </div>
                    )
                  })}
              </StatusTable>
            </SectionBody>
          </ReviewSection>
          {detail?.belowComponent && <detail.belowComponent />}
          {detail?.additionalDetails?.redirectUrl && (
            <div className="application-details-redirect">
              <Link to={detail?.additionalDetails?.redirectUrl?.url}>
                <span className="link application-details-link">
                  {detail?.additionalDetails?.redirectUrl?.title}
                </span>
              </Link>
            </div>
          )}

        </React.Fragment>
      ))}




      {showTimeLine && workflowDetails?.data?.timeline?.length > 0 && (
        <React.Fragment>
          {!reviewLayout && <BreakLine />}
          {(workflowDetails?.isLoading || isDataLoading) && <Loader />}
          {!workflowDetails?.isLoading && !isDataLoading && (
            <Fragment>
              <ReviewSection id="timeline" className={reviewLayout ? "sv-review-card" : undefined}
                aria-labelledby={reviewLayout ? "sv-application-timeline" : undefined}>
                {reviewLayout ? (
                  <header><h2 id="sv-application-timeline">{t("ES_APPLICATION_DETAILS_APPLICATION_TIMELINE")}</h2></header>
                ) : (
                  <header className="card-section-header application-details-timeline-heading">
                    {t("ES_APPLICATION_DETAILS_APPLICATION_TIMELINE")}
                  </header>
                )}
                <SectionBody {...sectionBodyProps}>
                  {workflowDetails?.data?.timeline && workflowDetails?.data?.timeline?.length === 1 ? (
                    <CheckPoint
                      isCompleted={true}
                      label={t(`${timelineStatusPrefix}${workflowDetails?.data?.timeline[0]?.state}`)}
                      customChild={getTimelineCaptions(workflowDetails?.data?.timeline[0])}
                    />
                  ) : (
                    <ConnectingCheckPoints>
                      {workflowDetails?.data?.timeline &&
                        workflowDetails?.data?.timeline.slice(0, showAllTimeline ? workflowDetails?.data.timeline.length : 2).map((checkpoint, index, arr) => {
                          let timelineStatusPostfix = "";
                          return (
                            <React.Fragment key={index}>
                              <CheckPoint
                                keyValue={index}
                                isCompleted={index === 0}
                                info={checkpoint.comment}
                                label={t(
                                  `${timelineStatusPrefix}${checkpoint?.[statusAttribute]
                                  }${timelineStatusPostfix}`
                                )}
                                customChild={getTimelineCaptions(checkpoint)}
                              />
                            </React.Fragment>
                          );
                        })}
                    </ConnectingCheckPoints>
                  )}
                  {workflowDetails?.data?.timeline?.length > 2 && (
                    <LinkButton label={showAllTimeline ? t("COLLAPSE") : t("VIEW_TIMELINE")} onClick={toggleTimeline}>
                    </LinkButton>
                  )}
                </SectionBody>
              </ReviewSection>
            </Fragment>
          )}
        </React.Fragment>
      )}
    </Card>
  );
}

export default ApplicationDetailsContent;
