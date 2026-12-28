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
import ApplicationDetailsTemplate from "../../../../templates/ApplicationDetails";
import PropertyDocuments from "../../../../templates/ApplicationDetails/components/PropertyDocuments";
import {
  downloadGCReceipt,
  downloadGCAcknowledgement,
  isApprovedApplicationStatus,
  formatDisplayDate,
  formatFloor,
  formatDobDisplay,
  getWorkflowBusinessId,
} from "../../utils";
import GCFeeEstimate from "../../pageComponents/GCFeeEstimate";

/** Lists tenant applications under the owner application. */
const GCTenantsSection = ({ childApps, isEmployee }) => {
  const { t } = useTranslation();
  const [expandedChildApps, setExpandedChildApps] = useState({ 0: true });

  const toggleChildApp = (idx) => {
    setExpandedChildApps((prev) => ({ ...prev, [idx]: !prev[idx] }));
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

  return (
    <div style={{ marginTop: "12px" }}>
      {childApps.map((child, cIdx) => {
        const childAppNo = child?.applicationNo || t("CS_NA");
        const childFloor = child?.floorNo;
        const childApplicant = child?.ownerDetails?.[0] || {};
        const childName = childApplicant?.applicantName || child?.name || t("CS_NA");
        const childMobile = childApplicant?.mobileNumber || child?.mobileNumber || t("CS_NA");
        const childEmail = childApplicant?.emailId || child?.emailId || null;
        const childGender = childApplicant?.gender || "";
        const childDob = formatDobDisplay(childApplicant?.dateOfBirth);
        const childGuardian = childApplicant?.guardianName || "";
        const childRelationship = childApplicant?.relationShipType || "";
        const childLocation = child?.propertyLocation || {};
        const childAddress =
          childApplicant?.permanentAddress ||
          [childLocation.houseNo, childLocation.streetName, childLocation.locality, childLocation.city, childLocation.pincode]
            .filter(Boolean)
            .join(", ");
        const childStatus = child?.status || t("CS_NA");
        const childConnStatus = child?.connectionStatus || null;
        const childSpec = child?.garbageSpecification || {};
        const childDocs = Array.isArray(child?.documents) ? child.documents : [];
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
                  <span className="gc-role-pill">{formatFloor(childFloor, t)}</span>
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
                        <a
                          href={`${
                            isEmployee ? "/upyog-ui/employee" : "/upyog-ui/citizen"
                          }/gc/application-details/${encodeURIComponent(childAppNo)}`}
                        >
                          {childAppNo}
                        </a>
                      </span>
                    </p>
                  </div>
                  {child?.garbageNo && renderKVCell("GC_GARBAGE_NUMBER_LABEL", child.garbageNo)}
                  {renderKVCell("GC_FLOOR_UNIT", formatFloor(childFloor, t))}
                  {renderKVCell("GC_MOBILE_NUMBER", childMobile)}
                  {childEmail && renderKVCell("GC_EMAIL_ID", childEmail)}
                  {renderKVCell("GC_DOB", childDob)}
                  {renderKVCell("GC_GENDER", childGender ? t(`COMMON_GENDER_${childGender}`) : "")}
                  {renderKVCell("GC_GUARDIAN_NAME", childGuardian)}
                  {renderKVCell("GC_RELATIONSHIP", childRelationship ? t(`GC_RELATION_${childRelationship}`) : "")}
                  {renderKVCell("GC_ADDRESS", childAddress)}
                  {renderKVCell(
                    "GC_APPLICATION_STATUS_LABEL",
                    childStatus !== t("CS_NA") ? t(`GC_STATUS_${childStatus}`) : t("CS_NA")
                  )}
                  {childSpec?.collectionType && renderKVCell("GC_TYPE_OF_COLLECTION", t(childSpec.collectionType))}
                  {childSpec?.category && renderKVCell("GC_CATEGORY", t(childSpec.category))}
                  {childSpec?.subCategory && renderKVCell("GC_SUB_CATEGORY", t(childSpec.subCategory))}
                  {childSpec?.subCategoryType && renderKVCell("GC_SUB_CATEGORY_TYPE", t(childSpec.subCategoryType))}
                </div>
                {childDocs.length > 0 && (
                  <div className="gc-collapsible-subsection">
                    <CardSectionHeader className="gc-collapsible-subsection-title">
                      {`${t("GC_TENANT_DOCS")} (${childDocs.length})`}
                    </CardSectionHeader>
                    <PropertyDocuments
                      documents={[
                        {
                          values: childDocs.map((doc) => ({
                            title: doc?.documentType,
                            documentType: doc?.documentType,
                            documentUid: doc?.documentUid,
                            fileStoreId: doc?.fileStoreId,
                            status: doc?.status,
                          })),
                        },
                      ]}
                    />
                  </div>
                )}
              </div>
            )}
          </div>
        );
      })}
    </div>
  );
};

