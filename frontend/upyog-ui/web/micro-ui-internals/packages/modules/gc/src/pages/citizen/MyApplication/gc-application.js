import React from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";

/**
 * GCApplication Component (Preview Card)
 * 
 * Displays a summary preview card for a single GC application in Citizen "My Applications".
 * Styled using the modern property card layout from Property Tax Assessment (pt-citizen-prop-card),
 * utilizing existing premade styles without modifying packages/css:
 * - Top accent gradient bar and card hover animations
 * - Header with Application Number label & value, Property Type badge, and Status pill (no bin icon)
 * - Info grid with field-specific SVG icons:
 * - Bottom action buttons matching PT view-details and make-payment styles
 */
const GCApplication = ({ application, tenantId }) => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();

  const applicant = application?.applicantDetails?.[0] || {};
  const name = applicant?.name || applicant?.applicantName || t("CS_NA");
  const mobileNumber = applicant?.mobileNumber || t("CS_NA");

  const appNo = application?.applicationNo || t("CS_NA");
  const garbageNo = application?.garbageNo || null;
  const oldGarbageNo = application?.oldGarbageNo || application?.garbageSpecification?.oldGarbageNo || null;
  const appStatus = application?.status || t("CS_NA");
  const connectionStatus = application?.connectionStatus || null;

  const propertyId = application?.propertyId;
  const collectionUnit = application?.garbageSpecification || {};
  const category = collectionUnit?.category;
  const typeOfCollection = collectionUnit?.collectionType;
  const propertyType = collectionUnit?.propertyType || (application?.tenantUuid ? "TENANT" : "OWNER");
  const dueDate = application?.dueDate;
  const paymentStatus = application?.paymentStatus;
  const paymentAmount = application?.paymentAmount;

  const isApplicationApproved = [
    // "APPROVED",
    // "RECONNECTED",
    // "ACTIVE",
    // "PENDING_FOR_PAYMENT",
    // "PAID",
    // "DISCONNECTED",
    // "PERMANENTLY_DISCONNECTED",
  ].includes(appStatus);

  const hasDue = paymentAmount !== undefined && paymentAmount !== null && Number(paymentAmount) > 0;

  const handleMakePayment = () => {
    navigate(`/upyog-ui/citizen/payment/my-bills/garbage-service/${appNo}`);
  };

  const handleEditApplication = () => {
    navigate(`/upyog-ui/citizen/gc/edit/${appNo}`);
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

  const renderField = (label, value, isMuted = false) => (
    <div className="app-details-kv-cell">
      <p className="app-details-kv-label">{label}</p>
      <p className={`app-details-kv-value ${isMuted ? "muted" : ""}`}>{value}</p>
    </div>
  );

  const submittedOn = application?.auditDetails?.createdTime
    ? Digit?.DateUtils?.ConvertEpochToDate?.(Number(application.auditDetails.createdTime))
    : null;

  return (
    <div className="gc-app-card">
      {/* Card Header */}
      <div className="gc-app-card-header">
        <div className="gc-app-card-id-block">
          <span className="app-details-header-label">{t("GC_APPLICATION_NUMBER_LABEL")}</span>
          <div className="gc-app-card-id-row">
            <span className="gc-app-card-number">{appNo}</span>
            <span className={`gc-role-pill ${propertyType === "OWNER" ? "primary" : "success"}`}>
              {propertyType}
            </span>
          </div>
        </div>

        <div className="gc-app-card-badges">
          <div className={`app-details-status-badge ${getStatusBadgeClass(appStatus)}`}>
            <span className="app-details-status-dot" />
            <span>{t(`GC_STATUS_${appStatus}`)}</span>
          </div>
        </div>
      </div>

      {/* Card Body: Responsive Multi-Column Grid */}
      <div className="gc-app-card-kv-grid">
        {renderField(t("GC_GARBAGE_NUMBER_LABEL"), garbageNo || t("CS_NA"), !garbageNo)}

        {oldGarbageNo && renderField(t("GC_OLD_GARBAGE_ID"), oldGarbageNo)}

        {renderField(t("GC_APPLICANT_NAME"), name, name === t("CS_NA"))}

        {renderField(t("GC_MOBILE_NUMBER"), mobileNumber, mobileNumber === t("CS_NA"))}

        {propertyId && renderField(t("GC_PROPERTY_ID"), propertyId)}

        {category && renderField(t("GC_CATEGORY"), t(category))}

        {typeOfCollection && renderField(t("GC_TYPE_OF_COLLECTION"), t(typeOfCollection))}

        <div className="app-details-kv-cell">
          <p className="app-details-kv-label">
            {isApplicationApproved && dueDate ? `${t("GC_DUE_DATE")}: ${dueDate}` : t("CS_COMMON_AMOUNT_DUE")}
          </p>
          <p className="app-details-kv-value">
            {isApplicationApproved && paymentAmount !== undefined && paymentAmount !== null ? (
              <span className={`gc-role-pill ${hasDue ? "" : "success"}`}>{`₹${paymentAmount}`}</span>
            ) : (
              <span className="gc-role-pill neutral">{t("CS_NA")}</span>
            )}
          </p>
        </div>

        {paymentStatus && (
          <div className="app-details-kv-cell">
            <p className="app-details-kv-label">{t("GC_PAYMENT_STATUS")}</p>
            <p className="app-details-kv-value">
              <span className={`gc-role-pill ${paymentStatus === "PAID" ? "success" : ""}`}>
                {t(`GC_PAYMENT_${paymentStatus}`)}
              </span>
            </p>
          </div>
        )}

        {connectionStatus && (
          <div className="app-details-kv-cell">
            <p className="app-details-kv-label">{t("GC_CONNECTION_STATUS")}</p>
            <p className="app-details-kv-value">
              <span className={`gc-role-pill ${connectionStatus === "ACTIVE" ? "success" : ""}`}>
                {t(`GC_STATUS_${connectionStatus}`)}
              </span>
            </p>
          </div>
        )}
      </div>

      {/* Card Footer */}
      <div className="gc-app-card-footer">
        {submittedOn && submittedOn !== "NA" && (
          <span className="app-details-header-meta">
            <span>{t("SUBMITTED_ON")}: {submittedOn}</span>
          </span>
        )}
        <div className="gc-app-card-actions">
          <Link
            to={`/upyog-ui/citizen/gc/application-details/${appNo}`}
            className="gc-app-btn primary-outline"
          >
            {t("CS_VIEW_DETAILS")}
          </Link>
          {isApplicationApproved &&
            (appStatus === "PENDING_FOR_PAYMENT" ||
              paymentStatus === "PENDING" ||
              paymentStatus === "PENDING_FOR_PAYMENT" ||
              hasDue) && (
            <button
              type="button"
              className="gc-app-btn pay"
              onClick={handleMakePayment}
            >
              {t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")}
            </button>
          )}
          {appStatus === "EDIT_APPLICATION" && (
            <button
              type="button"
              className="gc-app-btn edit"
              onClick={handleEditApplication}
            >
              {t("GC_EDIT_APPLICATION")}
            </button>
          )}
        </div>
      </div>
    </div>
  );
};

export default GCApplication;
