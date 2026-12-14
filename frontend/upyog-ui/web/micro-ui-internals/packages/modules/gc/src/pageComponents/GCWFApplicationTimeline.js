import { CardSectionHeader, CheckPoint, ConnectingCheckPoints, Loader, TelePhone, DisplayPhotos } from "@nudmcdgnpm/digit-ui-react-components";
import React, { Fragment } from "react";
import { useTranslation } from "react-i18next";

/**
 * GCWFCaption Component
 * 
 * Renders the caption content for a single workflow checkpoint.
 * Displays date, assignee name, mobile number, application channel source,
 * comments, workflow comments, and any attached photo thumbnails.
 * 
 * Props:
 * - `data`: Object containing date, name, mobileNumber, source, comment, wfComment, thumbnailsToShow
 * - `OpenImage`: Callback to open a full-size image in a new tab
 */
const GCWFCaption = ({ data, OpenImage }) => {
  const { t } = useTranslation();
  return (
    <div>
      {data.date && <p>{data.date}</p>}
      <p>{data.name}</p>
      {data.mobileNumber && <TelePhone mobile={data.mobileNumber} />}
      {data.source && <p>{t("ES_APPLICATION_DETAILS_APPLICATION_CHANNEL_" + data.source.toUpperCase())}</p>}
      {data.comment && <p>{data.comment}</p>}
      {data?.wfComment ? (
        <div>
          {data.wfComment.map((e, i) => (
            <div key={i} className="TLComments">
              <h3>{t("WF_COMMON_COMMENTS")}</h3>
              <p className="gc-gcwfapplication-timeline-wrapper">{e}</p>
            </div>
          ))}
        </div>
      ) : null}
      {data?.thumbnailsToShow?.thumbs?.length > 0 ? (
        <div className="TLComments">
          <h3>{t("CS_COMMON_ATTACHMENTS")}</h3>
          <DisplayPhotos srcs={data.thumbnailsToShow.thumbs} onClick={(src, index) => OpenImage(src, index, data.thumbnailsToShow)} />
        </div>
      ) : null}
    </div>
  );
};

/**
 * GCWFApplicationTimeline Component
 * 
 * Renders the workflow timeline for a GC application, showing all state transitions
 * with assignee details, timestamps, comments, and attachments.
 * Fetches workflow history using the `useWorkflowDetails` hook.
 * Renders a single `CheckPoint` for one-step workflows or `ConnectingCheckPoints` for multi-step.
 * 
 * Props:
 * - `application`: The GC application object containing tenantId, applicationNo/grbgApplicationNumber,
 *                  businessService, and channel
 */
const GCWFApplicationTimeline = ({ application }) => {
  const { t } = useTranslation();
  const businessService = application?.businessService || "garbage-service";
  const baseAppNo = application?.applicationNo;
  const activeConnLog =
    (application?.connectionLogs || []).find((l) => l?.status === "INITIATED") ||
    (application?.connectionLogs || [])[0];
  const workflowBusinessId =
    businessService !== "garbage-service" && activeConnLog?.requestNo
      ? activeConnLog.requestNo
      : baseAppNo;

  const { isLoading, data } = Digit.Hooks.useWorkflowDetails({
    tenantId: application?.tenantId,
    id: workflowBusinessId,
    moduleCode: businessService,
    config: {
      enabled: !!(application?.tenantId && workflowBusinessId),
      staleTime: 0,
      cacheTime: 0,
    },
  });

  function OpenImage(imageSource, index, thumbnailsToShow) {
    window.open(thumbnailsToShow?.fullImage?.[0], "_blank");
  }

  const getCheckpointLabel = (checkpoint, index) => {
    const rawState =
      (typeof index === "number" && data?.processInstances?.[index]?.state?.["state"]) ||
      checkpoint?.state ||
      checkpoint?.status ||
      application?.status;
    if (!rawState) return t("CS_NA");
    const wfKey = `WF_${businessService}_${rawState}`;
    const translatedWf = t(wfKey);
    if (translatedWf && translatedWf !== wfKey) return translatedWf;
    const statusKey = `GC_STATUS_${rawState}`;
    const translatedStatus = t(statusKey);
    if (translatedStatus && translatedStatus !== statusKey) return translatedStatus;
    return t(rawState);
  };

  const getTimelineCaptions = (checkpoint) => {
    if (checkpoint.state === "OPEN") {
      return <GCWFCaption data={{ date: checkpoint?.auditDetails?.lastModified, source: application?.channel || "" }} />;
    }
    return (
      <GCWFCaption
        data={{
          date: checkpoint?.auditDetails?.lastModified,
          name: checkpoint?.assignes?.[0]?.name || checkpoint?.assigner?.name,
          mobileNumber: checkpoint?.assignes?.[0]?.mobileNumber || checkpoint?.assigner?.mobileNumber,
          comment: checkpoint?.comment ? t(checkpoint.comment) : "",
          wfComment: checkpoint.wfComment,
          thumbnailsToShow: checkpoint?.thumbnailsToShow,
        }}
        OpenImage={OpenImage}
      />
    );
  };

  if (isLoading) return <Loader />;

  return (
    <React.Fragment>
      {data?.timeline?.length > 0 && (
        <Fragment>
          <CardSectionHeader className="gc-gcwfapplication-timeline-header">
            {t("CS_APPLICATION_DETAILS_APPLICATION_TIMELINE")}
          </CardSectionHeader>
          {data.timeline.length === 1 ? (
            <CheckPoint
              isCompleted={true}
              label={getCheckpointLabel(data.timeline[0])}
              customChild={getTimelineCaptions(data.timeline[0])}
            />
          ) : (
            <ConnectingCheckPoints>
              {data.timeline.map((checkpoint, index) => (
                <React.Fragment key={index}>
                  <CheckPoint
                    keyValue={index}
                    isCompleted={index === 0}
                    label={getCheckpointLabel(checkpoint, index)}
                    customChild={getTimelineCaptions(checkpoint)}
                  />
                </React.Fragment>
              ))}
            </ConnectingCheckPoints>
          )}
        </Fragment>
      )}
    </React.Fragment>
  );
};

export default GCWFApplicationTimeline;