/** Icon for a payment, reconnection, or disconnection history card. */
const HistoryIcon = ({ type }) => {
  if (type === "PAYMENT") {
    return (
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
        <rect x="3" y="6" width="18" height="13" rx="2" />
        <path d="M3 10h18" />
        <path d="M7 15h4" />
      </svg>
    );
  }
  if (type === "RECONNECTION") {
    return (
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
        <path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71" />
        <path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71" />
      </svg>
    );
  }
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
      <path d="M18 6L6 18" />
      <path d="M6 6l12 12" />
    </svg>
  );
};

/** Payment and connection history cards on the application page. */
const GCHistorySection = ({ onOpenModal }) => {
  const { t } = useTranslation();
  const viewLabel = t("GC_VIEW_DETAILS");
  const cards = [
    {
      type: "PAYMENT",
      title: t("GC_PAYMENT_HISTORY"),
      subtitle: t("GC_PAYMENT_HISTORY_DESC_SHORT"),
    },
    {
      type: "RECONNECTION",
      title: t("GC_RECONNECTION_HISTORY"),
      subtitle: t("GC_RECONNECTION_HISTORY_DESC_SHORT"),
    },
    {
      type: "DISCONNECTION",
      title: t("GC_DISCONNECTION_HISTORY"),
      subtitle: t("GC_DISCONNECTION_HISTORY_DESC_SHORT"),
    },
  ];

  return (
    <div className="gc-history-section">
      <div className="app-details-section-header-wrap">
        <div className="app-details-section-title-wrap">
          <span className="app-details-section-accent-bar" />
          <CardSectionHeader className="app-details-section-title">
            {t("GC_HISTORY")}
          </CardSectionHeader>
        </div>
      </div>
      <div className="gc-history-cards-row">
        {cards.map((card) => (
          <button
            key={card.type}
            type="button"
            className={`gc-history-card gc-history-card-${card.type.toLowerCase()}`}
            onClick={() => onOpenModal(card.type)}
          >
            <span className="gc-history-card-icon">
              <HistoryIcon type={card.type} />
            </span>
            <span className="gc-history-card-copy">
              <span className="gc-history-card-title">{card.title}</span>
              <span className="gc-history-card-subtitle">{card.subtitle}</span>
            </span>
            <span className="gc-history-card-action">
              {viewLabel}
              <span aria-hidden="true">→</span>
            </span>
          </button>
        ))}
      </div>
    </div>
  );
};

/**
 * GCApplicationDetails Component (Unified Citizen & Employee)
 *
 * Uses the shared `ApplicationDetailsTemplate` for both Citizen and Employee views,
 * appending GC-specific Tenant connection cards and History modals via `belowComponent`,
 * while switching ActionBars cleanly between Citizen lifecycle actions and Employee workflow actions.
 */
