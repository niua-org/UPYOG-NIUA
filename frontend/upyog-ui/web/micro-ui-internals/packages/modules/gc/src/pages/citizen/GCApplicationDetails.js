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
  LinkButton,
} from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useState, useMemo } from "react";
import { useTranslation } from "react-i18next";
import { useParams } from "react-router-dom";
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

  const reconstructedAppNo = params?.applicationNo || "";
  let applicationNo = "";
  try {
    applicationNo = reconstructedAppNo ? decodeURIComponent(reconstructedAppNo) : "";
  } catch (e) {
    applicationNo = reconstructedAppNo || "";
  }
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const stateId = Digit.ULBService.getStateId();
  const user = Digit.UserService.getUser()?.info || {};

  // Fetch lifecycle action reasons and pending statuses from MDMS
  const {
    data: {
      DisconnectionReason = [],
      ReconnectionReason = [],
      PermanentDisconnectionReason = [],
    } = {},
  } = Digit.Hooks.useEnabledMDMS(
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
  const [copiedAppNo, setCopiedAppNo] = useState(false);
  const [expandedChildApps, setExpandedChildApps] = useState({ 0: true });

  const handleCopyAppNo = (val) => {
    if (!val || !navigator?.clipboard?.writeText) return;
    navigator.clipboard.writeText(val);
    setCopiedAppNo(true);
    setTimeout(() => setCopiedAppNo(false), 1500);
  };

  const toggleChildApp = (idx) => {
    setExpandedChildApps((prev) => ({ ...prev, [idx]: !prev[idx] }));
  };

  const getStatusBadgeClass = (status) => {
    const upper = String(status || "").toUpperCase();
    if (["APPROVED", "RECONNECTED", "ACTIVE", "PAID"].includes(upper)) {
      return "status-badge-success";
    }
    if (["REJECTED", "DISCONNECTED", "PERMANENTLY_DISCONNECTED", "CANCELLED"].includes(upper)) {
      return "status-badge-danger";
    }
    if (upper.includes("PENDING") || upper.includes("INITIATED")) {
      return "status-badge-warning";
    }
    if (upper.includes("VERIF") || upper.includes("IN_PROGRESS") || upper.includes("EDIT")) {
      return "status-badge-info";
    }
    return "status-badge-neutral";
  };

  const renderKVCell = (labelKey, val, keyProp) => {
    const na = t("CS_NA");
    const displayVal = val === null || val === undefined || val === "" ? na : val;
    const isMuted = displayVal === na;
    return (
      <div className="app-details-kv-cell" key={keyProp || labelKey}>
        <p className="app-details-kv-label">{t(labelKey)}</p>
        <p className={`app-details-kv-value ${isMuted ? "muted" : ""}`}>{displayVal}</p>
      </div>
    );
  };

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

  const formatSingleFloor = (floorStr) => {
    if (floorStr === "0") {
      return t("GC_FLOOR_GROUND");
    }
    if (floorStr === "0-B") {
      return t("GC_FLOOR_0_UNIT_2") || "Ground Floor - Portion / Unit 2 (0-B)";
    }
    const fNum = Number(floorStr);
    if (!Number.isNaN(fNum) && String(fNum) === floorStr) {
      const suffix = fNum === 1 ? "st" : fNum === 2 ? "nd" : fNum === 3 ? "rd" : "th";
      return `${fNum}${suffix} Floor`;
    }
    return `${floorStr} Floor`;
  };

  const formatFloor = (floor) => {
    if (floor === null || floor === undefined || floor === "") return t("CS_NA");
    return String(floor)
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean)
      .map(formatSingleFloor)
      .join(", ");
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
  const activeConnLog =
    (application?.connectionLogs || []).find((l) => l?.status === "INITIATED") ||
    (application?.connectionLogs || [])[0];
  const workflowBusinessId =
    businessService !== "garbage-service" && activeConnLog?.requestNo
      ? activeConnLog.requestNo
      : applicationNo;

  const { data: storeData } = Digit.Hooks.useStore.getInitData();
  const { tenants } = storeData || {};

  const { data: reciept_data, isLoading: recieptDataLoading } = Digit.Hooks.useRecieptSearch(
    { tenantId, businessService: "garbage-service", consumerCodes: applicationNo },
    { enabled: !!applicationNo }
  );

  const GCDocuments = Digit?.ComponentRegistryService?.getComponent("GCDocuments");

  const {
    isLoading: isWorkflowLoading,
    data: workflowDetails,
    revalidate: revalidateWorkflow,
  } = Digit.Hooks.useWorkflowDetails({
    tenantId: tenantId,
    id: workflowBusinessId,
    moduleCode: businessService,
    config: { enabled: !!application, staleTime: 0, cacheTime: 0 },
  });

  const { mutateAsync } = Digit.Hooks.gc.useGCApplicationAction(tenantId);

  const [rawBillLogs, setRawBillLogs] = useState([]);
  const [isPaymentLoading, setIsPaymentLoading] = useState(false);
  const [rawReconnLogs, setRawReconnLogs] = useState([]);
  const [isReconnLoading, setIsReconnLoading] = useState(false);
  const [rawDisconnLogs, setRawDisconnLogs] = useState([]);
  const [isDisconnLoading, setIsDisconnLoading] = useState(false);

  // Separate history queries - each triggers strictly when its respective View button opens the modal
  useEffect(() => {
    if (!applicationNo || !activeHistoryModal) return;

    let cancelled = false;
    const fetchHistory = async () => {
      if (activeHistoryModal === "PAYMENT") {
        setIsPaymentLoading(true);
        try {
          const res = await Digit.GCServices.bill({}, tenantId, { applicationNo });
          if (!cancelled) {
            setRawBillLogs(Array.isArray(res) ? res : []);
          }
        } catch (e) {
          if (!cancelled) setRawBillLogs([]);
        } finally {
          if (!cancelled) setIsPaymentLoading(false);
        }
      } else if (activeHistoryModal === "RECONNECTION") {
        setIsReconnLoading(true);
        try {
          const res = await Digit.GCServices.connectionHistory({}, tenantId, { applicationNo });
          if (!cancelled) {
            setRawReconnLogs(Array.isArray(res) ? res : res?.connectionLogs || []);
          }
        } catch (e) {
          console.error("Error fetching reconnection history:", e);
          if (!cancelled) setRawReconnLogs([]);
        } finally {
          if (!cancelled) setIsReconnLoading(false);
        }
      } else if (activeHistoryModal === "DISCONNECTION") {
        setIsDisconnLoading(true);
        try {
          const res = await Digit.GCServices.connectionHistory({}, tenantId, { applicationNo });
          if (!cancelled) {
            setRawDisconnLogs(Array.isArray(res) ? res : res?.connectionLogs || []);
          }
        } catch (e) {
          console.error("Error fetching disconnection history:", e);
          if (!cancelled) setRawDisconnLogs([]);
        } finally {
          if (!cancelled) setIsDisconnLoading(false);
        }
      }
    };

    fetchHistory();
    return () => {
      cancelled = true;
    };
  }, [activeHistoryModal, applicationNo, tenantId]);

  const CloseBtn = (props) => (
    <div onClick={props.onClick} className="gc-cursor-pointer">
      <CloseSvg />
    </div>
  );

  const appData = application || {};
  const appNo = appData?.applicationNo || t("CS_NA");
  const appStatus = appData?.status || t("CS_NA");
  const connStatus = appData?.connectionStatus || null;

  const dueDate = appData?.dueDate || null;
  const paymentStatus = appData?.paymentStatus || null;

  // Determine Owner vs Tenant Persona (match by ownerUuid or registered owner mobileNumber)
  const specs = appData?.garbageSpecification || {};
  const propertyType = specs?.propertyType || null;
  const ownerMobileOnApp = appData?.applicantDetails?.[0]?.mobileNumber;
  const isOwner = Boolean(
    (user?.uuid && appData?.ownerUuid && user.uuid === appData.ownerUuid) ||
      (propertyType !== "TENANT" &&
        user?.mobileNumber &&
        ownerMobileOnApp &&
        String(user.mobileNumber) === String(ownerMobileOnApp))
  );
  const floorNo = appData?.floorNo ?? specs?.floorNo ?? null;
  const childApps = appData?.childGarbageApplications || [];

  const isApplicationApproved = [
    // "APPROVED",
    "RECONNECTED",
    "ACTIVE",
    "PENDING_FOR_PAYMENT",
    "PAID",
    "DISCONNECTED",
    "PERMANENTLY_DISCONNECTED",
  ].includes(appStatus);

  const { data: liveBillData } = Digit.Hooks.useFetchPayment(
    {
      tenantId: appData?.tenantId || tenantId,
      consumerCode: appNo,
      businessService: "garbage-service",
    },
    { enabled: Boolean(appNo && appNo !== t("CS_NA") && isApplicationApproved) }
  );
  const liveBillAmount = liveBillData?.Bill?.[0]?.totalAmount;
  const canMakePayment =
    isApplicationApproved &&
    (appStatus === "PENDING_FOR_PAYMENT" ||
      paymentStatus === "PENDING" ||
      paymentStatus === "PENDING_FOR_PAYMENT" ||
      Number(appData?.paymentAmount) > 0 ||
      Number(liveBillAmount) > 0);
  const isLifecyclePending = (application?.connectionLogs || []).some((l) => l?.status === "INITIATED");
  const canDisconnect =
    isOwner &&
    !isLifecyclePending &&
    ["APPROVED", "RECONNECTED", "ACTIVE", "PENDING_FOR_PAYMENT", "PAID"].includes(appStatus) &&
    connStatus === "ACTIVE";
  const canReconnect =
    isOwner &&
    !isLifecyclePending &&
    connStatus === "DISCONNECTED";
  const canEditApp = appStatus === "EDIT_APPLICATION";
  const hasActionBar = canEditApp || canMakePayment || canDisconnect || canReconnect;

  const getStatusClassName = (status) => {
    switch (status) {
      case "APPROVED":
      case "RECONNECTED":
      case "ACTIVE":
        return "gc-status-active";
      case "DISCONNECTED":
        return "gc-status-disconnected";
      case "PERMANENTLY_DISCONNECTED":
      case "REJECTED":
        return "gc-status-perm-disconnected";
      default:
        return "gc-status-default";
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
    if (!selectedAction) return;

    if (!selectedReason) {
      setShowToast({ key: "error", label: t("GC_PLEASE_SELECT_REASON") });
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

      setShowToast({ key: "success", label: t(`GC_ACTION_SUCCESS_${selectedAction}`) });
      setSelectedAction(null);
      setSelectedReason(null);
      setComments("");
      await refetchGCData();
      revalidateWorkflow?.();
    } catch (error) {
      console.error("Workflow action error:", error);
      setShowToast({
        key: "error",
        label: error?.response?.data?.Errors?.[0]?.message || t("GC_ACTION_FAILED"),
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
        <Header>{t("GC_APPLICATION_NOT_FOUND")}</Header>
      </div>
    );
  }

  // Address Details
  const address = appData?.propertyLocation || {};
  const propertyId = appData?.propertyId;
  const pincode = address?.pincode;
  const city = address?.city;
  const localityText = address?.locality ? t(address.locality) : "";
  const street = address?.streetName;
  const houseNo = address?.houseNo;
  const buildingName = address?.houseName;
  const addressLine1 = address?.addressline1;
  const addressLine2 = address?.addressline2;
  const landmark = address?.landmark;

  // Applicant/Contact Details
  const applicantInfo = appData?.applicantDetails?.[0] || {};
  const applicantName = applicantInfo?.name || applicantInfo?.applicantName || t("CS_NA");
  const applicantMobile = applicantInfo?.mobileNumber || t("CS_NA");
  const applicantEmail = applicantInfo?.emailId || t("CS_NA");

  // Specifications
  const oldGarbageId = appData?.oldGarbageNo || specs?.oldGarbageNo;
  const typeOfCollection = specs?.collectionType;
  const category = specs?.category;
  const subCategory = specs?.subCategory;
  const subCategoryType = specs?.subCategoryType;
  const no_of_units = specs?.no_of_units;
  const specialCategory = specs?.specialCategory;
  const isInheritance = specs?.isInheritance;

  // 1. Payment History: populated strictly from /gc-services/garbage/v1/_bill
  const paymentHistoryList = Array.isArray(rawBillLogs)
    ? rawBillLogs.map((p, idx) => ({
        id: p?.id || idx,
        billPeriod:
          p?.periodFrom && p?.periodTo
            ? `${formatDisplayDate(p.periodFrom)} to ${formatDisplayDate(p.periodTo)}`
            : t("CS_NA"),
        billNo: p?.billNo || t("CS_NA"),
        receiptNo: p?.receiptNo || t("CS_NA"),
        paymentDate: p?.paidDate || p?.billDate || p?.auditDetails?.createdTime,
        amount: p?.paidAmount ?? p?.billAmount ?? 0,
        paymentMode: p?.paymentMode || t("CS_NA"),
        status: p?.paymentStatus || t("CS_NA"),
        rawPayment: p,
      }))
    : [];

  // 2. Reconnection History: Disconnection (pause) date -> Reconnected date
  const connLogsForReconn = Array.isArray(rawReconnLogs) ? rawReconnLogs : [];
  const liveReconn = connLogsForReconn.filter((log) => log?.requestType === "RECONNECTION");
  const reconnectionHistoryList = liveReconn.map((r, idx) => {
    const priorDisconn = connLogsForReconn.find(
      (d) =>
        (d?.requestType === "DISCONNECTION" || d?.requestType === "PERMANENT_DISCONNECTION") &&
        d?.auditDetails?.createdTime &&
        r?.auditDetails?.createdTime &&
        d.auditDetails.createdTime <= r.auditDetails.createdTime
    );
    return {
      id: r?.id || idx,
      requestNo: r?.requestNo || t("CS_NA"),
      pauseDate: priorDisconn?.effectiveFrom || r?.effectiveTo || t("CS_NA"),
      reconnectedDate: r?.effectiveFrom || r?.auditDetails?.createdTime || t("CS_NA"),
      reason: r?.reason ? t(`GC_REASON_${r.reason}`) : t("CS_NA"),
      remarks: typeof r?.reasonDetails === "string" ? r.reasonDetails : t("CS_NA"),
      status: r?.status || t("CS_NA"),
    };
  });

  // 3. Disconnection History: Disconnection date
  const connLogsForDisconn = Array.isArray(rawDisconnLogs) ? rawDisconnLogs : [];
  const DISCONNECTED_WORKFLOW_STATUSES = ["DISCONNECTED", "PERMANENTLY_DISCONNECTED"];
  const liveDisconn = connLogsForDisconn.filter(
    (log) =>
      (log?.requestType === "DISCONNECTION" || log?.requestType === "PERMANENT_DISCONNECTION") &&
      DISCONNECTED_WORKFLOW_STATUSES.includes(log?.workflowStatus ?? log?.status)
  );

  const disconnectionHistoryList = liveDisconn.map((d, idx) => ({
    id: d?.id || idx,
    requestNo: d?.requestNo || t("CS_NA"),
    disconnectionType:
      d?.requestType === "PERMANENT_DISCONNECTION"
        ? t("GC_TYPE_PERMANENT")
        : t("GC_TYPE_TEMPORARY"),
    isPermanent: d?.requestType === "PERMANENT_DISCONNECTION",
    pauseDate: d?.effectiveFrom || d?.auditDetails?.createdTime || t("CS_NA"),
    reason: d?.reason ? t(`GC_REASON_${d.reason}`) : t("CS_NA"),
    remarks: typeof d?.reasonDetails === "string" ? d.reasonDetails : t("CS_NA"),
    status: d?.status || t("CS_NA"),
  }));

  const submittedDate = appData?.auditDetails?.createdTime
    ? formatDisplayDate(appData.auditDetails.createdTime)
    : null;

  return (
    <React.Fragment>
      <div className="gc-details-wrapper">
        {/* Header with Title and MultiLink download dropdown (matching Family Application Details) */}
        <div className="gc-header-with-options">
          <Header>
            {t("GC_APPLICATION_DETAILS")}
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

        <div className="gc-details-surface">
          {/* Hero Summary Card (4px Red Accent Border matching Family Application Details) */}
          <div className="app-details-header-card">
            <div className="app-details-header-top-bar">
              <div className="app-details-service-tag">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
                  <polyline points="14 2 14 8 20 8" />
                </svg>
                <span>{t("GC_MODULE_NAME")}</span>
              </div>

              <div className="app-details-header-quick-links">
                {propertyType && (
                  <span className={`gc-role-pill ${propertyType === "OWNER" ? "primary" : "success"}`}>
                    {propertyType}
                  </span>
                )}
                {connStatus && (
                  <span className={`gc-role-pill ${connStatus === "ACTIVE" ? "success" : "danger"}`}>
                    {t(`GC_STATUS_${connStatus}`)}
                  </span>
                )}
              </div>
            </div>

          <div className="app-details-header-main">
            <div className="app-details-header-left">
              <span className="app-details-header-label">{t("GC_APPLICATION_NUMBER_LABEL")}</span>
              <div className="app-details-header-app-no-wrap">
                <span className="app-details-header-app-no">{appNo}</span>
                <button
                  type="button"
                  className={`app-details-copy-btn ${copiedAppNo ? "copied" : ""}`}
                  onClick={() => handleCopyAppNo(appNo)}
                  title={t("COPY_TO_CLIPBOARD")}
                >
                  {copiedAppNo ? (
                    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5">
                      <polyline points="20 6 9 17 4 12" />
                    </svg>
                  ) : (
                    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                      <rect x="9" y="9" width="13" height="13" rx="2" ry="2" />
                      <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1" />
                    </svg>
                  )}
                  {copiedAppNo && <span className="app-details-copy-tooltip">{t("COPIED")}</span>}
                </button>
              </div>

              <div className="app-details-header-meta">
                {submittedDate && submittedDate !== t("CS_NA") && (
                  <span>
                    <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                      <rect x="3" y="4" width="18" height="18" rx="2" ry="2" />
                      <line x1="16" y1="2" x2="16" y2="6" />
                      <line x1="8" y1="2" x2="8" y2="6" />
                      <line x1="3" y1="10" x2="21" y2="10" />
                    </svg>
                    {t("SUBMITTED_ON")}: {submittedDate}
                  </span>
                )}
                {appData?.garbageNo && (
                  <span>
                    {t("GC_GARBAGE_NUMBER_LABEL")}: {appData.garbageNo}
                  </span>
                )}
                {activeConnLog?.requestNo && (
                  <span>
                    {t("GC_REQUEST_NO")}: {activeConnLog.requestNo}
                  </span>
                )}
                {floorNo && (
                  <span>
                    {t("GC_FLOOR_UNIT")}: {formatFloor(floorNo)}
                  </span>
                )}
                {dueDate && (
                  <span>
                    {t("GC_DUE_DATE")}: {dueDate}
                  </span>
                )}
                {paymentStatus && (
                  <span>
                    {t("GC_PAYMENT_STATUS")}: {t(`GC_PAYMENT_${paymentStatus}`)}
                  </span>
                )}
              </div>
            </div>

            <div className={`app-details-status-badge ${getStatusBadgeClass(appStatus)}`}>
              <span className="app-details-status-dot" />
              <span>{t(`GC_STATUS_${appStatus}`)}</span>
            </div>
          </div>
        </div>

        {/* Active Lifecycle Request Card (Disconnection / Reconnection / Permanent Disconnection) */}
        {activeConnLog?.status === "INITIATED" && activeConnLog?.requestNo && (
          <div className="app-details-section-card">
            <div className="app-details-section-header-wrap">
              <div className="app-details-section-title-wrap">
                <span className="app-details-section-accent-bar" />
                <CardSectionHeader className="app-details-section-title">
                  {t(`GC_REQUEST_TYPE_${activeConnLog.requestType}`) || activeConnLog.requestType}
                </CardSectionHeader>
              </div>
              <span className="gc-role-pill primary">{activeConnLog.requestNo}</span>
            </div>
            <div className="gc-details-kv-grid">
              {renderKVCell("GC_REQUEST_NO", activeConnLog.requestNo)}
              {renderKVCell("GC_REQUEST_TYPE", activeConnLog.requestType)}
              {renderKVCell("GC_REASON", activeConnLog.reason ? t(`GC_REASON_${activeConnLog.reason}`) : null)}
              {renderKVCell("GC_APPLICATION_STATUS_LABEL", activeConnLog.workflowStatus ? t(`GC_STATUS_${activeConnLog.workflowStatus}`) : t(`GC_STATUS_${appStatus}`))}
            </div>
          </div>
        )}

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
          <div className="gc-details-kv-grid">
            {renderKVCell("GC_APPLICANT_NAME", applicantName)}
            {renderKVCell("GC_MOBILE_NUMBER", applicantMobile)}
            {renderKVCell("GC_EMAIL_ID", applicantEmail)}
            {floorNo && renderKVCell("GC_FLOOR_UNIT", formatFloor(floorNo))}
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
          <div className="gc-details-kv-grid">
            {renderKVCell("GC_PROPERTY_ID", propertyId)}
            {renderKVCell("GC_HOUSE_NO", houseNo)}
            {renderKVCell("GC_BUILDING_NAME", buildingName)}
            {renderKVCell("GC_STREET_NAME", street)}
            {renderKVCell("GC_ADDRESS_LINE1", addressLine1)}
            {addressLine2 && renderKVCell("GC_ADDRESS_LINE2", addressLine2)}
            {renderKVCell("GC_LANDMARK", landmark)}
            {renderKVCell("GC_LOCALITY", localityText)}
            {renderKVCell("GC_CITY", city ? t(city) : null)}
            {renderKVCell("GC_PINCODE", pincode)}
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
          <div className="gc-details-kv-grid">
            {appData?.garbageNo && renderKVCell("GC_GARBAGE_NUMBER_LABEL", appData.garbageNo)}
            {oldGarbageId && renderKVCell("GC_OLD_GARBAGE_ID", oldGarbageId)}
            {renderKVCell("GC_TYPE_OF_COLLECTION", typeOfCollection ? t(typeOfCollection) : null)}
            {renderKVCell("GC_CATEGORY", category ? t(category) : null)}
            {renderKVCell("GC_SUB_CATEGORY", subCategory ? t(subCategory) : null)}
            {renderKVCell("GC_SUB_CATEGORY_TYPE", subCategoryType ? t(subCategoryType) : null)}
            {Array.isArray(multiUnits) && multiUnits.includes(typeOfCollection) && renderKVCell("GC_NO_OF_UNITS", no_of_units || "1")}
            {renderKVCell("GC_SPECIAL_CATEGORY", specialCategory ? t(specialCategory) : null)}
            {renderKVCell("GC_IS_INHERITANCE", isInheritance ? t("YES") : t("NO"))}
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
            <div className="gc-docs-grid">
              {docs.map((doc, index) => (
                <div key={`doc-${index}`} className="gc-doc-item">
                  <CardSectionHeader className="gc-doc-item-header">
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

        {/* Section 6: Owner Cross-View: Collapsible Tenant Connections */}
        {isOwner && childApps.length > 0 && (
          <React.Fragment>
            {childApps.map((child, cIdx) => {
              const childAppNo = child?.applicationNo || t("CS_NA");
              const childFloor = child?.floorNo ?? child?.garbageSpecification?.floorNo;
              const childName = child?.applicantDetails?.[0]?.name || child?.applicantDetails?.[0]?.applicantName || t("CS_NA");
              const childMobile = child?.applicantDetails?.[0]?.mobileNumber || t("CS_NA");
              const childStatus = child?.status || t("CS_NA");
              const childConnStatus = child?.connectionStatus || null;
              const isExpanded = !!expandedChildApps[cIdx];

              return (
                <div key={childAppNo || cIdx} className="app-details-section-card gc-collapsible-card">
                  <button
                    type="button"
                    className="gc-collapsible-header"
                    onClick={() => toggleChildApp(cIdx)}
                  >
                    <div className="gc-collapsible-header-left">
                      <span className="app-details-section-accent-bar" />
                      <CardSectionHeader className="app-details-section-title">
                        {`${t("GC_TENANT")} ${cIdx + 1} - ${childName}`}
                      </CardSectionHeader>
                      {childFloor !== undefined && childFloor !== null && childFloor !== "" && (
                        <span className="gc-role-pill">{formatFloor(childFloor)}</span>
                      )}
                      {childConnStatus && (
                        <span className={`gc-role-pill ${childConnStatus === "ACTIVE" ? "success" : "neutral"}`}>
                          {t(`GC_STATUS_${childConnStatus}`)}
                        </span>
                      )}
                    </div>
                    <div className="gc-collapsible-header-right">
                      <svg
                        className={`gc-collapsible-chevron ${isExpanded ? "expanded" : ""}`}
                        width="18"
                        height="18"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="2.5"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                      >
                        <polyline points="6 9 12 15 18 9" />
                      </svg>
                    </div>
                  </button>

                  {isExpanded && (
                    <div className="gc-collapsible-body">
                      <div className="gc-details-kv-grid">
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
                        {renderKVCell("GC_FLOOR_UNIT", formatFloor(childFloor))}
                        {renderKVCell("GC_MOBILE_NUMBER", childMobile)}
                        {renderKVCell("GC_APPLICATION_STATUS_LABEL", childStatus !== t("CS_NA") ? t(`GC_STATUS_${childStatus}`) : t("CS_NA"))}
                      </div>
                    </div>
                  )}
                </div>
              );
            })}
          </React.Fragment>
        )}

        {/* Tenant notice */}
        {!isOwner && (
          <div className="gc-tenant-notice-banner">
            {t("GC_TENANT_NOTICE_OWNER_AUTHORITY")}
          </div>
        )}

        {/* Section: Unified History Card */}
        <div className="app-details-section-card">
          <div className="app-details-section-header-wrap">
            <div className="app-details-section-title-wrap">
              <span className="app-details-section-accent-bar" />
              <CardSectionHeader className="app-details-section-title">
                {t("GC_HISTORY")}
              </CardSectionHeader>
            </div>
          </div>

          <div className="gc-history-cards-row">
            {/* 1. Payment History */}
            <div className="gc-history-card">
              <div>
                <span className="gc-history-card-title">
                  {t("GC_PAYMENT_HISTORY")}
                </span>
                <span className="gc-history-card-subtitle">
                  {t("GC_PAYMENT_HISTORY_DESC_SHORT")}
                </span>
              </div>
              <LinkButton
                className="gc-history-view-btn"
                label={t("GC_VIEW_BTN")}
                onClick={() => setActiveHistoryModal("PAYMENT")}
              />
            </div>

            {/* 2. Reconnection History */}
            <div className="gc-history-card">
              <div>
                <span className="gc-history-card-title">
                  {t("GC_RECONNECTION_HISTORY")}
                </span>
                <span className="gc-history-card-subtitle">
                  {t("GC_RECONNECTION_HISTORY_DESC_SHORT")}
                </span>
              </div>
              <LinkButton
                className="gc-history-view-btn"
                label={t("GC_VIEW_BTN")}
                onClick={() => setActiveHistoryModal("RECONNECTION")}
              />
            </div>

            {/* 3. Disconnection History */}
            <div className="gc-history-card">
              <div>
                <span className="gc-history-card-title">
                  {t("GC_DISCONNECTION_HISTORY")}
                </span>
                <span className="gc-history-card-subtitle">
                  {t("GC_DISCONNECTION_HISTORY_DESC_SHORT")}
                </span>
              </div>
              <LinkButton
                className="gc-history-view-btn"
                label={t("GC_VIEW_BTN")}
                onClick={() => setActiveHistoryModal("DISCONNECTION")}
              />
            </div>
          </div>
        </div>

        {/* Section 7: Workflow Timeline */}
        <div className="app-details-section-card">
          <div className="app-details-section-header-wrap">
            <div className="app-details-section-title-wrap">
              <span className="app-details-section-accent-bar" />
              <CardSectionHeader className="app-details-section-title">
                {t("CS_APPLICATION_DETAILS_APPLICATION_TIMELINE")}
              </CardSectionHeader>
            </div>
          </div>
          <GCWFApplicationTimeline application={appData} />
        </div>
        </div>

        {/* Action Bar for Payments, Edits, and Owner-Only Lifecycle actions */}
        {hasActionBar && (
          <ActionBar className="gc-action-bar">
            {/* Edit Button */}
            {canEditApp && (
              <SubmitBar
                label={t("GC_EDIT_APPLICATION")}
                onSubmit={() => navigate(`/upyog-ui/citizen/gc/edit/${appNo}`)}
              />
            )}

            {/* Make Payment Button */}
            {canMakePayment && (
              <SubmitBar
                label={t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")}
                onSubmit={handleMakePayment}
              />
            )}

            {/* Owner-Only Lifecycle Actions as per HLD Section 5.1 & 5.2 (only when active & no lifecycle workflow in progress) */}
            {canDisconnect && (
              <>
                <button
                  type="button"
                  className="btn-secondary gc-lifecycle-btn disconnect"
                  onClick={() => {
                    setSelectedAction("DISCONNECT");
                    setSelectedReason(disconnectReasons[0]);
                  }}
                >
                  {t("GC_ACTION_DISCONNECT")}
                </button>

                <button
                  type="button"
                  className="btn-danger gc-lifecycle-btn perm-disconnect"
                  onClick={() => {
                    setSelectedAction("PERMANENT_DISCONNECT");
                    setSelectedReason(permDisconnectReasons[0]);
                  }}
                >
                  {t("GC_ACTION_PERMANENT_DISCONNECT")}
                </button>
              </>
            )}

            {canReconnect && (
              <>
                <button
                  type="button"
                  className="btn-primary gc-lifecycle-btn reconnect"
                  onClick={() => {
                    setSelectedAction("RECONNECT");
                    setSelectedReason(reconnectReasons[0]);
                  }}
                >
                  {t("GC_ACTION_RECONNECT")}
                </button>

                <button
                  type="button"
                  className="btn-danger gc-lifecycle-btn perm-disconnect"
                  onClick={() => {
                    setSelectedAction("PERMANENT_DISCONNECT");
                    setSelectedReason(permDisconnectReasons[0]);
                  }}
                >
                  {t("GC_ACTION_PERMANENT_DISCONNECT")}
                </button>
              </>
            )}
          </ActionBar>
        )}

        {/* Modal for Lifecycle Transitions (Disconnect, Reconnect, Permanent Disconnect) */}
        {selectedAction && (
          <Modal
            headerBarMain={
              <h1 className="heading-m">
                {selectedAction === "DISCONNECT"
                  ? t("GC_MODAL_TITLE_DISCONNECT")
                  : selectedAction === "RECONNECT"
                    ? t("GC_MODAL_TITLE_RECONNECT")
                    : t("GC_MODAL_TITLE_PERM_DISCONNECT")}
              </h1>
            }
            headerBarEnd={<CloseBtn onClick={() => setSelectedAction(null)} />}
            actionCancelLabel={t("CS_COMMON_CANCEL")}
            actionCancelOnSubmit={() => setSelectedAction(null)}
            actionSaveLabel={t("CS_COMMON_CONFIRM_SUBMIT")}
            actionSaveOnSubmit={submitLifecycleAction}
          >
            <Card className="gc-lifecycle-modal-card">
              {selectedAction === "PERMANENT_DISCONNECT" && (
                <div className="gc-lifecycle-banner danger">
                  ⚠️ {t("GC_PERMANENT_DISCONNECT_WARNING")}
                </div>
              )}

              {selectedAction === "DISCONNECT" && (
                <div className="gc-lifecycle-banner warning">
                  ℹ️ {t("GC_DISCONNECT_INFO")}
                </div>
              )}

              {selectedAction === "RECONNECT" && (
                <div className="gc-lifecycle-banner success">
                  ℹ️ {t("GC_RECONNECT_INFO")}
                </div>
              )}

              <CardText className="gc-modal-field-label">
                {t("GC_SELECT_REASON")} <span className="gc-required-asterisk">*</span>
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
                placeholder={t("GC_CHOOSE_REASON")}
                t={t}
              />

              <div className="gc-modal-field-group">
                <CardText className="gc-modal-field-label">
                  {t("GC_REASON_DETAILS_REMARKS")}
                </CardText>
                <TextArea
                  value={comments}
                  onChange={(e) => setComments(e.target.value)}
                  placeholder={t("GC_ENTER_REMARKS_PLACEHOLDER")}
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
                  ? t("GC_PAYMENT_HISTORY_MODAL")
                  : activeHistoryModal === "RECONNECTION"
                    ? t("GC_RECONNECTION_HISTORY_MODAL")
                    : t("GC_DISCONNECTION_HISTORY_MODAL")}
              </h1>
            }
            headerBarEnd={<CloseBtn onClick={() => setActiveHistoryModal(null)} />}
            actionCancelLabel={t("CS_COMMON_CLOSE")}
            actionCancelOnSubmit={() => setActiveHistoryModal(null)}
            hideSubmit={true}
            popupStyles={{ width: "1050px", maxWidth: "96vw", maxHeight: "88vh" }}
          >
            <div className="gc-history-modal-body">
              {/* 1. Payment History Table: matching PT layout in modal */}
              {activeHistoryModal === "PAYMENT" && (
                <div>
                  <div className="gc-history-modal-desc">
                    {t("GC_PAYMENTS_TILL_DATE_DESC")}
                  </div>
                  {isPaymentLoading ? (
                    <Loader />
                  ) : paymentHistoryList.length === 0 ? (
                    <div className="gc-history-modal-empty">
                      {t("GC_NO_PAYMENTS_HISTORY")}
                    </div>
                  ) : (
                    <div className="gc-history-table-scroll">
                      <table className="app-details-modern-table gc-history-table min-w-900">
                        <thead>
                          <tr>
                            <th>{t("PT_HISTORY_BILL_PERIOD")}</th>
                            <th>{t("PT_HISTORY_BILL_NO")}</th>
                            <th>{t("PT_HISTORY_RECEIPT_NO")}</th>
                            <th>{t("PT_HISTORY_PAYMENT_DATE")}</th>
                            <th>{t("PT_HISTORY_AMOUNT_PAID")}</th>
                            <th>{t("PT_HISTORY_PAYMENT_STATUS")}</th>
                            <th>{t("PT_DUPLICATE_TAX_BILLS")}</th>
                          </tr>
                        </thead>
                        <tbody>
                          {paymentHistoryList.map((item, idx) => (
                            <tr key={item.id || idx}>
                              <td>{item.billPeriod}</td>
                              <td className="gc-td-semibold">{item.billNo}</td>
                              <td className="gc-td-semibold">{item.receiptNo}</td>
                              <td>{formatDisplayDate(item.paymentDate)}</td>
                              <td className="gc-td-bold">₹ {item.amount !== undefined ? item.amount : 0}</td>
                              <td>
                                <span
                                  className={`gc-history-status-pill ${item.status === "SUCCESS" || item.status === "PAID" || item.status === "CS_PAID"
                                    ? "paid"
                                    : "pending"
                                    }`}
                                >
                                  {t(`CS_${item.status}`) || item.status}
                                </span>
                              </td>
                              <td>
                                <LinkButton
                                  className="gc-receipt-download-btn"
                                  label={
                                    <React.Fragment>
                                      <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
                                        <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                                        <polyline points="7 10 12 15 17 10" />
                                        <line x1="12" y1="15" x2="12" y2="3" />
                                      </svg>
                                      {t("PT_DOWNLOAD_RECEIPT")}
                                    </React.Fragment>
                                  }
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
                                />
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
                  <div className="gc-history-modal-desc">
                    {t("GC_RECONNECTION_HISTORY_DESC")}
                  </div>
                  {isReconnLoading ? (
                    <Loader />
                  ) : reconnectionHistoryList.length === 0 ? (
                    <div className="gc-history-modal-empty">
                      {t("GC_NO_RECONNECTION_HISTORY")}
                    </div>
                  ) : (
                    <table className="app-details-modern-table gc-history-table">
                      <thead>
                        <tr>
                          <th>{t("GC_REQUEST_NO")}</th>
                          <th>{t("GC_DISCONNECTION_DATE")}</th>
                          <th>{t("GC_RECONNECTED_DATE")}</th>
                          <th>{t("GC_REASON")}</th>
                          <th>{t("GC_REMARKS")}</th>
                          <th>{t("GC_STATUS")}</th>
                        </tr>
                      </thead>
                      <tbody>
                        {reconnectionHistoryList.map((item, idx) => (
                          <tr key={item.id || idx}>
                            <td className="gc-td-semibold">{item.requestNo}</td>
                            <td className="gc-status-disconnected">{formatDisplayDate(item.pauseDate)}</td>
                            <td className="gc-status-active">
                              {formatDisplayDate(item.reconnectedDate)}
                            </td>
                            <td>{item.reason}</td>
                            <td>{item.remarks}</td>
                            <td>
                              <span
                                className={`gc-history-status-pill ${item.status === "APPROVED" ? "approved" : "default"
                                  }`}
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
                  <div className="gc-history-modal-desc">
                    {t("GC_DISCONNECTION_HISTORY_DESC")}
                  </div>
                  {isDisconnLoading ? (
                    <Loader />
                  ) : disconnectionHistoryList.length === 0 ? (
                    <div className="gc-history-modal-empty">
                      {t("GC_NO_DISCONNECTION_HISTORY")}
                    </div>
                  ) : (
                    <table className="app-details-modern-table gc-history-table">
                      <thead>
                        <tr>
                          <th>{t("GC_REQUEST_NO")}</th>
                          <th>{t("GC_DISCONNECTION_TYPE")}</th>
                          <th>{t("GC_DISCONNECTION_DATE")}</th>
                          <th>{t("GC_REASON")}</th>
                          <th>{t("GC_REMARKS")}</th>
                          <th>{t("GC_STATUS")}</th>
                        </tr>
                      </thead>
                      <tbody>
                        {disconnectionHistoryList.map((item, idx) => (
                          <tr key={item.id || idx}>
                            <td className="gc-td-semibold">{item.requestNo}</td>
                            <td>
                              <span className={item?.isPermanent ? "gc-status-perm-disconnected" : "gc-status-disconnected"}>
                                {item.disconnectionType}
                              </span>
                            </td>
                            <td className="gc-status-disconnected">
                              {formatDisplayDate(item.pauseDate)}
                            </td>
                            <td>{item.reason}</td>
                            <td>{item.remarks}</td>
                            <td>
                              <span
                                className={`gc-history-status-pill ${item.status === "APPROVED" ? "approved" : "default"
                                  }`}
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
