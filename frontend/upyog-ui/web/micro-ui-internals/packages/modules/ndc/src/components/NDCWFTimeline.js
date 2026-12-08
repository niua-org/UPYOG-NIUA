import React, { useState, useMemo } from "react";
import { useTranslation } from "react-i18next";
import {
  Card,
  CardSectionHeader,
  CheckPoint,
  ConnectingCheckPoints,
  Loader,
  LinkButton,
  TelePhone,
  DisplayPhotos,
} from "@nudmcdgnpm/digit-ui-react-components";

/**
 * Caption renderer for a single NDC workflow checkpoint.
 * Displays the checkpoint timestamp, actor name and optional designation,
 * phone number, submission channel, comments, workflow comments, and attachment thumbnails.
 *
 * @param {object} props - Component props.
 * @param {object} props.data - Normalized checkpoint caption payload.
 * @param {string} [props.data.date] - Formatted date of the workflow transition.
 * @param {string} [props.data.name] - Assigner or assignee display name.
 * @param {string|null} [props.data.designation] - Localized employee designation label.
 * @param {string} [props.data.mobileNumber] - Contact number rendered via `TelePhone`.
 * @param {string|null} [props.data.source] - Application submission channel code.
 * @param {string} [props.data.comment] - Primary workflow transition comment.
 * @param {string[]} [props.data.wfComment] - Additional workflow comment strings.
 * @param {object} [props.data.thumbnailsToShow] - Attachment thumbnails and full image URLs.
 * @param {Function} props.OpenImage - Handler invoked when an attachment thumbnail is clicked.
 * @param {Function} props.t - i18next translation function.
 * @param {boolean} [props.isEmployee=false] - Whether timeline is rendered in employee portal context; gates contact number display.
 * @returns {JSX.Element} Checkpoint caption block.
 */
const NDCWFCaption = ({ data, OpenImage, t, isEmployee = false }) => {
  return (
    <div style={{ marginTop: "6px" }}>
      {data?.date && (
        <p style={{ color: "#505A5F", fontSize: "14px", margin: "2px 0" }}>
          {data.date}
        </p>
      )}
      {data?.name && (
        <p style={{ fontWeight: 600, fontSize: "14px", color: "#0B0C0C", margin: "2px 0" }}>
          {data.name}
          {data?.designation ? (
            <span style={{ fontWeight: 400, color: "#505A5F", marginLeft: "6px" }}>
              ({data.designation})
            </span>
          ) : null}
        </p>
      )}
      {isEmployee && data?.mobileNumber && (
        <div style={{ margin: "2px 0" }}>
          <TelePhone mobile={data.mobileNumber} />
        </div>
      )}
      {data?.source && (
        <p style={{ color: "#505A5F", fontSize: "14px", margin: "2px 0" }}>
          {t("ES_APPLICATION_DETAILS_APPLICATION_CHANNEL_" + String(data.source).toUpperCase())}
        </p>
      )}
      {data?.comment && (
        <div className="checkpoint-comments-wrap" style={{ marginTop: "6px" }}>
          <h4 style={{ fontWeight: 600, fontSize: "14px", color: "#0B0C0C", margin: "0 0 2px 0" }}>
            {t("WF_COMMON_COMMENTS")}
          </h4>
          <p style={{ color: "#505A5F", fontSize: "14px", margin: 0, whiteSpace: "pre-wrap" }}>
            {data.comment}
          </p>
        </div>
      )}
      {Array.isArray(data?.wfComment) && data.wfComment.length > 0 && (
        <div style={{ marginTop: "6px" }}>
          <h4 style={{ fontWeight: 600, fontSize: "14px", color: "#0B0C0C", margin: "0 0 2px 0" }}>
            {t("WF_COMMON_COMMENTS")}
          </h4>
          {data.wfComment.map((c, i) => (
            <p key={i} style={{ color: "#505A5F", fontSize: "14px", margin: "2px 0", whiteSpace: "pre-wrap" }}>
              {c}
            </p>
          ))}
        </div>
      )}
      {data?.thumbnailsToShow?.thumbs?.length > 0 && (
        <div className="TLComments" style={{ marginTop: "8px" }}>
          <h4 style={{ fontWeight: 600, fontSize: "14px", color: "#0B0C0C", margin: "0 0 4px 0" }}>
            {t("CS_COMMON_ATTACHMENTS")}
          </h4>
          <DisplayPhotos
            srcs={data.thumbnailsToShow.thumbs}
            onClick={(src, idx) => OpenImage(src, idx, data.thumbnailsToShow)}
          />
        </div>
      )}
    </div>
  );
};

