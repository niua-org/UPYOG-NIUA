import {
  Card,
  CardSectionHeader,
  Header,
  Loader,
  SubmitBar,
  ActionBar,
  Modal,
  Toast,
  TextArea,
  CardText,
  CloseSvg,
  MultiLink,
  Dropdown,
} from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useState, useMemo } from "react";
import { useTranslation } from "react-i18next";
import { useParams } from "react-router-dom";
import { useMutation, useQueryClient, useQuery } from "@tanstack/react-query";
import GCWFApplicationTimeline from "../../pageComponents/GCWFApplicationTimeline";
import { downloadGCReceipt, downloadGCAcknowledgement, multiUnits } from "../../utils";

/**
 * GCApplicationDetails Component (Citizen)
 * 
 * Displays detailed information about a GC application for Citizens (Owners and Tenants)
 * as defined in UPYOG Garbage Service HLD Section 3, Section 5, and Section 18:
 * - Displays Property ID, Floor Number, Property Type (Owner/Tenant), and Billed Amounts
 * - Enables bill payment via "Make Payment"
 * - Owner-Only Connection Lifecycle Actions (HLD Section 5.2):
 *   - DISCONNECT (Temporary Disconnection)
 *   - RECONNECT (Reconnection)
 *   - PERMANENT_DISCONNECT (Terminal Disconnection)
 *   with modal capturing reason and reasonDetails.
 */