const GCApplicationDetails = ({ isEmployee = false }) => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const params = useParams();

  const reconstructedAppNo = params?.["*"]
    ? `${params?.applicationNo}/${params["*"]}`
    : params?.applicationNo || "";
  let applicationNo = "";
  try {
    applicationNo = reconstructedAppNo ? decodeURIComponent(reconstructedAppNo) : "";
  } catch (e) {
    applicationNo = reconstructedAppNo || "";
  }

  const tenantId = isEmployee
    ? Digit.ULBService.getCurrentTenantId()
    : Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const stateId = Digit.ULBService.getStateId();
  const user = Digit.UserService.getUser()?.info || {};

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
      enabled: !isEmployee,
      select: (data) => data?.Garbage || {},
    }
  );

  const [showOptions, setShowOptions] = useState(false);
  const [selectedAction, setSelectedAction] = useState(null);
  const [selectedReason, setSelectedReason] = useState(null);
  const [comments, setComments] = useState("");
  const [citizenToast, setCitizenToast] = useState(null);
  const [empToast, setEmpToast] = useState(null);
  const [activeHistoryModal, setActiveHistoryModal] = useState(null);
  const [showFeeEstimate, setShowFeeEstimate] = useState(false);
  const [estimateBillNo, setEstimateBillNo] = useState(null);

  const closeFeeEstimate = () => {
    setShowFeeEstimate(false);
    setEstimateBillNo(null);
  };

  const closeHistoryModal = () => {
    setActiveHistoryModal(null);
    closeFeeEstimate();
  };

  const closeEmpToast = () => setEmpToast(null);

  useEffect(() => {
    if (citizenToast) {
      const timer = setTimeout(() => setCitizenToast(null), 3000);
      return () => clearTimeout(timer);
    }
  }, [citizenToast]);

  const { isLoading, data: applicationDetails, refetch } = Digit.Hooks.gc.useGCApplicationDetail(
    t,
    tenantId,
    applicationNo,
    { enabled: !!applicationNo, cacheTime: 0, staleTime: 0 }
  );

  const application = applicationDetails?.applicationData?.applicationData || null;
  const businessService = application?.businessService;
  const workflowBusinessId = getWorkflowBusinessId(application, applicationNo);

  const { data: storeData } = Digit.Hooks.useStore.getInitData();
  const { tenants } = storeData || {};

  const { data: reciept_data, isLoading: recieptDataLoading } = Digit.Hooks.useRecieptSearch(
    { tenantId, businessService: "garbage-service", consumerCodes: applicationNo, ...(isEmployee ? { isEmployee: true } : {}) },
    { enabled: !!applicationNo }
  );

  const workflowDetails = Digit.Hooks.useWorkflowDetails({
    tenantId: application?.tenantId || tenantId,
    id: workflowBusinessId,
    moduleCode: businessService,
    config: { enabled: !!application, staleTime: 0, cacheTime: 0 },
  });

  const { mutate, mutateAsync } = Digit.Hooks.gc.useGCApplicationAction(tenantId);

  const [rawBillLogs, setRawBillLogs] = useState([]);
  const [isPaymentLoading, setIsPaymentLoading] = useState(false);
  const [rawReconnLogs, setRawReconnLogs] = useState([]);
  const [isReconnLoading, setIsReconnLoading] = useState(false);
  const [rawDisconnLogs, setRawDisconnLogs] = useState([]);
  const [isDisconnLoading, setIsDisconnLoading] = useState(false);

  useEffect(() => {
    if (!applicationNo || !activeHistoryModal) return;

    let cancelled = false;
    const fetchHistory = async () => {
      if (activeHistoryModal === "PAYMENT") {
        setIsPaymentLoading(true);
        try {
          const res = await Digit.GCServices.bill({}, tenantId, { applicationNo });
          if (!cancelled) setRawBillLogs(Array.isArray(res) ? res : []);
        } catch (e) {
          if (!cancelled) setRawBillLogs([]);
        } finally {
          if (!cancelled) setIsPaymentLoading(false);
        }
      } else if (activeHistoryModal === "RECONNECTION") {
        setIsReconnLoading(true);
        try {
          const res = await Digit.GCServices.connectionHistory({}, tenantId, { applicationNo });
          if (!cancelled) setRawReconnLogs(Array.isArray(res) ? res : res?.connectionLogs || []);
        } catch (e) {
          if (!cancelled) setRawReconnLogs([]);
        } finally {
          if (!cancelled) setIsReconnLoading(false);
        }
      } else if (activeHistoryModal === "DISCONNECTION") {
        setIsDisconnLoading(true);
        try {
          const res = await Digit.GCServices.connectionHistory({}, tenantId, { applicationNo });
          if (!cancelled) setRawDisconnLogs(Array.isArray(res) ? res : res?.connectionLogs || []);
        } catch (e) {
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

  /** Closes the history modal. */
  const CloseBtn = (props) => (
    <div onClick={props.onClick} className="gc-cursor-pointer">
      <CloseSvg />
    </div>
  );

  const appData = application || {};
  const appNo = appData?.applicationNo || t("CS_NA");
  const appStatus = appData?.status || t("CS_NA");
  const connStatus = appData?.connectionStatus || null;
  const specs = appData?.garbageSpecification || {};
  const propertyType = specs?.propertyType || null;
  const ownerMobileOnApp = appData?.ownerDetails?.[0]?.mobileNumber;
  const coOwners = Array.isArray(appData?.additionalDetail?.coOwners) ? appData.additionalDetail.coOwners : [];
  const isCoOwnerMatch =
    propertyType === "OWNER" &&
    coOwners.some(
      (co) =>
        (user?.uuid && co?.uuid && co.uuid === user.uuid) ||
        (user?.mobileNumber && co?.mobileNumber && String(co.mobileNumber) === String(user.mobileNumber))
    );
  const isOwner = Boolean(
    (user?.uuid && appData?.ownerUuid && user.uuid === appData.ownerUuid) ||
      (propertyType === "OWNER" &&
        user?.mobileNumber &&
        ownerMobileOnApp &&
        String(user.mobileNumber) === String(ownerMobileOnApp)) ||
      isCoOwnerMatch
  );
  const childApps = appData?.childGarbageApplications || [];
  const isApplicationApproved = isApprovedApplicationStatus(appStatus);

  const { data: liveBillData } = Digit.Hooks.useFetchPayment(
    {
      tenantId: appData?.tenantId || tenantId,
      consumerCode: appNo,
      businessService: "garbage-service",
    },
    { enabled: Boolean(appNo && appNo !== t("CS_NA") && isApplicationApproved) }
  );
  const liveBillAmount = Number(liveBillData?.Bill?.[0]?.totalAmount || 0);
  const canMakePayment = Boolean(isApplicationApproved && liveBillAmount > 0);

  const isLifecyclePending = (application?.connectionLogs || []).some((l) => l?.status === "INITIATED");
  const canDisconnect =
    !isEmployee &&
    isOwner &&
    !isLifecyclePending &&
    isApplicationApproved &&
    connStatus === "ACTIVE";
  const canReconnect = !isEmployee && isOwner && !isLifecyclePending && connStatus === "DISCONNECTED";
  const canEditApp = !isEmployee && appStatus === "EDIT_APPLICATION";
  const hasCitizenActionBar = !isEmployee && (canEditApp || canMakePayment || canDisconnect || canReconnect);

  const collectPaymentUrl = `/upyog-ui/employee/payment/collect/garbage-service/${encodeURIComponent(appNo)}`;
  const hasActiveWorkflowActions = useMemo(() => {
    if (!isEmployee) return false;
    const roles = Digit.UserService.getUser()?.info?.roles?.map((r) => r.code) || [];
    const rawActions = workflowDetails?.data?.actionState?.nextActions || workflowDetails?.data?.nextActions || [];
    return rawActions.some((act) => !act.roles || roles.some((role) => act.roles.includes(role)));
  }, [isEmployee, workflowDetails?.data]);

  const effectiveWorkflowDetails = useMemo(() => {
    if (!isEmployee || !canMakePayment || !hasActiveWorkflowActions || !workflowDetails?.data) {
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
  }, [isEmployee, canMakePayment, collectPaymentUrl, hasActiveWorkflowActions, workflowDetails]);

  const disconnectReasons = useMemo(
    () =>
      (DisconnectionReason || []).map((d) => ({
        code: d.code,
        i18nKey: `GC_REASON_${d.code}`,
        name: t(`GC_REASON_${d.code}`),
      })),
    [DisconnectionReason, t]
  );

  const reconnectReasons = useMemo(
    () =>
      (ReconnectionReason || []).map((d) => ({
        code: d.code,
        i18nKey: `GC_REASON_${d.code}`,
        name: t(`GC_REASON_${d.code}`),
      })),
    [ReconnectionReason, t]
  );

  const permDisconnectReasons = useMemo(
    () =>
      (PermanentDisconnectionReason || []).map((d) => ({
        code: d.code,
        i18nKey: `GC_REASON_${d.code}`,
        name: t(`GC_REASON_${d.code}`),
      })),
    [PermanentDisconnectionReason, t]
  );

  const handleLifecycleActionClick = (action, defaultReason) => {
    if ((action === "DISCONNECT" || action === "PERMANENT_DISCONNECT") && liveBillAmount > 0) {
      setCitizenToast({
        key: "error",
        label: t("GC_CLEAR_PREVIOUS_DUES_BEFORE_DISCONNECT"),
      });
      return;
    }
    setSelectedAction(action);
    setSelectedReason(defaultReason);
  };

  const submitLifecycleAction = async () => {
    if (!selectedAction) return;
    if ((selectedAction === "DISCONNECT" || selectedAction === "PERMANENT_DISCONNECT") && liveBillAmount > 0) {
      setCitizenToast({
        key: "error",
        label: t("GC_CLEAR_PREVIOUS_DUES_BEFORE_DISCONNECT"),
      });
      return;
    }
    if (!selectedReason) {
      setCitizenToast({ key: "error", label: t("GC_PLEASE_SELECT_REASON") });
      return;
    }

    try {
      const payload = {
        garbageApplications: [
          {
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
          },
        ],
      };

      await mutateAsync(payload);

      setCitizenToast({ key: "success", label: t(`GC_ACTION_SUCCESS_${selectedAction}`) });
      setSelectedAction(null);
      setSelectedReason(null);
      setComments("");
      await refetch();
      workflowDetails?.revalidate?.();
    } catch (error) {
      console.error("Workflow action error:", error);
      setCitizenToast({
        key: "error",
        label: error?.response?.data?.Errors?.[0]?.message || t("GC_ACTION_FAILED"),
      });
    }
  };

  const downloadOptions = [
    {
      label: t("GC_DOWNLOAD_ACKNOWLEDGEMENT"),
      onClick: () => downloadGCAcknowledgement(appData, tenants, t),
    },
  ];
  if (reciept_data?.Payments?.length > 0 && !recieptDataLoading) {
    downloadOptions.push({
      label: t("GC_FEE_RECEIPT"),
      onClick: () => downloadGCReceipt(reciept_data.Payments[0].tenantId, reciept_data.Payments[0]),
    });
  }

  const collectionPayments = reciept_data?.Payments || [];
  const paymentHistoryList = Array.isArray(rawBillLogs)
    ? rawBillLogs.map((p, idx) => {
        const receiptNo = p?.receiptNo;
        const billNo = p?.billNo;
        const collectionPayment = collectionPayments.find((payment) =>
          (payment?.paymentDetails || []).some(
            (detail) =>
              (receiptNo && detail?.receiptNumber === receiptNo) ||
              (billNo && detail?.bill?.billNumber === billNo)
          )
        );
        return {
          id: p?.id || idx,
          billPeriod:
            p?.periodFrom && p?.periodTo
              ? `${formatDisplayDate(p.periodFrom, t)} to ${formatDisplayDate(p.periodTo, t)}`
              : t("CS_NA"),
          billNo: billNo || t("CS_NA"),
          estimateBillNo: billNo,
          receiptNo: receiptNo || t("CS_NA"),
          paymentDate: p?.paidDate || p?.billDate || p?.auditDetails?.createdTime,
          amount: p?.paidAmount ?? p?.billAmount ?? 0,
          paymentMode: p?.paymentMode || t("CS_NA"),
          status: p?.paymentStatus || t("CS_NA"),
          collectionPayment,
        };
      })
    : [];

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

  const connLogsForDisconn = Array.isArray(rawDisconnLogs) ? rawDisconnLogs : [];
  const DISCONNECTED_WORKFLOW_STATUSES = ["DISCONNECTED", "PERMANENTLY_DISCONNECTED"];
  const liveDisconn = connLogsForDisconn.filter(
    (log) =>
      (log?.requestType === "DISCONNECTION" || log?.requestType === "PERMANENT_DISCONNECTION") &&
      DISCONNECTED_WORKFLOW_STATUSES.includes(log?.workflowStatus)
  );
  const disconnectionHistoryList = liveDisconn.map((d, idx) => ({
    id: d?.id || idx,
    requestNo: d?.requestNo || t("CS_NA"),
    disconnectionType: d?.requestType === "PERMANENT_DISCONNECTION" ? t("GC_TYPE_PERMANENT") : t("GC_TYPE_TEMPORARY"),
    isPermanent: d?.requestType === "PERMANENT_DISCONNECTION",
    pauseDate: d?.effectiveFrom || d?.auditDetails?.createdTime || t("CS_NA"),
    reason: d?.reason ? t(`GC_REASON_${d.reason}`) : t("CS_NA"),
    remarks: typeof d?.reasonDetails === "string" ? d.reasonDetails : t("CS_NA"),
    status: d?.status || t("CS_NA"),
  }));

  const TenantCardsComponent = useMemo(
    () => () => <GCTenantsSection childApps={childApps} isEmployee={isEmployee} />,
    [childApps, isEmployee]
  );

  const HistoryCardsComponent = useMemo(
    () => () => <GCHistorySection onOpenModal={setActiveHistoryModal} />,
    []
  );

  const TenantNoticeComponent = useMemo(
    () => () => <div className="gc-tenant-notice-banner">{t("GC_TENANT_NOTICE_OWNER_AUTHORITY")}</div>,
    [t]
  );

  const detailsArray = useMemo(() => {
    if (!applicationDetails) {
      return [];
    }
    const baseDetails = applicationDetails.applicationData.applicationDetails;
    return [
      ...baseDetails,
      ...(childApps.length > 0
        ? [{ title: "GC_TENANT_APPLICATIONS", belowComponent: TenantCardsComponent }]
        : []),
      ...(!isEmployee && !isOwner ? [{ title: "", belowComponent: TenantNoticeComponent }] : []),
      { title: "", belowComponent: HistoryCardsComponent },
    ];
  }, [
    applicationDetails?.applicationData?.applicationDetails,
    isEmployee,
    isOwner,
    childApps.length,
    TenantCardsComponent,
    TenantNoticeComponent,
    HistoryCardsComponent,
  ]);

  if (isLoading || workflowDetails?.isLoading) {
    return <Loader />;
  }

  if (!application) {
    return (
      <div className="gc-application-details-centered">
        <h2>{t("GC_APPLICATION_NOT_FOUND")}</h2>
      </div>
    );
  }

  return (
    <React.Fragment>
      <div className="gc-details-wrapper">
        <div className="gc-header-with-options">
          <Header>{t("GC_APPLICATION_DETAILS")}</Header>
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

        <ApplicationDetailsTemplate
          id={workflowBusinessId}
          applicationDetails={{ applicationNo: appNo, applicationDetails: detailsArray, applicationData: application }}
          isLoading={isLoading}
          isDataLoading={isLoading}
          applicationData={application}
          mutate={mutate}
          workflowDetails={effectiveWorkflowDetails}
          businessService={businessService}
          moduleCode={businessService}
          showToast={empToast}
          setShowToast={setEmpToast}
          closeToast={closeEmpToast}
          timelineStatusPrefix={"GC_STATUS_"}
          forcedActionPrefix={"WF_EMPLOYEE_GC"}
          statusAttribute={"state"}
          clearDataDetails={refetch}
          MenuStyle={{ color: "#FFFFFF", fontSize: "18px" }}
          isAction={!isEmployee}
        />

        {isEmployee && canMakePayment && !hasActiveWorkflowActions && (
          <ActionBar>
            <SubmitBar label={t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")} onSubmit={() => navigate(collectPaymentUrl)} />
          </ActionBar>
        )}

        {hasCitizenActionBar && (
          <ActionBar className="gc-action-bar">
            {canEditApp && (
              <SubmitBar
                label={t("GC_EDIT_APPLICATION")}
                onSubmit={() => navigate(`/upyog-ui/citizen/gc/edit/${appNo}`)}
              />
            )}
            {canMakePayment && (
              <SubmitBar
                label={t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")}
                onSubmit={() => navigate(`/upyog-ui/citizen/payment/my-bills/garbage-service/${appNo}`)}
              />
            )}
            {canDisconnect && (
              <>
                <button
                  type="button"
                  className="btn-secondary gc-lifecycle-btn disconnect"
                  onClick={() => handleLifecycleActionClick("DISCONNECT", disconnectReasons[0])}
                >
                  {t("GC_ACTION_DISCONNECT")}
                </button>
                <button
                  type="button"
                  className="btn-danger gc-lifecycle-btn perm-disconnect"
                  onClick={() => handleLifecycleActionClick("PERMANENT_DISCONNECT", permDisconnectReasons[0])}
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
                  onClick={() => handleLifecycleActionClick("RECONNECT", reconnectReasons[0])}
                >
                  {t("GC_ACTION_RECONNECT")}
                </button>
                <button
                  type="button"
                  className="btn-danger gc-lifecycle-btn perm-disconnect"
                  onClick={() => handleLifecycleActionClick("PERMANENT_DISCONNECT", permDisconnectReasons[0])}
                >
                  {t("GC_ACTION_PERMANENT_DISCONNECT")}
                </button>
              </>
            )}
          </ActionBar>
        )}

        {!isEmployee && selectedAction && (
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
                <div className="gc-lifecycle-banner danger">⚠️ {t("GC_PERMANENT_DISCONNECT_WARNING")}</div>
              )}
              {selectedAction === "DISCONNECT" && (
                <div className="gc-lifecycle-banner warning">ℹ️ {t("GC_DISCONNECT_INFO")}</div>
              )}
              {selectedAction === "RECONNECT" && (
                <div className="gc-lifecycle-banner success">ℹ️ {t("GC_RECONNECT_INFO")}</div>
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
                <CardText className="gc-modal-field-label">{t("GC_REASON_DETAILS_REMARKS")}</CardText>
                <TextArea
                  value={comments}
                  onChange={(e) => setComments(e.target.value)}
                  placeholder={t("GC_ENTER_REMARKS_PLACEHOLDER")}
                />
              </div>
            </Card>
          </Modal>
        )}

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
            headerBarEnd={<CloseBtn onClick={closeHistoryModal} />}
            actionCancelLabel={t("CS_COMMON_CLOSE")}
            actionCancelOnSubmit={closeHistoryModal}
            hideSubmit={true}
            popupStyles={{ width: "90vw", maxWidth: "90vw", maxHeight: "88vh" }}
          >
            <div className="gc-history-modal-body">
              {activeHistoryModal === "PAYMENT" && (
                <div>
                  <div className="gc-history-modal-desc">{t("GC_PAYMENTS_TILL_DATE_DESC")}</div>
                  {isPaymentLoading ? (
                    <Loader />
                  ) : paymentHistoryList.length === 0 ? (
                    <div className="gc-history-modal-empty">{t("GC_NO_PAYMENTS_HISTORY")}</div>
                  ) : (
                    <div className="gc-history-table-scroll">
                      <table className="app-details-modern-table gc-history-table min-w-1100">
                        <thead>
                          <tr>
                            <th>{t("GC_HISTORY_BILL_PERIOD")}</th>
                            <th>{t("GC_HISTORY_BILL_NO")}</th>
                            <th>{t("GC_HISTORY_RECEIPT_NO")}</th>
                            <th>{t("GC_HISTORY_PAYMENT_DATE")}</th>
                            <th>{t("GC_HISTORY_AMOUNT_PAID")}</th>
                            <th>{t("GC_HISTORY_PAYMENT_STATUS")}</th>
                            <th>{t("GC_VIEW_ESTIMATE")}</th>
                            <th>{t("GC_DUPLICATE_TAX_BILLS")}</th>
                          </tr>
                        </thead>
                        <tbody>
                          {paymentHistoryList.map((item, idx) => (
                            <tr key={item.id || idx}>
                              <td>{item.billPeriod}</td>
                              <td className="gc-td-semibold">{item.billNo}</td>
                              <td className="gc-td-semibold">{item.receiptNo}</td>
                              <td>{formatDisplayDate(item.paymentDate, t)}</td>
                              <td className="gc-td-bold">₹ {item.amount !== undefined ? item.amount : 0}</td>
                              <td>
                                <span
                                  className={`gc-history-status-pill ${
                                    item.status === "SUCCESS" || item.status === "PAID" || item.status === "CS_PAID"
                                      ? "paid"
                                      : "pending"
                                  }`}
                                >
                                  {t(`CS_${item.status}`)}
                                </span>
                              </td>
                              <td>
                                {item.estimateBillNo && (
                                  <button
                                    type="button"
                                    className="gc-view-estimate-btn"
                                    onClick={() => {
                                      setEstimateBillNo(item.estimateBillNo);
                                      setShowFeeEstimate(true);
                                    }}
                                  >
                                    {t("GC_VIEW_ESTIMATE")}
                                  </button>
                                )}
                              </td>
                              <td>
                                {item.status === "PAID" && item.collectionPayment && (
                                  <LinkButton
                                    className="gc-receipt-download-btn"
                                    label={
                                      <React.Fragment>
                                        <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
                                          <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                                          <polyline points="7 10 12 15 17 10" />
                                          <line x1="12" y1="15" x2="12" y2="3" />
                                        </svg>
                                        {t("GC_DOWNLOAD_RECEIPT")}
                                      </React.Fragment>
                                    }
                                    onClick={() =>
                                      downloadGCReceipt(
                                        item.collectionPayment.tenantId || tenantId,
                                        item.collectionPayment
                                      )
                                    }
                                  />
                                )}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>
              )}

              {activeHistoryModal === "RECONNECTION" && (
                <div>
                  <div className="gc-history-modal-desc">{t("GC_RECONNECTION_HISTORY_DESC")}</div>
                  {isReconnLoading ? (
                    <Loader />
                  ) : reconnectionHistoryList.length === 0 ? (
                    <div className="gc-history-modal-empty">{t("GC_NO_RECONNECTION_HISTORY")}</div>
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
                            <td className="gc-status-disconnected">{formatDisplayDate(item.pauseDate, t)}</td>
                            <td className="gc-status-active">{formatDisplayDate(item.reconnectedDate, t)}</td>
                            <td>{item.reason}</td>
                            <td>{item.remarks}</td>
                            <td>
                              <span
                                className={`gc-history-status-pill ${item.status === "APPROVED" ? "approved" : "default"}`}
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

              {activeHistoryModal === "DISCONNECTION" && (
                <div>
                  <div className="gc-history-modal-desc">{t("GC_DISCONNECTION_HISTORY_DESC")}</div>
                  {isDisconnLoading ? (
                    <Loader />
                  ) : disconnectionHistoryList.length === 0 ? (
                    <div className="gc-history-modal-empty">{t("GC_NO_DISCONNECTION_HISTORY")}</div>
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
                            <td className="gc-status-disconnected">{formatDisplayDate(item.pauseDate, t)}</td>
                            <td>{item.reason}</td>
                            <td>{item.remarks}</td>
                            <td>
                              <span
                                className={`gc-history-status-pill ${item.status === "APPROVED" ? "approved" : "default"}`}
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

        {showFeeEstimate && (
          <div className="gc-fee-estimate-popup">
            <Modal
              headerBarMain={<h1 className="heading-m">{t("GC_FEE_ESTIMATE")}</h1>}
              headerBarEnd={<CloseBtn onClick={closeFeeEstimate} />}
              actionCancelLabel={t("CS_COMMON_CLOSE")}
              actionCancelOnSubmit={closeFeeEstimate}
              hideSubmit={true}
              popupStyles={{ width: "480px", maxWidth: "90vw", maxHeight: "88vh" }}
            >
              <GCFeeEstimate
                applicationNo={application.applicationNo}
                tenantId={application.tenantId}
                billNo={estimateBillNo}
                enabled={true}
                t={t}
              />
            </Modal>
          </div>
        )}

        {citizenToast && (
          <Toast
            error={citizenToast.key === "error"}
            label={citizenToast.label}
            onClose={() => setCitizenToast(null)}
          />
        )}
      </div>
    </React.Fragment>
  );
};

export default GCApplicationDetails;
