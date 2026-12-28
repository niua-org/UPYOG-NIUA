import { Banner, Card, LinkButton, Loader, Row, StatusTable, SubmitBar, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useState, useEffect } from "react";
import { useTranslation } from "react-i18next";
import { Link, useLocation } from "react-router-dom";
import getGcAcknowledgementData from "../../../getGcAcknowledgementData";

const GetActionMessage = (props) => {
  const { t } = useTranslation();
  if (props?.isSuccess) {
    return t("GC_RESPONSE_CREATE_ACTION");
  } else if (props?.isLoading) {
    return t("GC_APPLICATION_PENDING");
  }
  return t("GC_APPLICATION_FAILED");
};

/**
 * GCAcknowledgement Component
 * 
 * Step 5 in the GC Application Wizard as defined in UPYOG Garbage Service HLD Section 2.5:
 * Displays generated application numbers for Owner Application and all Tenant Applications.
 * Allows downloading PDF acknowledgement and navigating back to citizen/employee home.
 */
const GCAcknowledgement = () => {
  const { t } = useTranslation();
  const { state } = useLocation();
  const user = Digit.UserService.getUser().info;
  const [showToast, setShowToast] = useState(null);
  const { data: storeData } = Digit.Hooks.useStore.getInitData();

  const isTenantApp = (app) => String(app.garbageSpecification.propertyType).toUpperCase() === "TENANT";
  const isLoading = !state || !storeData;

  useEffect(() => {
    if (showToast) {
      const timer = setTimeout(() => setShowToast(null), 3000);
      return () => clearTimeout(timer);
    }
  }, [showToast]);

  if (isLoading) {
    return <Loader />;
  }

  const tenants = storeData.tenants;
  const garbageApplications = state.data == null ? null : state.data.garbageApplications;

  if (!state.isSuccess || garbageApplications == null) {
    return (
      <Card className="gc-acknowledgement-card">
        <Banner
          message={GetActionMessage({ isSuccess: false })}
          applicationNumber=""
          info=""
          successful={false}
          className="gc-gcacknowledgement-fullwidth"
        />
        <div className="gc-ack-home-wrap">
          {user?.type === "CITIZEN" ? (
            <Link to={`/upyog-ui/citizen`}>
              <LinkButton label={t("CORE_COMMON_GO_TO_HOME")} />
            </Link>
          ) : (
            <Link to={`/upyog-ui/employee`}>
              <LinkButton label={t("CORE_COMMON_GO_TO_HOME")} />
            </Link>
          )}
        </div>
      </Card>
    );
  }

  const appList = [
    ...new Map(
      garbageApplications
        .flatMap((app) => [app, ...app.childGarbageApplications])
        .map((app) => [app.applicationNo, app])
    ).values(),
  ];

  const labeledApplicationNos = appList.map((app) => {
    const role = isTenantApp(app) ? t("GC_TENANT") : t("GC_OWNER");
    return `${role}: ${app.applicationNo}`;
  });
  const primaryAppNo = labeledApplicationNos.join(", ");
  const isSuccess = state.isSuccess && !!primaryAppNo;

  const handleDownloadPdf = async () => {
    try {
      const targetTenantId = garbageApplications[0].tenantId;
      const tenantInfo = tenants.find((tenant) => tenant.code === targetTenantId);
      if (tenantInfo == null) {
        setShowToast({ error: true, label: "CS_SOMETHING_WENT_WRONG" });
        return;
      }
      const acknowledgementData = await getGcAcknowledgementData(state.data, tenantInfo, t);
      Digit.Utils.pdf.generate(acknowledgementData);
    } catch (error) {
      console.error("Download acknowledgement error:", error);
      setShowToast({ error: true, label: "CS_SOMETHING_WENT_WRONG" });
    }
  };

  return (
    <Card className="gc-acknowledgement-card">
      <Banner
        message={GetActionMessage({ isSuccess, isLoading })}
        applicationNumber={primaryAppNo}
        info={isSuccess ? t("GC_APPLICATION_NO") : ""}
        successful={isSuccess}
        className="gc-gcacknowledgement-fullwidth"
      />

      {isSuccess && (
        <div className="gc-ack-table-wrap">
          <StatusTable>
            {appList.map((app) => {
              const tenantApp = isTenantApp(app);
              const floor = app.floorNo;
              const roleLabel = tenantApp
                ? `${t("GC_TENANT_APPLICATION")}${floor ? ` (${t("GC_FLOOR_UNIT")}: ${floor})` : ""}`
                : t("GC_OWNER_APPLICATION");

              return (
                <React.Fragment key={app.applicationNo}>
                  <Row
                    className="gc-ack-number-row"
                    label={`${roleLabel} - ${t("GC_APPLICATION_NUMBER_LABEL")}`}
                    text={app.applicationNo}
                  />
                  <Row
                    className="gc-ack-number-row"
                    label={`${roleLabel} - ${t("GC_GARBAGE_NUMBER_LABEL")}`}
                    text={app.garbageNo}
                  />
                </React.Fragment>
              );
            })}
          </StatusTable>
        </div>
      )}

      {isSuccess && (
        <div className="gc-ack-submit-wrap">
          <SubmitBar
            label={t("CS_COMMON_DOWNLOAD_ACKNOWLEDGEMENT")}
            onSubmit={handleDownloadPdf}
          />
        </div>
      )}

      <div className="gc-ack-home-wrap">
        {user?.type === "CITIZEN" ? (
          <Link to={`/upyog-ui/citizen`}>
            <LinkButton label={t("CORE_COMMON_GO_TO_HOME")} />
          </Link>
        ) : (
          <Link to={`/upyog-ui/employee`}>
            <LinkButton label={t("CORE_COMMON_GO_TO_HOME")} />
          </Link>
        )}
      </div>

      {showToast && (
        <Toast
          error={showToast.error}
          warning={showToast.warning}
          label={t(showToast.label)}
          onClose={() => setShowToast(null)}
        />
      )}
    </Card>
  );
};

export default GCAcknowledgement;