const GCApplicationDetails = () => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const params = useParams();

  let reconstructedAppNo = params?.applicationNo || "";
  if (params?.["*"]) {
    reconstructedAppNo = `${params.applicationNo}/${params["*"]}`;
  }
  let applicationNo = "";
  try {
    applicationNo = reconstructedAppNo ? decodeURIComponent(reconstructedAppNo) : "";
  } catch (e) {
    applicationNo = reconstructedAppNo || "";
  }
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const stateId = Digit.ULBService.getStateId();
  const user = Digit.UserService.getUser()?.info || {};

  // Fetch lifecycle action reasons from MDMS
  const { data: { DisconnectionReason = [], ReconnectionReason = [], PermanentDisconnectionReason = [] } = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Garbage",
    [
      { name: "DisconnectionReason" },
      { name: "ReconnectionReason" },
      { name: "PermanentDisconnectionReason" },
    ],
    {
      select: (data) => data?.Garbage || {},
    }
  );

  const [showOptions, setShowOptions] = useState(false);
  const [selectedAction, setSelectedAction] = useState(null);
  const [selectedReason, setSelectedReason] = useState(null);
  const [comments, setComments] = useState("");
  const [showToast, setShowToast] = useState(null);
  const [activeHistoryModal, setActiveHistoryModal] = useState(null);

  // Normalize numeric epoch timestamps and ISO date strings for display.
  const formatDisplayDate = (val) => {
    if (!val) return t("CS_NA");
    try {
      if (typeof val === "number" || (!isNaN(Number(val)) && !String(val).includes("-") && !String(val).includes("/"))) {
        const num = Number(val);
        if (!isNaN(num) && num > 0) {
          if (Digit?.DateUtils?.ConvertEpochToDate) {
            return Digit.DateUtils.ConvertEpochToDate(num);
          }
          return new Date(num).toLocaleDateString("en-IN");
        }
      }
      const d = new Date(val);
      if (!isNaN(d.getTime())) {
        return d.toLocaleDateString("en-IN");
      }
      return String(val);
    } catch (e) {
      return String(val || t("CS_NA"));
    }
  };

  const formatFloor = (floor) => {
    if (floor === null || floor === undefined || floor === "") return t("CS_NA");
    const floorStr = String(floor).trim();
    if (floorStr === "0") {
      return t("GC_FLOOR_GROUND");
    }
    const fNum = parseInt(floorStr, 10);
    if (!isNaN(fNum)) {
      const suffix = fNum === 1 ? "st" : fNum === 2 ? "nd" : fNum === 3 ? "rd" : "th";
      return `${fNum}${suffix} Floor`;
    }
    return `${floorStr} Floor`;
  };

  useEffect(() => {
    if (showToast) {
      const timer = setTimeout(() => setShowToast(null), 6000);
      return () => clearTimeout(timer);
    }
  }, [showToast]);

  const searchCriteria = {
    applicationNumber: [applicationNo],
    applicationNo: applicationNo,
  };

  const { isLoading, data: gcData, refetch: refetchGCData, isFetching: isGCFetching } = Digit.Hooks.gc.useGCSearch(
    {
      tenantId,
      data: {
        searchCriteria: searchCriteria,
      },
      filters: { applicationNumber: applicationNo, applicationNo: applicationNo },
    },
    { enabled: !!applicationNo, cacheTime: 0, staleTime: 0 }
  );

  const application = gcData?.garbageApplications?.[0] || null;

  const businessService = application?.businessService || "garbage-service";

  const { data: storeData } = Digit.Hooks.useStore.getInitData();
  const { tenants } = storeData || {};

  const { data: reciept_data, isLoading: recieptDataLoading } = Digit.Hooks.useRecieptSearch(
    { tenantId, businessService: "garbage-service", consumerCodes: applicationNo },
    { enabled: !!applicationNo }
  );

  const GCDocuments = Digit?.ComponentRegistryService?.getComponent("GCDocuments");

  const { isLoading: isWorkflowLoading, data: workflowDetails } = Digit.Hooks.useWorkflowDetails({
    tenantId: tenantId,
    id: applicationNo,
    moduleCode: businessService,
    config: { staleTime: 0 },
  });

  const queryClient = useQueryClient();
  const { mutateAsync, isLoading: isSubmittingLifecycle } = useMutation({ mutationFn: (data) => Digit.GCServices.update(data, tenantId) });

  // Separate history queries - each triggers strictly when its respective View button opens the modal
  // 1. Payment Query: pre-wired for upcoming backend _bill endpoint (safe fallback while pending)
  const { data: rawBillLogs, isLoading: isPaymentLoading } = useQuery({
    queryKey: ["GC_PAYMENT_BILL_HISTORY", applicationNo],
    queryFn: async () => {
      try {
        const res = await Digit.CustomService.getResponse({
          url: "/gc-services/garbage/v1/_bill",
          params: { applicationNo, tenantId },
          data: {},
        });
        return Array.isArray(res) ? res : res?.bills || res?.billList || res?.paymentHistory || res?.billDetails || [];
      } catch (e) {
        // Backend endpoint not deployed yet: fails silently without breaking UI
        return [];
      }
    },
    enabled: activeHistoryModal === "PAYMENT" && !!applicationNo,
    staleTime: 0,
  });

  const { data: rawReconnLogs, isLoading: isReconnLoading } = useQuery({
    queryKey: ["GC_RECONNECTION_HISTORY", applicationNo],
    queryFn: async () => {
      try {
        const res = await Digit.GCServices.connectionHistory({}, tenantId, { applicationNo });
        return Array.isArray(res) ? res : res?.connectionLogs || [];
      } catch (e) {
        console.error("Error fetching reconnection history:", e);
        return [];
      }
    },
    enabled: activeHistoryModal === "RECONNECTION" && !!applicationNo,
    staleTime: 0,
  });

  const { data: rawDisconnLogs, isLoading: isDisconnLoading } = useQuery({
    queryKey: ["GC_DISCONNECTION_HISTORY", applicationNo],
    queryFn: async () => {
      try {
        const res = await Digit.GCServices.connectionHistory({}, tenantId, { applicationNo });
        return Array.isArray(res) ? res : res?.connectionLogs || [];
      } catch (e) {
        console.error("Error fetching disconnection history:", e);
        return [];
      }
    },
    enabled: activeHistoryModal === "DISCONNECTION" && !!applicationNo,
    staleTime: 0,
  });

  const CloseBtn = (props) => (
    <div onClick={props.onClick} style={{ cursor: "pointer" }}>
      <CloseSvg />
    </div>
  );

  const appData = application || {};
  const appNo = appData?.applicationNo || t("CS_NA");
  const appStatus = appData?.status || t("CS_NA");
  const connStatus = appData?.connectionStatus || "ACTIVE";
  // Block concurrent lifecycle requests while a workflow transition is in flight.
  const PENDING_LIFECYCLE_STATUSES = [
    "PENDING_FOR_VERIFICATION",
    "PENDING_FOR_APPROVAL",
    "EDIT_APPLICATION",
    "PENDING_FOR_DISCONNECTION_VERIFICATION",
    "PENDING_FOR_DISCONNECTION_APPROVAL",
    "PENDING_FOR_PERMANENT_DISCONNECTION_VERIFICATION",
    "PENDING_FOR_PERMANENT_DISCONNECTION_APPROVAL",
  ];
  const isLifecycleWorkflowPending = PENDING_LIFECYCLE_STATUSES.includes(appStatus);
  const isLifecycleActionDisabled = isLifecycleWorkflowPending || isSubmittingLifecycle;
  const pendingWorkflowTooltip = isLifecycleWorkflowPending
    ? t("GC_LIFECYCLE_REQUEST_PENDING") || "A request is already in progress. Please wait until the workflow is completed."
    : "";

  const dueDate = appData?.dueDate || null;
  const paymentStatus = appData?.paymentStatus || null;

  // Determine Owner vs Tenant Persona
  const specs = appData?.garbageSpecification || {};
  const propertyType = specs?.propertyType || "OWNER";
  const isOwner = propertyType === "OWNER" || user?.uuid === appData?.ownerUuid;
  const floorNo = specs?.floorNo || null;
  const childApps = appData?.childGarbageApplications || [];

  const getStatusColor = (status) => {
    switch (status) {
      case "APPROVED":
      case "ACTIVE":
        return "#00703c";
      case "DISCONNECTED":
        return "#a82227";
      case "PERMANENTLY_DISCONNECTED":
      case "REJECTED":
        return "#d4351c";
      default:
        return "#1d70b8";
    }
  };

  // Dynamic Reason Dropdowns from MDMS
  const disconnectReasons = useMemo(() => {
    return (DisconnectionReason || []).map((d) => ({
      code: d.code,
      i18nKey: `GC_REASON_${d.code}`,
      name: t(`GC_REASON_${d.code}`),
    }));
  }, [DisconnectionReason, t]);

  const reconnectReasons = useMemo(() => {
    return (ReconnectionReason || []).map((d) => ({
      code: d.code,
      i18nKey: `GC_REASON_${d.code}`,
      name: t(`GC_REASON_${d.code}`),
    }));
  }, [ReconnectionReason, t]);

  const permDisconnectReasons = useMemo(() => {
    return (PermanentDisconnectionReason || []).map((d) => ({
      code: d.code,
      i18nKey: `GC_REASON_${d.code}`,
      name: t(`GC_REASON_${d.code}`),
    }));
  }, [PermanentDisconnectionReason, t]);

  const submitLifecycleAction = async () => {
    if (!selectedAction || isSubmittingLifecycle) return;

    if (!selectedReason) {
      setShowToast({ key: "error", label: t("GC_PLEASE_SELECT_REASON") || "Please select a valid reason." });
      return;
    }

    try {
      const payloadApp = {
        ...appData,
        workflow: {
          action: selectedAction,
          comments: comments || `${selectedAction} initiated by owner.`,
          assignes: [],
        },
        connectionLog: {
          requestType:
            selectedAction === "DISCONNECT"
              ? "DISCONNECTION"
              : selectedAction === "RECONNECT"
                ? "RECONNECTION"
                : "PERMANENT_DISCONNECTION",
          reason: selectedReason?.code || selectedReason,
          reasonDetails: comments,
        },
      };

      const payload = {
        garbageApplications: [payloadApp],
      };

      await mutateAsync(payload);

      queryClient.invalidateQueries({ queryKey: ["GC_SEARCH_APPLICATIONS"] });
      queryClient.invalidateQueries({ queryKey: ["workFlowDetails"] });
      setShowToast({ key: "success", label: t(`GC_ACTION_SUCCESS_${selectedAction}`) || `${selectedAction} submitted successfully.` });
      setSelectedAction(null);
      setSelectedReason(null);
      setComments("");
      refetchGCData();
    } catch (error) {
      console.error("Workflow action error:", error);
      setShowToast({
        key: "error",
        label: error?.response?.data?.Errors?.[0]?.message || t("GC_ACTION_FAILED") || "Action failed to execute.",
      });
    }
  };

  const downloadOptions = [];
  downloadOptions.push({
    label: t("GC_DOWNLOAD_ACKNOWLEDGEMENT"),
    onClick: () => downloadGCAcknowledgement(appData, tenants, t),
  });
  if (reciept_data?.Payments?.length > 0 && !recieptDataLoading) {
    downloadOptions.push({
      label: t("GC_FEE_RECEIPT"),
      onClick: () => downloadGCReceipt(reciept_data.Payments[0].tenantId, reciept_data.Payments[0]),
    });
  }

  const docs = appData?.documents || [];

  const handleMakePayment = () => {
    navigate(`/upyog-ui/citizen/payment/my-bills/garbage-service/${appNo}`);
  };

  if (isLoading || isWorkflowLoading) {
    return <Loader />;
  }

  if (!application) {
    return (
      <div className="cardHeaderWithOptions">
        <Header>{t("GC_APPLICATION_NOT_FOUND") || "Application not found"}</Header>
      </div>
    );
  }

  // Address Details
  const address = appData?.propertyLocation || {};
  const addressAdditional = address?.additionalDetail || {};
  const propertyId = appData?.propertyId;
  const pincode = address?.pincode;
  const city = address?.city;
  const localityText = addressAdditional?.locality ? t(addressAdditional.locality) : address?.locality ? t(address.locality) : "";
  const street = addressAdditional?.streetName || address?.street;
  const houseNo = addressAdditional?.houseNo || address?.doorNo;
  const buildingName = addressAdditional?.houseName || address?.buildingName;
  const addressLine1 = address?.address1 || address?.addressline1;
  const addressLine2 = address?.address2 || address?.addressline2;
  const landmark = addressAdditional?.landmark || address?.landmark;

  // Applicant/Contact Details
  const applicantInfo = appData?.additionalDetail?.applicantDetails?.[0] || appData?.applicantDetails?.[0] || appData?.tenantDetails || {};
  const applicantName = applicantInfo?.name || appData?.name || t("CS_NA");
  const applicantMobile = applicantInfo?.mobileNumber || appData?.mobileNumber || t("CS_NA");
  const applicantEmail = applicantInfo?.emailId || appData?.emailId || t("CS_NA");

  // Specifications
  const oldGarbageId = appData?.grbgOldDetails?.oldGarbageId || specs?.oldGarbageId || appData?.oldGarbageNo;
  const typeOfCollection = specs?.unitType || specs?.collectionType;
  const category = specs?.category;
  const subCategory = specs?.subCategory;
  const subCategoryType = specs?.subCategoryType;
  const no_of_units = specs?.no_of_units;
  const specialCategory = specs?.specialCategory;
  const isInheritance = specs?.isInheritance;

  const getBillPeriod = (billDetails = []) => {
    if (!Array.isArray(billDetails) || billDetails.length === 0) return null;
    try {
      let sorted = [...billDetails].sort((x, y) => (y.fromPeriod || 0) - (x.fromPeriod || 0));
      const from = sorted[sorted.length - 1]?.fromPeriod;
      const to = sorted[0]?.toPeriod;
      if (from && to) {
        return `${formatDisplayDate(from)} to ${formatDisplayDate(to)}`;
      }
    } catch (e) {
      // fallback
    }
    return null;
  };

  // 1. Payment History: populated strictly from backend dev's bill endpoint / payload (NOT core collection-services)
  const livePayments = Array.isArray(rawBillLogs) && rawBillLogs.length > 0
    ? rawBillLogs
    : Array.isArray(appData?.paymentHistory)
      ? appData.paymentHistory
      : Array.isArray(appData?.payments)
        ? appData.payments
        : Array.isArray(appData?.billDetails)
          ? appData.billDetails
          : [];
  const paymentHistoryList = livePayments.length > 0
    ? livePayments.map((p, idx) => {
      const billDetails = p?.paymentDetails?.[0]?.bill?.billDetails || p?.billDetails;
      const derivedBillPeriod =
        p?.billPeriod ||
        getBillPeriod(billDetails) ||
        (p?.billingPeriodFrom && p?.billingPeriodTo ? `${formatDisplayDate(p.billingPeriodFrom)} to ${formatDisplayDate(p.billingPeriodTo)}` : null) ||
        (p?.fromPeriod && p?.toPeriod ? `${formatDisplayDate(p.fromPeriod)} to ${formatDisplayDate(p.toPeriod)}` : null) ||
        p?.billingPeriod ||
        p?.financialYear ||
        t("CS_NA");

      return {
        id: p?.id || p?.transactionNumber || p?.transactionNo || `PAY-${idx + 1}`,
        billPeriod: derivedBillPeriod,
        billNo: p?.billNo || p?.billNumber || p?.paymentDetails?.[0]?.bill?.billNumber || p?.paymentDetails?.[0]?.billNumber || t("CS_NA"),
        receiptNo: p?.receiptNo || p?.receiptNumber || p?.transactionNumber || p?.transactionNo || p?.paymentDetails?.[0]?.receiptNumber || t("CS_NA"),
        paymentDate: p?.paymentDate || p?.transactionDate || p?.receiptDate || p?.billingDate || p?.paymentDetails?.[0]?.receiptDate || p?.auditDetails?.createdTime,
        amount: p?.amount ?? p?.amountPaid ?? p?.totalAmountPaid ?? p?.paymentAmount ?? p?.paymentDetails?.[0]?.totalAmountPaid ?? 0,
        paymentMode: p?.paymentMode || p?.paymentType || p?.mode || "ONLINE",
        status: p?.paymentStatus || p?.status || "SUCCESS",
        rawPayment: p,
      };
    })
    : [];

  // 2. Reconnection History: Disconnection (pause) date -> Reconnected date
  const connLogsForReconn = Array.isArray(rawReconnLogs) && rawReconnLogs.length > 0
    ? rawReconnLogs
    : Array.isArray(appData?.connectionLogs)
      ? appData.connectionLogs
      : [];
  const liveReconn = connLogsForReconn.filter((log) => log?.requestType === "RECONNECTION");
  const reconnectionHistoryList = liveReconn.length > 0
    ? liveReconn.map((r, idx) => {
      let extractedDate = null;
      if (typeof r?.reasonDetails === "string") {
        const match = r.reasonDetails.match(/\d{4}-\d{2}-\d{2}/);
        if (match) extractedDate = match[0];
      }
      const priorDisconn = connLogsForReconn.find(
        (d) =>
          (d?.requestType === "DISCONNECTION" || d?.requestType === "PERMANENT_DISCONNECTION") &&
          (d?.auditDetails?.createdTime || 0) <= (r?.auditDetails?.createdTime || Infinity)
      );
      return {
        id: r?.id || `REC-${idx + 1}`,
        requestNo: r?.requestNo || r?.id || `GC-REC-${idx + 1}`,
        pauseDate: priorDisconn?.effectiveFrom || r?.effectiveTo || r?.disconnectionDate || extractedDate || r?.effectiveFrom,
        reconnectedDate: r?.effectiveFrom || r?.reconnectionDate || r?.auditDetails?.createdTime,
        reason: r?.reason ? t(`GC_REASON_${r.reason}`) : t("CS_NA"),
        remarks: typeof r?.reasonDetails === "string" ? r.reasonDetails : t("CS_NA"),
        status: r?.status || t("CS_NA"),
      };
    })
    : [];

  // 3. Disconnection History: Disconnection date
  const connLogsForDisconn = Array.isArray(rawDisconnLogs) && rawDisconnLogs.length > 0
    ? rawDisconnLogs
    : Array.isArray(appData?.connectionLogs)
      ? appData.connectionLogs
      : [];
  const DISCONNECTED_WORKFLOW_STATUSES = ["DISCONNECTED", "PERMANENTLY_DISCONNECTED"];
  const liveDisconn = connLogsForDisconn.filter(
    (log) =>
      (log?.requestType === "DISCONNECTION" || log?.requestType === "PERMANENT_DISCONNECTION") &&
      DISCONNECTED_WORKFLOW_STATUSES.includes(log?.workflowStatus ?? log?.status)
  );

  const disconnectionHistoryList = liveDisconn.length > 0
    ? liveDisconn.map((d, idx) => ({
      id: d?.id || `DISC-${idx + 1}`,
      requestNo: d?.requestNo || d?.id || `GC-DISC-${idx + 1}`,
      disconnectionType:
        d?.requestType === "PERMANENT_DISCONNECTION"
          ? t("GC_TYPE_PERMANENT") || "Permanent"
          : t("GC_TYPE_TEMPORARY") || "Temporary",
      pauseDate: d?.effectiveFrom || d?.auditDetails?.createdTime || t("CS_NA"),
      reason: d?.reason ? t(`GC_REASON_${d.reason}`) : t("CS_NA"),
      remarks: typeof d?.reasonDetails === "string" ? d.reasonDetails : t("CS_NA"),
      status: d?.status || t("CS_NA"),
    }))
    : [];

  return (
    <React.Fragment>
      <div>
        {/* Header with Title and MultiLink download dropdown (matching Employee view structure) */}
        <div className="cardHeaderWithOptions" style={{ marginBottom: "20px" }}>
          <Header styles={{ marginLeft: "0px", paddingTop: "10px", fontSize: "32px" }}>
            {t("GC_APPLICATION_DETAILS") || "Garbage Service Details"}
          </Header>
          {downloadOptions.length > 0 && (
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

        {/* Section 1: Application Summary */}
        <div className="app-details-section-card">
          <div className="app-details-section-header-wrap">
            <div className="app-details-section-title-wrap">
              <span className="app-details-section-accent-bar" />
              <CardSectionHeader className="app-details-section-title">
                {t("GC_APPLICATION_SUMMARY") || "Application Summary"}
              </CardSectionHeader>
            </div>
          </div>
          <div className="app-details-kv-grid">
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_APPLICATION_NUMBER_LABEL")}</p>
              <p className="app-details-kv-value">{appNo}</p>
            </div>
            {appData?.garbageNo && (
              <div className="app-details-kv-cell">
                <p className="app-details-kv-label">{t("GC_GARBAGE_NUMBER_LABEL")}</p>
                <p className="app-details-kv-value">{appData.garbageNo}</p>
              </div>
            )}
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_APPLICATION_STATUS_LABEL")}</p>
              <p className="app-details-kv-value" style={{ color: getStatusColor(appStatus), fontWeight: "bold" }}>
                {t(`GC_STATUS_${appStatus}`) || appStatus}
              </p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_PROPERTY_TYPE") || "Application Type"}</p>
              <p className="app-details-kv-value">
                <span
                  style={{
                    backgroundColor: propertyType === "OWNER" ? "#1d70b8" : "#00703c",
                    color: "#fff",
                    padding: "2px 8px",
                    borderRadius: "4px",
                    fontSize: "12px",
                    fontWeight: "bold",
                  }}
                >
                  {propertyType}
                </span>
              </p>
            </div>
            {floorNo && (
              <div className="app-details-kv-cell">
                <p className="app-details-kv-label">{t("GC_FLOOR_UNIT")}</p>
                <p className="app-details-kv-value">
                  {formatFloor(floorNo)}
                </p>
              </div>
            )}
            {dueDate && (
              <div className="app-details-kv-cell">
                <p className="app-details-kv-label">{t("GC_DUE_DATE")}</p>
                <p className="app-details-kv-value">{dueDate}</p>
              </div>
            )}
            {paymentStatus && (
              <div className="app-details-kv-cell">
                <p className="app-details-kv-label">{t("GC_PAYMENT_STATUS") || "Payment Status"}</p>
                <p className="app-details-kv-value">{paymentStatus}</p>
              </div>
            )}
          </div>
        </div>

        {/* Section 2: Applicant Details */}
        <div className="app-details-section-card">
          <div className="app-details-section-header-wrap">
            <div className="app-details-section-title-wrap">
              <span className="app-details-section-accent-bar" />
              <CardSectionHeader className="app-details-section-title">
                {t("ES_APPLICANT_DETAILS")}
              </CardSectionHeader>
            </div>
          </div>
          <div className="app-details-kv-grid">
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_APPLICANT_NAME")}</p>
              <p className="app-details-kv-value">{applicantName}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_MOBILE_NUMBER")}</p>
              <p className="app-details-kv-value">{applicantMobile}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_EMAIL_ID")}</p>
              <p className="app-details-kv-value">{applicantEmail}</p>
            </div>
          </div>
        </div>

        {/* Section 3: Property & Location Details */}
        <div className="app-details-section-card">
          <div className="app-details-section-header-wrap">
            <div className="app-details-section-title-wrap">
              <span className="app-details-section-accent-bar" />
              <CardSectionHeader className="app-details-section-title">
                {t("GC_PROPERTY_LOCATION_DETAILS")}
              </CardSectionHeader>
            </div>
          </div>
          <div className="app-details-kv-grid">
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_PROPERTY_ID")}</p>
              <p className="app-details-kv-value">{propertyId || t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_PINCODE")}</p>
              <p className="app-details-kv-value">{pincode || t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_CITY")}</p>
              <p className="app-details-kv-value">{city ? t(city) : t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_LOCALITY")}</p>
              <p className="app-details-kv-value">{localityText || t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_STREET_NAME")}</p>
              <p className="app-details-kv-value">{street || t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_HOUSE_NO")}</p>
              <p className="app-details-kv-value">{houseNo || t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_BUILDING_NAME")}</p>
              <p className="app-details-kv-value">{buildingName || t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_ADDRESS_LINE1")}</p>
              <p className="app-details-kv-value">{addressLine1 || t("CS_NA")}</p>
            </div>
            {addressLine2 && (
              <div className="app-details-kv-cell">
                <p className="app-details-kv-label">{t("GC_ADDRESS_LINE2")}</p>
                <p className="app-details-kv-value">{addressLine2}</p>
              </div>
            )}
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_LANDMARK")}</p>
              <p className="app-details-kv-value">{landmark || t("CS_NA")}</p>
            </div>
          </div>
        </div>

        {/* Section 4: Garbage Specifications */}
        <div className="app-details-section-card">
          <div className="app-details-section-header-wrap">
            <div className="app-details-section-title-wrap">
              <span className="app-details-section-accent-bar" />
              <CardSectionHeader className="app-details-section-title">
                {t("GC_GARBAGE_SPECIFICATIONS")}
              </CardSectionHeader>
            </div>
          </div>
          <div className="app-details-kv-grid">
            {oldGarbageId && (
              <div className="app-details-kv-cell">
                <p className="app-details-kv-label">{t("GC_OLD_GARBAGE_ID")}</p>
                <p className="app-details-kv-value">{oldGarbageId}</p>
              </div>
            )}
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_TYPE_OF_COLLECTION")}</p>
              <p className="app-details-kv-value">{typeOfCollection ? t(typeOfCollection) : t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_CATEGORY")}</p>
              <p className="app-details-kv-value">{category ? t(category) : t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_SUB_CATEGORY")}</p>
              <p className="app-details-kv-value">{subCategory ? t(subCategory) : t("CS_NA")}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_SUB_CATEGORY_TYPE")}</p>
              <p className="app-details-kv-value">{subCategoryType ? t(subCategoryType) : t("CS_NA")}</p>
            </div>
            {Array.isArray(multiUnits) && multiUnits.includes(typeOfCollection) && (
              <div className="app-details-kv-cell">
                <p className="app-details-kv-label">{t("GC_NO_OF_UNITS")}</p>
                <p className="app-details-kv-value">{no_of_units || "1"}</p>
              </div>
            )}
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_SPECIAL_CATEGORY")}</p>
              <p className="app-details-kv-value">{specialCategory ? t(specialCategory) : "NONE"}</p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_IS_INHERITANCE")}</p>
              <p className="app-details-kv-value">{isInheritance ? t("YES") : t("NO")}</p>
            </div>
          </div>
        </div>

        {/* Section 5: Documents */}
        {docs.length > 0 && (
          <div className="app-details-section-card">
            <div className="app-details-section-header-wrap">
              <div className="app-details-section-title-wrap">
                <span className="app-details-section-accent-bar" />
                <CardSectionHeader className="app-details-section-title">
                  {t("GC_GARBAGE_DOCUMENTS")}
                </CardSectionHeader>
              </div>
            </div>
            <div style={{ display: "flex", flexWrap: "wrap", gap: "16px" }}>
              {docs.map((doc, index) => (
                <div key={`doc-${index}`} style={{ minWidth: "220px", flex: "1 1 220px", marginBottom: "8px" }}>
                  <CardSectionHeader style={{ fontSize: "14px", fontWeight: "600", marginBottom: "4px" }}>
                    {t("GC_" + doc?.documentType?.replaceAll(".", "_"))}
                  </CardSectionHeader>
                  {GCDocuments ? (
                    <GCDocuments value={docs} Code={doc?.documentType} index={index} />
                  ) : (
                    <span>{doc?.documentType}</span>
                  )}
                </div>
              ))}
            </div>
          </div>
        )}

        {/* Section 6: Owner Cross-View: Tenant Floor Connections */}
        {isOwner && childApps.length > 0 && (
          <div className="app-details-section-card">
            <div className="app-details-section-header-wrap">
              <div className="app-details-section-title-wrap">
                <span className="app-details-section-accent-bar" />
                <CardSectionHeader className="app-details-section-title">
                  {t("GC_TENANT_APPLICATIONS") || "Tenant Floor Connections"}
                </CardSectionHeader>
              </div>
            </div>
            <div style={{ display: "flex", flexDirection: "column", gap: "12px", marginTop: "12px" }}>
              {childApps.map((child, cIdx) => {
                const childAppNo = child?.applicationNo || child?.garbageNo || `Tenant ${cIdx + 1}`;
                const childFloor = child?.garbageSpecification?.floorNo || child?.floorNo || `${cIdx + 1}`;
                const childName = child?.applicantDetails?.[0]?.name || child?.tenantDetails?.name || t("CS_NA");
                const childMobile = child?.applicantDetails?.[0]?.mobileNumber || child?.tenantDetails?.mobileNumber || t("CS_NA");
                const childStatus = child?.status || "APPLICATION_CREATED";
                const childConnStatus = child?.connectionStatus || childStatus;
                return (
                  <Card key={childAppNo} style={{ padding: "12px 16px", border: "1px solid #d6d5d4", borderRadius: "4px" }}>
                    <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "8px" }}>
                      <span style={{ fontWeight: "bold", fontSize: "16px" }}>
                        {formatFloor(childFloor)}: {childName}
                      </span>
                      <span
                        style={{
                          padding: "2px 8px",
                          borderRadius: "4px",
                          fontSize: "12px",
                          fontWeight: "bold",
                          color: "#fff",
                          backgroundColor:
                            childConnStatus === "ACTIVE" || childStatus === "APPROVED"
                              ? "#00703c"
                              : childConnStatus === "DISCONNECTED"
                                ? "#a82227"
                                : "#1d70b8",
                        }}
                      >
                        {childConnStatus}
                      </span>
                    </div>
                    <div className="app-details-kv-grid">
                      <div className="app-details-kv-cell">
                        <p className="app-details-kv-label">{t("GC_APPLICATION_NUMBER_LABEL")}</p>
                        <p className="app-details-kv-value">
                          <span className="link">
                            <a href={`/upyog-ui/citizen/gc/application-details/${childAppNo}`}>
                              {childAppNo}
                            </a>
                          </span>
                        </p>
                      </div>
                      <div className="app-details-kv-cell">
                        <p className="app-details-kv-label">{t("GC_MOBILE_NUMBER")}</p>
                        <p className="app-details-kv-value">{childMobile}</p>
                      </div>
                    </div>
                  </Card>
                );
              })}
            </div>
          </div>
        )}

        {/* Tenant notice */}
        {!isOwner && (
          <div style={{ padding: "12px", backgroundColor: "#f3f2f1", borderLeft: "4px solid #1d70b8", marginBottom: "24px", fontSize: "14px", color: "#505a5f" }}>
            {t("GC_TENANT_NOTICE_OWNER_AUTHORITY") || "Only the property owner has the authority to request connection disconnection or reconnection for this property."}
          </div>
        )}

        {/* Section: Unified History Card */}
        <div className="app-details-section-card">
          <div className="app-details-section-header-wrap">
            <div className="app-details-section-title-wrap">
              <span className="app-details-section-accent-bar" />
              <CardSectionHeader className="app-details-section-title">
                {t("GC_HISTORY") || "History"}
              </CardSectionHeader>
            </div>
          </div>

          <div style={{ display: "flex", gap: "16px", marginTop: "12px", flexWrap: "wrap" }}>
            {/* 1. Payment History */}
            <div
              style={{
                flex: "1 1 240px",
                backgroundColor: "#f8fafc",
                border: "1px solid #e2e8f0",
                borderRadius: "6px",
                padding: "16px",
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                gap: "12px",
              }}
            >
              <div>
                <span style={{ fontWeight: "700", fontSize: "15px", color: "#0f172a", display: "block" }}>
                  {t("GC_PAYMENT_HISTORY") || "Payment History"}
                </span>
                <span style={{ fontSize: "12px", color: "#64748b" }}>
                  {t("GC_PAYMENT_HISTORY_DESC_SHORT") || "Past bills & receipts"}
                </span>
              </div>
              <button
                type="button"
                className="btn-secondary"
                style={{
                  backgroundColor: "#1d70b8",
                  color: "#ffffff",
                  border: "none",
                  padding: "6px 16px",
                  borderRadius: "4px",
                  cursor: "pointer",
                  fontWeight: "bold",
                  fontSize: "14px",
                  whiteSpace: "nowrap",
                }}
                onClick={() => setActiveHistoryModal("PAYMENT")}
              >
                {t("GC_VIEW_BTN") || "View"}
              </button>
            </div>

            {/* 2. Reconnection History */}
            <div
              style={{
                flex: "1 1 240px",
                backgroundColor: "#f8fafc",
                border: "1px solid #e2e8f0",
                borderRadius: "6px",
                padding: "16px",
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                gap: "12px",
              }}
            >
              <div>
                <span style={{ fontWeight: "700", fontSize: "15px", color: "#0f172a", display: "block" }}>
                  {t("GC_RECONNECTION_HISTORY") || "Reconnection History"}
                </span>
                <span style={{ fontSize: "12px", color: "#64748b" }}>
                  {t("GC_RECONNECTION_HISTORY_DESC_SHORT") || "Restoration cycles"}
                </span>
              </div>
              <button
                type="button"
                className="btn-secondary"
                style={{
                  backgroundColor: "#1d70b8",
                  color: "#ffffff",
                  border: "none",
                  padding: "6px 16px",
                  borderRadius: "4px",
                  cursor: "pointer",
                  fontWeight: "bold",
                  fontSize: "14px",
                  whiteSpace: "nowrap",
                }}
                onClick={() => setActiveHistoryModal("RECONNECTION")}
              >
                {t("GC_VIEW_BTN") || "View"}
              </button>
            </div>

            {/* 3. Disconnection History */}
            <div
              style={{
                flex: "1 1 240px",
                backgroundColor: "#f8fafc",
                border: "1px solid #e2e8f0",
                borderRadius: "6px",
                padding: "16px",
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                gap: "12px",
              }}
            >
              <div>
                <span style={{ fontWeight: "700", fontSize: "15px", color: "#0f172a", display: "block" }}>
                  {t("GC_DISCONNECTION_HISTORY") || "Disconnection History"}
                </span>
                <span style={{ fontSize: "12px", color: "#64748b" }}>
                  {t("GC_DISCONNECTION_HISTORY_DESC_SHORT") || "Pause & disconnect logs"}
                </span>
              </div>
              <button
                type="button"
                className="btn-secondary"
                style={{
                  backgroundColor: "#1d70b8",
                  color: "#ffffff",
                  border: "none",
                  padding: "6px 16px",
                  borderRadius: "4px",
                  cursor: "pointer",
                  fontWeight: "bold",
                  fontSize: "14px",
                  whiteSpace: "nowrap",
                }}
                onClick={() => setActiveHistoryModal("DISCONNECTION")}
              >
                {t("GC_VIEW_BTN") || "View"}
              </button>
            </div>
          </div>
        </div>

        {/* Section 7: Workflow Timeline */}
        <div className="app-details-section-card">
          <div className="app-details-section-header-wrap">
            <div className="app-details-section-title-wrap">
              <span className="app-details-section-accent-bar" />
              <CardSectionHeader className="app-details-section-title">
                {t("CS_APPLICATION_DETAILS_APPLICATION_TIMELINE") || "Application Timeline"}
              </CardSectionHeader>
            </div>
          </div>
          <GCWFApplicationTimeline application={appData} />
        </div>

        {/* Action Bar for Payments, Edits, and Owner-Only Lifecycle actions */}
        <ActionBar style={{ display: "flex", gap: "10px", justifyContent: "flex-end" }}>
          {/* Edit Button */}
          {appStatus === "EDIT_APPLICATION" && (
            <SubmitBar
              label={t("GC_EDIT_APPLICATION") || "Edit Application"}
              onSubmit={() => navigate(`/upyog-ui/citizen/gc/edit/${appNo}`)}
            />
          )}

          {/* Make Payment Button */}
          {(appStatus === "PENDING_FOR_PAYMENT" || paymentStatus === "PENDING") && (
            <SubmitBar
              label={t("CS_APPLICATION_DETAILS_MAKE_PAYMENT") || "Make Payment"}
              onSubmit={handleMakePayment}
            />
          )}

          {/* Owner-Only Lifecycle Actions as per HLD Section 5.1 & 5.2 */}
          {isOwner && connStatus === "ACTIVE" && (
            <>
              <button
                type="button"
                className="btn-secondary"
                disabled={isLifecycleActionDisabled}
                title={pendingWorkflowTooltip}
                style={{
                  backgroundColor: "#a82227",
                  color: "#fff",
                  border: "none",
                  padding: "10px 18px",
                  fontWeight: "bold",
                  cursor: isLifecycleActionDisabled ? "not-allowed" : "pointer",
                  opacity: isLifecycleActionDisabled ? 0.5 : 1,
                  borderRadius: "4px",
                }}
                onClick={() => {
                  setSelectedAction("DISCONNECT");
                  setSelectedReason(disconnectReasons[0]);
                }}
              >
                {t("GC_ACTION_DISCONNECT") || "Disconnect Service"}
              </button>

              <button
                type="button"
                className="btn-danger"
                disabled={isLifecycleActionDisabled}
                title={pendingWorkflowTooltip}
                style={{
                  backgroundColor: "#d4351c",
                  color: "#fff",
                  border: "none",
                  padding: "10px 18px",
                  fontWeight: "bold",
                  cursor: isLifecycleActionDisabled ? "not-allowed" : "pointer",
                  opacity: isLifecycleActionDisabled ? 0.5 : 1,
                  borderRadius: "4px",
                }}
                onClick={() => {
                  setSelectedAction("PERMANENT_DISCONNECT");
                  setSelectedReason(permDisconnectReasons[0]);
                }}
              >
                {t("GC_ACTION_PERMANENT_DISCONNECT") || "Permanent Disconnection"}
              </button>
            </>
          )}

          {isOwner && connStatus === "DISCONNECTED" && (
            <>
              <button
                type="button"
                className="btn-primary"
                disabled={isLifecycleActionDisabled}
                title={pendingWorkflowTooltip}
                style={{
                  backgroundColor: "#00703c",
                  color: "#fff",
                  border: "none",
                  padding: "10px 18px",
                  fontWeight: "bold",
                  cursor: isLifecycleActionDisabled ? "not-allowed" : "pointer",
                  opacity: isLifecycleActionDisabled ? 0.5 : 1,
                  borderRadius: "4px",
                }}
                onClick={() => {
                  setSelectedAction("RECONNECT");
                  setSelectedReason(reconnectReasons[0]);
                }}
              >
                {t("GC_ACTION_RECONNECT") || "Reconnect Service"}
              </button>

              <button
                type="button"
                className="btn-danger"
                disabled={isLifecycleActionDisabled}
                title={pendingWorkflowTooltip}
                style={{
                  backgroundColor: "#d4351c",
                  color: "#fff",
                  border: "none",
                  padding: "10px 18px",
                  fontWeight: "bold",
                  cursor: isLifecycleActionDisabled ? "not-allowed" : "pointer",
                  opacity: isLifecycleActionDisabled ? 0.5 : 1,
                  borderRadius: "4px",
                }}
                onClick={() => {
                  setSelectedAction("PERMANENT_DISCONNECT");
                  setSelectedReason(permDisconnectReasons[0]);
                }}
              >
                {t("GC_ACTION_PERMANENT_DISCONNECT") || "Permanent Disconnection"}
              </button>
            </>
          )}
        </ActionBar>

        {/* Modal for Lifecycle Transitions (Disconnect, Reconnect, Permanent Disconnect) */}
        {selectedAction && (
          <Modal
            headerBarMain={
              <h1 className="heading-m">
                {selectedAction === "DISCONNECT"
                  ? t("GC_MODAL_TITLE_DISCONNECT") || "Temporary Service Disconnection"
                  : selectedAction === "RECONNECT"
                    ? t("GC_MODAL_TITLE_RECONNECT") || "Service Reconnection Request"
                    : t("GC_MODAL_TITLE_PERM_DISCONNECT") || "Permanent Service Disconnection"}
              </h1>
            }
            headerBarEnd={<CloseBtn onClick={() => setSelectedAction(null)} />}
            actionCancelLabel={t("CS_COMMON_CANCEL")}
            actionCancelOnSubmit={() => setSelectedAction(null)}
            actionSaveLabel={isSubmittingLifecycle ? (t("CS_COMMON_SUBMITTING") || "Submitting...") : (t("CS_COMMON_CONFIRM_SUBMIT") || "Confirm & Submit")}
            actionSaveOnSubmit={submitLifecycleAction}
            isDisabled={isSubmittingLifecycle}
          >
            <Card style={{ padding: "8px 0", boxShadow: "none", margin: 0 }}>
              {selectedAction === "PERMANENT_DISCONNECT" && (
                <div
                  style={{
                    backgroundColor: "#fff5f5",
                    border: "1px solid #d4351c",
                    padding: "12px",
                    borderRadius: "4px",
                    marginBottom: "16px",
                    color: "#d4351c",
                    fontSize: "13px",
                    fontWeight: "500",
                  }}
                >
                  ⚠️ {t("GC_PERMANENT_DISCONNECT_WARNING") || "Caution: Permanent disconnection terminates this garbage collection account permanently. No future reconnections will be permitted."}
                </div>
              )}

              {selectedAction === "DISCONNECT" && (
                <div
                  style={{
                    backgroundColor: "#fff8e6",
                    border: "1px solid #f3b200",
                    padding: "12px",
                    borderRadius: "4px",
                    marginBottom: "16px",
                    color: "#505a5f",
                    fontSize: "13px",
                  }}
                >
                  ℹ️ {t("GC_DISCONNECT_INFO") || "Monthly demand generation will immediately halt while disconnected. Only the property owner can reconnect."}
                </div>
              )}

              {selectedAction === "RECONNECT" && (
                <div
                  style={{
                    backgroundColor: "#f3fdf5",
                    border: "1px solid #00703c",
                    padding: "12px",
                    borderRadius: "4px",
                    marginBottom: "16px",
                    color: "#00703c",
                    fontSize: "13px",
                  }}
                >
                  ℹ️ {t("GC_RECONNECT_INFO") || "Monthly demand generation will resume upon approved reconnection. Zero arrears are required."}
                </div>
              )}

              <CardText style={{ fontWeight: "600", marginBottom: "6px" }}>
                {t("GC_SELECT_REASON") || "Select Reason"} <span style={{ color: "#d4351c" }}>*</span>
              </CardText>
              <Dropdown
                option={
                  selectedAction === "DISCONNECT"
                    ? disconnectReasons
                    : selectedAction === "RECONNECT"
                      ? reconnectReasons
                      : permDisconnectReasons
                }
                optionKey="name"
                selected={selectedReason}
                select={(val) => setSelectedReason(val)}
                placeholder={t("GC_CHOOSE_REASON") || "Choose a reason"}
                t={t}
              />

              <div style={{ marginTop: "16px" }}>
                <CardText style={{ fontWeight: "600", marginBottom: "6px" }}>
                  {t("GC_REASON_DETAILS_REMARKS") || "Remarks / Additional Details"}
                </CardText>
                <TextArea
                  value={comments}
                  onChange={(e) => setComments(e.target.value)}
                  placeholder={t("GC_ENTER_REMARKS_PLACEHOLDER") || "Enter remarks or inspection details..."}
                />
              </div>
            </Card>
          </Modal>
        )}

        {/* Modal Popup for Payment, Reconnection, and Disconnection History */}
        {activeHistoryModal && (
          <Modal
            headerBarMain={
              <h1 className="heading-m">
                {activeHistoryModal === "PAYMENT"
                  ? t("GC_PAYMENT_HISTORY_MODAL") || "Payment History (All Payments Done Till Date)"
                  : activeHistoryModal === "RECONNECTION"
                    ? t("GC_RECONNECTION_HISTORY_MODAL") || "Reconnection History"
                    : t("GC_DISCONNECTION_HISTORY_MODAL") || "Disconnection History"}
              </h1>
            }
            headerBarEnd={<CloseBtn onClick={() => setActiveHistoryModal(null)} />}
            actionCancelLabel={t("CS_COMMON_CLOSE") || "Close"}
            actionCancelOnSubmit={() => setActiveHistoryModal(null)}
            hideSubmit={true}
            popupStyles={{ width: "1050px", maxWidth: "96vw", maxHeight: "88vh" }}
          >
            <div style={{ padding: "8px 0", overflowX: "auto" }}>
              {/* 1. Payment History Table: matching PT layout in modal */}
              {activeHistoryModal === "PAYMENT" && (
                <div>
                  <div style={{ marginBottom: "12px", color: "#505a5f", fontSize: "14px" }}>
                    {t("GC_PAYMENTS_TILL_DATE_DESC") || "Showing all bill and service fee payments made for this garbage collection connection till date."}
                  </div>
                  {isPaymentLoading ? (
                    <Loader />
                  ) : paymentHistoryList.length === 0 ? (
                    <div style={{ padding: "32px 16px", textAlign: "center", color: "#505a5f", fontSize: "14px" }}>
                      {t("GC_NO_PAYMENTS_HISTORY") || "No payment history records found."}
                    </div>
                  ) : (
                    <div style={{ overflowX: "auto" }}>
                      <table className="app-details-modern-table" style={{ width: "100%", borderCollapse: "collapse", minWidth: "900px" }}>
                        <thead>
                          <tr>
                            <th>{t("PT_HISTORY_BILL_PERIOD") || "Bill Period"}</th>
                            <th>{t("PT_HISTORY_BILL_NO") || "Bill No."}</th>
                            <th>{t("PT_HISTORY_RECEIPT_NO") || "Receipt No."}</th>
                            <th>{t("PT_HISTORY_PAYMENT_DATE") || "Payment Date"}</th>
                            <th>{t("PT_HISTORY_AMOUNT_PAID") || "Amount Paid"}</th>
                            <th>{t("PT_HISTORY_PAYMENT_STATUS") || "Payment Status"}</th>
                            <th>{t("PT_DUPLICATE_TAX_BILLS") || "Duplicate Tax Bills"}</th>
                          </tr>
                        </thead>
                        <tbody>
                          {paymentHistoryList.map((item, idx) => (
                            <tr key={item.id || idx}>
                              <td>{item.billPeriod}</td>
                              <td style={{ fontWeight: "600" }}>{item.billNo}</td>
                              <td style={{ fontWeight: "600" }}>{item.receiptNo}</td>
                              <td>{formatDisplayDate(item.paymentDate)}</td>
                              <td style={{ fontWeight: "bold" }}>₹ {item.amount !== undefined ? item.amount : 0}</td>
                              <td>
                                <span
                                  style={{
                                    padding: "2px 8px",
                                    borderRadius: "4px",
                                    fontSize: "12px",
                                    fontWeight: "bold",
                                    backgroundColor:
                                      item.status === "SUCCESS" || item.status === "PAID" || item.status === "CS_PAID"
                                        ? "#e6f4ea"
                                        : "#fef7e0",
                                    color:
                                      item.status === "SUCCESS" || item.status === "PAID" || item.status === "CS_PAID"
                                        ? "#137333"
                                        : "#b06000",
                                  }}
                                >
                                  {t(`CS_${item.status}`) || item.status}
                                </span>
                              </td>
                              <td>
                                <button
                                  type="button"
                                  style={{
                                    background: "none",
                                    border: "none",
                                    color: "#1d70b8",
                                    textDecoration: "underline",
                                    cursor: "pointer",
                                    fontWeight: "600",
                                    display: "inline-flex",
                                    alignItems: "center",
                                    gap: "6px",
                                  }}
                                  onClick={() => {
                                    if (item.rawPayment) {
                                      downloadGCReceipt(item.rawPayment.tenantId || tenantId, item.rawPayment);
                                    } else {
                                      downloadGCReceipt(tenantId, {
                                        paymentDetails: [
                                          {
                                            receiptNumber: item.receiptNo,
                                            totalAmountPaid: item.amount,
                                            bill: { billNumber: item.billNo },
                                          },
                                        ],
                                      });
                                    }
                                  }}
                                >
                                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
                                    <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                                    <polyline points="7 10 12 15 17 10" />
                                    <line x1="12" y1="15" x2="12" y2="3" />
                                  </svg>
                                  {t("PT_DOWNLOAD_RECEIPT") || t("GC_DOWNLOAD_RECEIPT") || "Download"}
                                </button>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>
              )}

              {/* 2. Reconnection History Table: Disconnection date -> Reconnected date */}
              {activeHistoryModal === "RECONNECTION" && (
                <div>
                  <div style={{ marginBottom: "12px", color: "#505a5f", fontSize: "14px" }}>
                    {t("GC_RECONNECTION_HISTORY_DESC") || "Showing disconnection date and subsequent reconnected date for each restoration cycle."}
                  </div>
                  {isReconnLoading ? (
                    <Loader />
                  ) : reconnectionHistoryList.length === 0 ? (
                    <div style={{ padding: "32px 16px", textAlign: "center", color: "#505a5f", fontSize: "14px" }}>
                      {t("GC_NO_RECONNECTION_HISTORY") || "No reconnection records found."}
                    </div>
                  ) : (
                    <table className="app-details-modern-table" style={{ width: "100%", borderCollapse: "collapse" }}>
                      <thead>
                        <tr>
                          <th>{t("GC_REQUEST_NO") || "Request No"}</th>
                          <th>{t("GC_DISCONNECTION_DATE") || "Disconnection (Pause) Date"}</th>
                          <th>{t("GC_RECONNECTED_DATE") || "Reconnected Date"}</th>
                          <th>{t("GC_REASON") || "Reason"}</th>
                          <th>{t("GC_REMARKS") || "Remarks"}</th>
                          <th>{t("GC_STATUS") || "Status"}</th>
                        </tr>
                      </thead>
                      <tbody>
                        {reconnectionHistoryList.map((item, idx) => (
                          <tr key={item.id || idx}>
                            <td style={{ fontWeight: "600" }}>{item.requestNo}</td>
                            <td style={{ color: "#a82227", fontWeight: "600" }}>{formatDisplayDate(item.pauseDate)}</td>
                            <td style={{ color: "#00703c", fontWeight: "bold" }}>
                              {formatDisplayDate(item.reconnectedDate)}
                            </td>
                            <td>{item.reason}</td>
                            <td>{item.remarks}</td>
                            <td>
                              <span
                                style={{
                                  padding: "2px 8px",
                                  borderRadius: "4px",
                                  fontSize: "12px",
                                  fontWeight: "bold",
                                  backgroundColor: item.status === "APPROVED" ? "#e6f4ea" : "#e8f0fe",
                                  color: item.status === "APPROVED" ? "#137333" : "#1a73e8",
                                }}
                              >
                                {item.status}
                              </span>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  )}
                </div>
              )}

              {/* 3. Disconnection History Table: Disconnection date */}
              {activeHistoryModal === "DISCONNECTION" && (
                <div>
                  <div style={{ marginBottom: "12px", color: "#505a5f", fontSize: "14px" }}>
                    {t("GC_DISCONNECTION_HISTORY_DESC") || "Showing all service disconnection and pause events for this garbage account."}
                  </div>
                  {isDisconnLoading ? (
                    <Loader />
                  ) : disconnectionHistoryList.length === 0 ? (
                    <div style={{ padding: "32px 16px", textAlign: "center", color: "#505a5f", fontSize: "14px" }}>
                      {t("GC_NO_DISCONNECTION_HISTORY") || "No disconnection records found."}
                    </div>
                  ) : (
                    <table className="app-details-modern-table" style={{ width: "100%", borderCollapse: "collapse" }}>
                      <thead>
                        <tr>
                          <th>{t("GC_REQUEST_NO") || "Request No"}</th>
                          <th>{t("GC_DISCONNECTION_TYPE") || "Disconnection Type"}</th>
                          <th>{t("GC_DISCONNECTION_DATE") || "Disconnection Date"}</th>
                          <th>{t("GC_REASON") || "Reason"}</th>
                          <th>{t("GC_REMARKS") || "Remarks"}</th>
                          <th>{t("GC_STATUS") || "Status"}</th>
                        </tr>
                      </thead>
                      <tbody>
                        {disconnectionHistoryList.map((item, idx) => (
                          <tr key={item.id || idx}>
                            <td style={{ fontWeight: "600" }}>{item.requestNo}</td>
                            <td>
                              <span
                                style={{
                                  fontWeight: "600",
                                  color: String(item?.disconnectionType || "").includes("Permanent") ? "#d4351c" : "#a82227",
                                }}
                              >
                                {item.disconnectionType}
                              </span>
                            </td>
                            <td style={{ color: "#a82227", fontWeight: "bold" }}>
                              {formatDisplayDate(item.pauseDate)}
                            </td>
                            <td>{item.reason}</td>
                            <td>{item.remarks}</td>
                            <td>
                              <span
                                style={{
                                  padding: "2px 8px",
                                  borderRadius: "4px",
                                  fontSize: "12px",
                                  fontWeight: "bold",
                                  backgroundColor: item.status === "APPROVED" ? "#e6f4ea" : "#e8f0fe",
                                  color: item.status === "APPROVED" ? "#137333" : "#1a73e8",
                                }}
                              >
                                {item.status}
                              </span>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  )}
                </div>
              )}
            </div>
          </Modal>
        )}

        {showToast && (
          <Toast
            error={showToast.key === "error"}
            label={showToast.label}
            onClose={() => setShowToast(null)}
          />
        )}
      </div>
    </React.Fragment>
  );
};

export default GCApplicationDetails;