/**
 * Workflow timeline component for NDC applications using the standard UPYOG
 * `ConnectingCheckPoints` and `CheckPoint` layout.
 * Renders workflow transitions from passed `workflowDetails` or fetches them for `ndc-services`,
 * resolves checkpoint state labels, and enriches employee designations only for employee sessions
 * so citizen views do not trigger unauthorized HRMS employee searches.
 *
 * @param {object} props - Component props.
 * @param {object} [props.workflowDetails] - Pre-fetched workflow details object from `useWorkflowDetails`.
 * @param {object} [props.application] - NDC application object containing `applicationNo`, `tenantId`, `channel`, and `auditDetails`.
 * @param {string} [props.id] - Application business ID used when `application.applicationNo` is omitted.
 * @param {string} [props.tenantId] - Tenant ID override for workflow and employee lookups.
 * @param {string} [props.userType] - Portal context (`"citizen"` or `"employee"`); inferred from user/URL if omitted.
 * @param {Function} [props.t] - Optional i18next translation function.
 * @returns {JSX.Element|null} Timeline card, loader, or `null` when no transitions exist.
 */
const NDCWFTimeline = ({
  workflowDetails: propWorkflowDetails,
  application,
  id,
  tenantId: propTenantId,
  userType: propUserType,
  t: propT,
}) => {
  const { t: hookT } = useTranslation();
  const t = propT || hookT;

  const userInfo = Digit.UserService.getUser()?.info;
  const resolvedUserType =
    propUserType?.toLowerCase() ||
    userInfo?.type?.toLowerCase() ||
    (window.location.href.includes("/citizen") ? "citizen" : "employee");
  const isEmployee = resolvedUserType === "employee";

  const tenantId =
    propTenantId ||
    application?.tenantId ||
    Digit.ULBService.getCurrentTenantId();

  const businessId = id || application?.applicationNo;

  const fetchedWorkflow = Digit.Hooks.useWorkflowDetails({
    tenantId,
    id: businessId,
    moduleCode: "ndc-services",
    config: {
      enabled: !propWorkflowDetails && !!(tenantId && businessId),
    },
  });

  const workflowDetails = propWorkflowDetails || fetchedWorkflow;
  const isLoading = workflowDetails?.isLoading;
  const rawTimeline = workflowDetails?.data?.timeline || [];

  const [showAllTimeline, setShowAllTimeline] = useState(false);

  // Filter out intermediate SAVE_AS_DRAFT / DRAFT self-transitions so each stage appears once
  const timeline = useMemo(() => {
    if (!Array.isArray(rawTimeline)) return [];
    const filtered = rawTimeline.filter(
      (item) => item?.performedAction !== "SAVE_AS_DRAFT" && item?.performedAction !== "DRAFT"
    );
    return filtered.length > 0 ? filtered : rawTimeline;
  }, [rawTimeline]);

  // Fetch employee designations
  const userCodes = useMemo(() => {
    const codes = timeline
      .map((item) => item?.assigner?.userName || item?.assignes?.[0]?.userName)
      .filter(Boolean);
    return [...new Set(codes)].join(",");
  }, [timeline]);

  const { data: employeeData } = Digit.Hooks.useEmployeeSearch(
    tenantId,
    { codes: userCodes, isActive: true },
    { enabled: isEmployee && !!userCodes }
  );

  const designationMap = useMemo(() => {
    const map = {};
    if (employeeData?.Employees) {
      employeeData.Employees.forEach((emp) => {
        const assignment = emp?.assignments?.[0];
        if (assignment?.designation) {
          map[emp?.code] = `COMMON_MASTERS_DESIGNATION_${assignment.designation}`;
        }
      });
    }
    return map;
  }, [employeeData]);

  /**
   * Opens a full-size attachment image in a new browser tab.
   *
   * @param {string} imageSource - Fallback thumbnail or image URL.
   * @param {number} index - Clicked thumbnail index.
   * @param {object} thumbnailsToShow - Attachment map containing `images`, `fullImage`, and `thumbs`.
   */
  const OpenImage = (imageSource, index, thumbnailsToShow) => {
    const url =
      thumbnailsToShow?.images?.[index] ||
      thumbnailsToShow?.fullImage?.[index] ||
      imageSource;
    if (url) {
      window.open(url, "_blank", "noopener,noreferrer");
    }
  };

  /**
   * Resolves the localized status label for a workflow checkpoint using NDC key fallbacks.
   *
   * @param {object} checkpoint - Workflow timeline entry.
   * @returns {string} Localized checkpoint heading.
   */
  const getCheckpointLabel = (checkpoint) => {
    const stateCode = checkpoint?.state || checkpoint?.status;
    const action = checkpoint?.performedAction;

    if (action === "REOPEN") {
      return t("REOPEN");
    }

    const candidateKeys = [
      `WF_NDC-SERVICES_${stateCode}`,
      `WF_ndc-services_${stateCode}`,
      `WF_NDC_${stateCode}`,
      `WF_${stateCode}`,
      stateCode,
    ];

    for (const key of candidateKeys) {
      if (key && t(key) !== key) {
        return t(key);
      }
    }

    return stateCode || t("CS_COMMON_NA");
  };

  /**
   * Builds caption props and returns the rendered `NDCWFCaption` for a timeline entry.
   *
   * @param {object} checkpoint - Workflow timeline entry.
   * @returns {JSX.Element} Caption component for the checkpoint.
   */
  const getTimelineCaptions = (checkpoint) => {
    const userName =
      checkpoint?.assigner?.userName || checkpoint?.assignes?.[0]?.userName;
    const designationKey = designationMap[userName];
    const designation = designationKey ? t(designationKey) : null;

    const captionData = {
      date:
        checkpoint?.auditDetails?.lastModified ||
        checkpoint?.auditDetails?.created ||
        (application?.auditDetails?.lastModifiedTime
          ? Digit.DateUtils.ConvertEpochToDate(application.auditDetails.lastModifiedTime)
          : null),
      name: checkpoint?.assigner?.name || checkpoint?.assignes?.[0]?.name,
      designation,
      mobileNumber: isEmployee
        ? checkpoint?.assigner?.mobileNumber ||
          checkpoint?.assignes?.[0]?.mobileNumber
        : null,
      source: application?.channel || null,
      comment: checkpoint?.comment,
      wfComment: checkpoint?.wfComment,
      thumbnailsToShow: checkpoint?.thumbnailsToShow,
    };

    return (
      <NDCWFCaption
        data={captionData}
        OpenImage={OpenImage}
        t={t}
        isEmployee={isEmployee}
      />
    );
  };

  if (isLoading) {
    return <Loader />;
  }

  if (!timeline || timeline.length === 0) {
    return null;
  }

  const displayedTimeline = showAllTimeline ? timeline : timeline.slice(0, 2);

  return (
    <Card style={{ marginTop: "16px" }}>
      <CardSectionHeader style={{ marginBottom: "16px" }}>
        {t("CS_APPLICATION_DETAILS_APPLICATION_TIMELINE")}
      </CardSectionHeader>

      {timeline.length === 1 ? (
        <CheckPoint
          isCompleted={true}
          label={getCheckpointLabel(timeline[0])}
          customChild={getTimelineCaptions(timeline[0])}
        />
      ) : (
        <ConnectingCheckPoints>
          {displayedTimeline.map((checkpoint, index) => (
            <CheckPoint
              key={checkpoint?.id || checkpoint?.performedAction || index}
              keyValue={index}
              isCompleted={index === 0}
              label={getCheckpointLabel(checkpoint)}
              customChild={getTimelineCaptions(checkpoint)}
            />
          ))}
        </ConnectingCheckPoints>
      )}

      {timeline.length > 2 && (
        <div style={{ marginTop: "16px" }}>
          <LinkButton
            label={showAllTimeline ? t("COLLAPSE") : t("VIEW_TIMELINE")}
            onClick={() => setShowAllTimeline((prev) => !prev)}
          />
        </div>
      )}
    </Card>
  );
};

export default NDCWFTimeline;
