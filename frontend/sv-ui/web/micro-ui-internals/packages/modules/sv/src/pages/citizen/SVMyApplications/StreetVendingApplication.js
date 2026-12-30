import { Toast } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import RenewPopup from "../../../components/RenewPopup";
import { RENEWAL_CONSTANTS } from "../../../utils";

const StreetVendingApplication = ({ application, onDiscard }) => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const [showToast, setShowToast] = useState(null);
  const [renewButton, setRenewButton] = useState(false);
  const [discarding, setDiscarding] = useState(false);
  //TODO: Need to remove all session storage from here and get the data from Search API call
  const handleEditClick = () => {
    sessionStorage.setItem("vendingApplicationID", application?.applicationNo);
    sessionStorage.setItem("ApplicationId", application?.applicationId);
    sessionStorage.setItem("applicationStatus", application?.applicationStatus);
    sessionStorage.setItem("addressIdOne", application?.addressDetails?.[0]?.addressId);
    sessionStorage.setItem("addressIdTwo", application?.addressDetails?.[1]?.addressId);
    sessionStorage.setItem("vendorIds", application?.addressDetails?.[0]?.vendorId);
    sessionStorage.setItem("bankIds", application?.bankDetail?.id);
    sessionStorage.setItem("venId", application?.vendorDetail?.[0]?.id);
    navigate(`/sv-ui/citizen/sv/edit`);
  };

  useEffect(() => {
    if (showToast) {
      const timer = setTimeout(() => {
        setShowToast(null);
      }, 2000);

      return () => clearTimeout(timer);
    }
  }, [showToast]);

  const handleDiscard = async () => {
    if (!application.draftId || discarding) return;
    setDiscarding(true);
    try {
      await Digit.SVService.deleteDraft({ filters: { draftId: application.draftId } });
      onDiscard(application.draftId);
    } catch {
      setShowToast("SV_DISCARD_ERROR");
    } finally {
      setDiscarding(false);
    }
  };
  const isDraft = !application?.applicationNo?.length;

  const handleRenewPopup = () => {
    sessionStorage.setItem("vendingApplicationID", application?.applicationNo);
    setRenewButton(true);
  }


  const status = isDraft ? "DRAFT" : application.applicationStatus;
  const statusLabel = isDraft ? "SV_APPLICATIONS_DRAFT" : status;
  const vendorName = application.vendorDetail?.[0]?.name;
  const title = application.applicationNo || vendorName;
  const details = [
    ["SV_VENDOR_NAME", vendorName],
    ["SV_VENDING_TYPE", application.vendingActivity && t(application.vendingActivity)],
    ["SV_VENDING_ZONES", application.vendingZoneValue && t(application.vendingZoneValue)],
    ["SV_VALIDITY_DATE", application.validityDate || application.validTo],
  ];
  if (application.vendingActivity === "STATIONARY") {
    details.push(["SV_AREA_REQUIRED", application.vendingArea]);
  }

  return (
    <article className="sv-citizen-application-card sv-citizen-application-panel">
      {(title || status) && (
        <header className="sv-citizen-application-panel-heading sv-citizen-application-heading">
          <div className="sv-citizen-application-reference">
            {application.applicationNo && <small>{t("SV_APPLICATION_NUMBER")}</small>}
            {title && <h3>{title}</h3>}
          </div>
          {status && (
            <span className="sv-citizen-application-status" data-status={status}>
              {t(statusLabel)}
            </span>
          )}
        </header>
      )}
      <dl className="sv-citizen-application-fields">
        {details.map(([label, value]) => (
          <div key={label}>
            <dt>{t(label)}</dt>
            <dd>{value || "—"}</dd>
          </div>
        ))}
      </dl>
      <div className="sv-citizen-application-actions sv-citizen-application-card-actions">
        {application.applicationStatus === "CITIZENACTIONREQUIRED" && (
          <button className="sv-application-list-button" type="button" onClick={handleEditClick}>{t("SV_EDIT")}</button>
        )}
        {application.renewalStatus === RENEWAL_CONSTANTS.ELIGIBLE_TO_RENEW && (
          <button className="sv-application-list-button" type="button" onClick={handleRenewPopup}>{t("SV_RENEW")}</button>
        )}
        {isDraft && application.draftId && (
          <button className="sv-application-list-button" type="button" disabled={discarding} onClick={handleDiscard}>{t("SV_DISCARD")}</button>
        )}
        <Link
          className="sv-application-list-button sv-application-list-primary"
          to={isDraft ? "/sv-ui/citizen/sv/apply/info" : `/sv-ui/citizen/sv/application/${application.applicationNo}/${application.tenantId}`}
        >
          {t(isDraft ? "SV_CONTINUE" : "SV_TRACK")}
        </Link>
      </div>
      {showToast && <Toast error label={t(showToast)} onClose={() => setShowToast(null)} />}
      {renewButton && <RenewPopup t={t} closeModal={() => setRenewButton(false)} application={application} />}
    </article>
  );
};

export default StreetVendingApplication;
