import { CardSectionHeader, CheckPoint, ConnectingCheckPoints, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import React, { Fragment } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import Caption from "./Caption";


/**
 * ViewTimeline Component
 * 
 * This component displays the timeline of an application within a workflow. 
 * It shows various checkpoints representing the status and actions taken on 
 * the application. The key features include:
 * 
 * 1. **Loading State**: While the workflow details are being fetched, a loader 
 *    is displayed to indicate that data is being loaded.
 * 
 * 2. **Timeline Display**: Once the data is loaded, the timeline of checkpoints 
 *    is rendered. Each checkpoint shows the state of the application, along with 
 *    relevant details such as last modified date, comments, and assigned personnel.
 * 
 * 3. **Next Actions**: Based on the current state of the application, the 
 *    component determines what actions can be taken next (e.g., making a payment 
 *    or editing details) and provides buttons for those actions.
 * 
 * 4. **Image Handling**: If there are any images associated with checkpoints, 
 *    they can be opened in a new tab when clicked.
 * 
 * The component utilizes hooks for managing state and translations for 
 * internationalization. It also organizes the timeline into a visually 
 * appealing format with headers and connecting lines.
 */

const ViewTimeline = (props) => {
  const { t } = useTranslation();
  const businessService = props?.application?.workflow?.businessService;


  const { isLoading, data } = Digit.Hooks.useWorkflowDetails({
    tenantId: props.application?.tenantId,
    id: props.id,
    moduleCode: businessService,
  });


  function OpenImage(thumbnailsToShow) {
    window.open(thumbnailsToShow?.fullImage?.[0], "_blank");
  }

  const getTimelineCaption = (checkpoint) => {

    if (checkpoint.state === "OPEN") {
      const caption = {
        date: checkpoint?.auditDetails?.lastModified,
        source: props.application?.channel || "",
      };
      return caption;
    }
    else if (checkpoint.state) {
      const caption = {
        date: checkpoint?.auditDetails?.lastModified,
        name: checkpoint?.assignes?.[0]?.name,
        mobileNumber: checkpoint?.assignes?.[0]?.mobileNumber,
        comment: t(checkpoint?.comment),
        wfComment: checkpoint.wfComment,
        thumbnailsToShow: checkpoint?.thumbnailsToShow,
      };
      return caption;
    }


    else {
      const caption = {
        date: Digit.DateUtils.ConvertTimestampToDate(props.application?.auditDetails?.lastModified),
        name: checkpoint?.assigner?.name,
        comment: t(checkpoint?.comment),
      };
      return caption;
    }
  };

  const renderCheckpoint = (checkpoint, index, label) => {
    const { date, ...details } = getTimelineCaption(checkpoint);
    return (
      <CheckPoint
        isCompleted={index === 0}
        label={props.hideHeading ? (
          <span className="sv-timeline-event">
            <strong>{label}</strong>
            {date && <span>{date}</span>}
          </span>
        ) : label}
        customChild={<Caption data={props.hideHeading ? details : { date, ...details }} OpenImage={OpenImage} />}
      />
    );
  };

  const showNextActions = (nextActions) => {
    let nextAction = nextActions[0];
    const next = nextActions.map((action) => action.action);
    if (next.includes("PAY") || next.includes("EDIT")) {
      const editIndex = next.indexOf("EDIT");
      const currentIndex = editIndex > 0 ? editIndex : next.indexOf("PAY");
      nextAction = nextActions[currentIndex];
    }
    if (nextAction?.action !== "PAY" || props.userType !== "citizen") return null;

    const { applicationNo, tenantId } = props.application;
    const paymentPath = `/sv-ui/citizen/payment/my-bills/sv-services/${applicationNo}`;
    const state = { tenantId, applicationNumber: applicationNo };
    const label = t("CS_APPLICATION_DETAILS_MAKE_PAYMENT");

    return props.hideHeading ? (
      <div className="sv-timeline-actions">
        <Link className="sv-timeline-payment" to={paymentPath} state={state}>{label}</Link>
      </div>
    ) : (
      <div style={{ marginTop: "1em", width: "100%", marginBottom: "1.2em" }}>
        <Link to={paymentPath} state={state}><SubmitBar label={label} /></Link>
      </div>
    );
  };

  if (isLoading) {
    return <Loader />;
  }

  return (
    <React.Fragment>
      {!isLoading && (
        <Fragment>
          {!props.hideHeading && data?.timeline?.length > 0 && (
            <CardSectionHeader style={{ marginBottom: "16px", marginTop: "32px" }}>
              {t("CS_APPLICATION_DETAILS_APPLICATION_TIMELINE")}
            </CardSectionHeader>
          )}
          {data?.timeline?.length === 1
            ? renderCheckpoint(data.timeline[0], 0, t(data.timeline[0].state ? `WF_${businessService}_${data.timeline[0].state}` : "NA"))
            : (
              <ConnectingCheckPoints>
                {data?.timeline?.map((checkpoint, index) => {
                  const state = data.processInstances?.[index]?.state?.state;
                  const label = t(state ? `SV_${state}` : checkpoint.state ? `WF_${businessService}_${checkpoint.state}` : "NA");
                  return <Fragment key={index}>{renderCheckpoint(checkpoint, index, label)}</Fragment>;
                })}
              </ConnectingCheckPoints>
            )}
        </Fragment>
      )}
      {data?.nextActions?.length > 0 && showNextActions(data.nextActions)}
    </React.Fragment>
  );
};

export default ViewTimeline;