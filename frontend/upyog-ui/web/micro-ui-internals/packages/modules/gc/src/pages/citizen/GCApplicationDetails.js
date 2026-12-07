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
      PendingLifecycleStatuses = [],
    } = {},
  } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Garbage",
    [
      { name: "DisconnectionReason" },
      { name: "ReconnectionReason" },
      { name: "PermanentDisconnectionReason" },
      { name: "PendingLifecycleStatuses" },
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
          const res = await Digit.CustomService.getResponse({
            url: "/gc-services/garbage/v1/_bill",
            params: { applicationNo, tenantId },
            data: {},
          });
          if (!cancelled) {
            setRawBillLogs(Array.isArray(res) ? res : res?.bills || res?.billList || res?.paymentHistory || res?.billDetails || []);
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
  const connStatus = appData?.connectionStatus || "ACTIVE";
  // Block concurrent lifecycle requests while a workflow transition is in flight.
  const pendingLifecycleStatuses = useMemo(
    () => (PendingLifecycleStatuses || []).filter((s) => s.active !== false).map((s) => s.code),
    [PendingLifecycleStatuses]
  );
  const isLifecycleWorkflowPending = pendingLifecycleStatuses.includes(appStatus);
  const isLifecycleActionDisabled = isLifecycleWorkflowPending;
  const pendingWorkflowTooltip = isLifecycleWorkflowPending ? t("GC_LIFECYCLE_REQUEST_PENDING") : "";

  const dueDate = appData?.dueDate || null;
  const paymentStatus = appData?.paymentStatus || null;

  // Determine Owner vs Tenant Persona
  const specs = appData?.garbageSpecification || {};
  const propertyType = specs?.propertyType || "OWNER";
  const isOwner = propertyType === "OWNER" || user?.uuid === appData?.ownerUuid;
  const floorNo = specs?.floorNo || null;
  const childApps = appData?.childGarbageApplications || [];

  const getStatusClassName = (status) => {
    switch (status) {
      case "APPROVED":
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
      refetchGCData();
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
          d?.auditDetails?.createdTime &&
          r?.auditDetails?.createdTime &&
          d.auditDetails.createdTime <= r.auditDetails.createdTime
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
          ? t("GC_TYPE_PERMANENT")
          : t("GC_TYPE_TEMPORARY"),
      isPermanent: d?.requestType === "PERMANENT_DISCONNECTION",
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
        <div className="cardHeaderWithOptions gc-header-with-options">
          <Header styles={{ marginLeft: "0px", paddingTop: "10px", fontSize: "32px" }}>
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

        {/* Section 1: Application Summary */}
        <div className="app-details-section-card">
          <div className="app-details-section-header-wrap">
            <div className="app-details-section-title-wrap">
              <span className="app-details-section-accent-bar" />
              <CardSectionHeader className="app-details-section-title">
                {t("GC_APPLICATION_SUMMARY")}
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
              <p className={`app-details-kv-value ${getStatusClassName(appStatus)}`}>
                {t(`GC_STATUS_${appStatus}`) || appStatus}
              </p>
            </div>
            <div className="app-details-kv-cell">
              <p className="app-details-kv-label">{t("GC_PROPERTY_TYPE")}</p>
              <p className="app-details-kv-value">
                <span className={`gc-badge ${propertyType === "OWNER" ? "primary" : "success"}`}>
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
                <p className="app-details-kv-label">{t("GC_PAYMENT_STATUS")}</p>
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

        {/* Section 6: Owner Cross-View: Tenant Floor Connections */}
        {isOwner && childApps.length > 0 && (
          <div className="app-details-section-card">
            <div className="app-details-section-header-wrap">
              <div className="app-details-section-title-wrap">
                <span className="app-details-section-accent-bar" />
                <CardSectionHeader className="app-details-section-title">
                  {t("GC_TENANT_APPLICATIONS")}
                </CardSectionHeader>
              </div>
            </div>
            <div className="gc-child-apps-list">
              {childApps.map((child, cIdx) => {
                const childAppNo = child?.applicationNo || child?.garbageNo || `Tenant ${cIdx + 1}`;
                const childFloor = child?.garbageSpecification?.floorNo || child?.floorNo || `${cIdx + 1}`;
                const childName = child?.applicantDetails?.[0]?.name || child?.tenantDetails?.name || t("CS_NA");
                const childMobile = child?.applicantDetails?.[0]?.mobileNumber || child?.tenantDetails?.mobileNumber || t("CS_NA");
                const childStatus = child?.status || "APPLICATION_CREATED";
                const childConnStatus = child?.connectionStatus || childStatus;
                const childBadgeClass =
                  childConnStatus === "ACTIVE" || childStatus === "APPROVED"
                    ? "success"
                    : childConnStatus === "DISCONNECTED"
                      ? "danger"
                      : "primary";
                return (
                  <Card key={childAppNo} className="gc-child-app-card">
                    <div className="gc-child-app-header">
                      <span className="gc-child-app-title">
                        {formatFloor(childFloor)}: {childName}
                      </span>
                      <span className={`gc-badge ${childBadgeClass}`}>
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

        {/* Action Bar for Payments, Edits, and Owner-Only Lifecycle actions */}
        <ActionBar className="gc-action-bar">
          {/* Edit Button */}
          {appStatus === "EDIT_APPLICATION" && (
            <SubmitBar
              label={t("GC_EDIT_APPLICATION")}
              onSubmit={() => navigate(`/upyog-ui/citizen/gc/edit/${appNo}`)}
            />
          )}

          {/* Make Payment Button */}
          {(appStatus === "PENDING_FOR_PAYMENT" || paymentStatus === "PENDING") && (
            <SubmitBar
              label={t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")}
              onSubmit={handleMakePayment}
            />
          )}

          {/* Owner-Only Lifecycle Actions as per HLD Section 5.1 & 5.2 */}
          {isOwner && connStatus === "ACTIVE" && (
            <>
              <button
                type="button"
                className="btn-secondary gc-lifecycle-btn disconnect"
                disabled={isLifecycleActionDisabled}
                title={pendingWorkflowTooltip}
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
                disabled={isLifecycleActionDisabled}
                title={pendingWorkflowTooltip}
                onClick={() => {
                  setSelectedAction("PERMANENT_DISCONNECT");
                  setSelectedReason(permDisconnectReasons[0]);
                }}
              >
                {t("GC_ACTION_PERMANENT_DISCONNECT")}
              </button>
            </>
          )}

          {isOwner && connStatus === "DISCONNECTED" && (
            <>
              <button
                type="button"
                className="btn-primary gc-lifecycle-btn reconnect"
                disabled={isLifecycleActionDisabled}
                title={pendingWorkflowTooltip}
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
                disabled={isLifecycleActionDisabled}
                title={pendingWorkflowTooltip}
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
                                  className={`gc-history-status-pill ${
                                    item.status === "SUCCESS" || item.status === "PAID" || item.status === "CS_PAID"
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
                                className={`gc-history-status-pill ${
                                  item.status === "APPROVED" ? "approved" : "default"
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
                                className={`gc-history-status-pill ${
                                  item.status === "APPROVED" ? "approved" : "default"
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
