import { ActionBar, Header, Loader, MultiLink, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { useParams } from "react-router-dom";
import ApplicationDetailsTemplate from "../../../../templates/ApplicationDetails";
import { downloadGCReceipt, downloadGCAcknowledgement } from "../../utils";

/**
 * ApplicationDetails Component
 * 
 * Renders the employee view of the GC application details page.
 * Fetches application data using `useGCSearch`, shapes it for the shared
 * `ApplicationDetailsTemplate`, and renders workflow actions for employee processing.
 * 
 * Extracts applicant details, address, garbage collection unit information from
 * the API response and formats them into section-based detail cards.
 */
const ApplicationDetails = () => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const tenantId = Digit.ULBService.getCurrentTenantId();

  const params = useParams();
  // Reconstruct application number from URL paramsing
  let reconstructedAppNo = params.applicationNo;
  if (params["*"]) {
    reconstructedAppNo = `${params.applicationNo}/${params["*"]}`;
  }
  const applicationNo = decodeURIComponent(reconstructedAppNo);



  const [showOptions, setShowOptions] = useState(false);
  const { data: storeData } = Digit.Hooks.useStore.getInitData();
  const { tenants } = storeData || {};

  const { data: reciept_data, isLoading: recieptDataLoading } = Digit.Hooks.useRecieptSearch(
    { tenantId, businessService: "garbage-service", consumerCodes: applicationNo, isEmployee: true },
    { enabled: !!applicationNo }
  );
  const { isLoading, data: applicationDetails, refetch } = Digit.Hooks.gc.useGCApplicationDetail(
    t, tenantId, applicationNo,
    { enabled: !!applicationNo, cacheTime: 0, staleTime: 0 }
  );

  const application = applicationDetails?.applicationData?.applicationData;
  const businessService = application?.businessService || "garbage-service";
  const activeConnLog =
    (application?.connectionLogs || []).find((l) => l?.status === "INITIATED") ||
    (application?.connectionLogs || [])[0];
  const workflowBusinessId =
    businessService !== "garbage-service" && activeConnLog?.requestNo
      ? activeConnLog.requestNo
      : applicationNo;

  let workflowDetails = Digit.Hooks.useWorkflowDetails({
    tenantId: application?.tenantId || tenantId,
    id: workflowBusinessId,
    moduleCode: businessService,
    config: { enabled: !!application, staleTime: 0 },
  });

  const isApplicationApproved = [
    "APPROVED",
    "RECONNECTED",
    "ACTIVE",
    "PENDING_FOR_PAYMENT",
    "PAID",
    "DISCONNECTED",
    "PERMANENTLY_DISCONNECTED",
  ].includes(application?.status);

  const { data: liveBillData } = Digit.Hooks.useFetchPayment(
    {
      tenantId: application?.tenantId || tenantId,
      consumerCode: applicationNo,
      businessService: "garbage-service",
    },
    { enabled: Boolean(applicationNo && application && isApplicationApproved) }
  );

  const liveBillAmount = Number(liveBillData?.Bill?.[0]?.totalAmount || 0);
  const canMakePayment = Boolean(isApplicationApproved && liveBillAmount > 0);
  const collectPaymentUrl = `/upyog-ui/employee/payment/collect/garbage-service/${encodeURIComponent(applicationNo)}`;

  const hasActiveWorkflowActions = useMemo(() => {
    const roles = Digit.UserService.getUser()?.info?.roles?.map((r) => r.code) || [];
    const rawActions = workflowDetails?.data?.actionState?.nextActions || workflowDetails?.data?.nextActions || [];
    return rawActions.some((act) => !act.roles || roles.some((role) => act.roles.includes(role)));
  }, [workflowDetails?.data]);

  const effectiveWorkflowDetails = useMemo(() => {
    if (!canMakePayment || !hasActiveWorkflowActions || !workflowDetails?.data) {
      return workflowDetails;
    }
    const existingActionStateActions = workflowDetails.data.actionState?.nextActions;
    const existingNextActions = workflowDetails.data.nextActions;
    const paymentAction = {
      action: "MAKE_PAYMENT",
      redirectionUrl: { pathname: collectPaymentUrl },
    };

    const appendPaymentAction = (list) =>
      Array.isArray(list) && !list.some((a) => a.action === "MAKE_PAYMENT" || a.action === "PAY")
        ? [...list, paymentAction]
        : list;

    return {
      ...workflowDetails,
      data: {
        ...workflowDetails.data,
        ...(workflowDetails.data.actionState
          ? {
              actionState: {
                ...workflowDetails.data.actionState,
                nextActions: appendPaymentAction(existingActionStateActions),
              },
            }
          : {}),
        ...(existingNextActions ? { nextActions: appendPaymentAction(existingNextActions) } : {}),
      },
    };
  }, [canMakePayment, collectPaymentUrl, hasActiveWorkflowActions, workflowDetails]);

  const {
    isLoading: updatingApplication,
    isError: updateApplicationError,
    data: updateResponse,
    error: updateError,
    mutate,
  } = Digit.Hooks.gc.useGCApplicationAction(tenantId);

  const [showToast, setShowToast] = useState(null);
  const closeToast = () => setShowToast(null);

  const getAcknowledgement = () => downloadGCAcknowledgement(application, tenants, t);

  const downloadOptions = [];
  downloadOptions.push({ label: t("GC_DOWNLOAD_ACKNOWLEDGEMENT"), onClick: getAcknowledgement });
  if (reciept_data?.Payments?.length > 0 && !recieptDataLoading) {
    downloadOptions.push({
      label: t("GC_FEE_RECEIPT"),
      onClick: () => downloadGCReceipt(reciept_data.Payments[0].tenantId, reciept_data.Payments),
    });
  }
  if (isLoading || workflowDetails?.isLoading) return <Loader />;;

  if (!application) {
    return (
      <div className="gc-application-details-centered">
        <h2>{t("CS_GC_APPLICATION_NOT_FOUND")}</h2>
      </div>
    );
  }

  const detailsArray = applicationDetails?.applicationData?.applicationDetails || [];
  const appNo = application?.applicationNo || t("CS_NA");

  return (
    <div>
      <div className={`${"employee-application-details"} gc-application-details-bottom-spacing`}>
        <Header styles={{ marginLeft: "0px", paddingTop: "10px", fontSize: "32px" }}>{t("GC_APPLICATION_DETAILS")}</Header>
        <div className="gc-application-details-flex-row">
          {downloadOptions && downloadOptions.length > 0 && (
            <MultiLink
              className="multilinkWrapper employee-mulitlink-main-div"
              onHeadClick={() => setShowOptions(!showOptions)}
              displayOptions={showOptions}
              options={downloadOptions}
              downloadBtnClassName={"employee-download-btn-className"}
              optionsClassName={"employee-options-btn-className"}
            />
          )}
        </div>
      </div>
      <ApplicationDetailsTemplate
        id={workflowBusinessId}
        applicationDetails={{ applicationDetails: detailsArray, applicationData: application }}
        isLoading={isLoading}
        isDataLoading={isLoading}
        applicationData={application}
        mutate={mutate}
        workflowDetails={effectiveWorkflowDetails}
        businessService={businessService}
        moduleCode={businessService}
        showToast={showToast}
        setShowToast={setShowToast}
        closeToast={closeToast}
        timelineStatusPrefix={""}
        forcedActionPrefix={"WF_EMPLOYEE_GC"}
        statusAttribute={"status"}
        clearDataDetails={refetch}
        MenuStyle={{ color: "#FFFFFF", fontSize: "18px" }}
      />
      {canMakePayment && !hasActiveWorkflowActions && (
        <ActionBar>
          <SubmitBar
            label={t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")}
            onSubmit={() => navigate(collectPaymentUrl)}
          />
        </ActionBar>
      )}
    </div>
  );
};

export default ApplicationDetails;