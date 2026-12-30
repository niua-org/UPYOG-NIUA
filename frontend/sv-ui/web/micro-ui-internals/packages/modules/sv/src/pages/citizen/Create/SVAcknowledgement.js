import { ArrowLeft, Banner, Card, LinkButton, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import { svPayloadData, svUpdatePayload } from "../../../utils";
import getSVAcknowledgementData from "../../../utils/getSVAcknowledgementData"

/* This component, SVAcknowledgement, is responsible for displaying the acknowledgement 
 of a service request submission. It utilizes the Digit UI library components for 
 rendering the UI elements. 

 Key functionalities include:
 1. **Data Submission**: On component mount (using useEffect), it prepares the data 
    by extracting the tenantId from the address and formats it using the `svPayloadData` 
    utility function. It then calls the `useSvCreateApi` hook to submit this data.
 2. **Loading State**: While the data submission is in progress, a Loader component 
    is displayed to indicate that the request is being processed.
 3. **Acknowledgement Banner**: Once the data submission is complete, a Banner 
    component is rendered to show the result of the submission, which can either 
    indicate success or failure based on the response from the API.
 4. **Navigation**: A LinkButton is provided to navigate back to the home page 
    after the acknowledgement is displayed.
*/



const GetActionMessage = (props) => {
  const { t } = useTranslation();
  const currentUrl = window.location.href;
  if (props.isSuccess) {
    return currentUrl.includes("edit") ? t("SV_UPDATE_SUCCESSFULL") : currentUrl.includes("renew") ? t("SV_RENEW_SUCCESSFULL") : t("SV_SUBMIT_SUCCESSFULL");
  }
  else if (props.isPending) {
    return t("SV_APPLICATION_PENDING");
  }
  else if (!props.isSuccess)
    return t("SV_APPLICATION_FAILED");
};


const BannerPicker = (props) => {
  return (
    <Banner
      message={GetActionMessage(props)}
      applicationNumber={props.data?.SVDetail?.applicationNo}
      info={props.isSuccess ? props.t("SV_APPLICATION_NO") : ""}
      successful={props.isSuccess}
    />
  );
};

const SVAcknowledgement = ({ data, onSuccess, applicationWizard }) => {
  const { t } = useTranslation();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const mutation = Digit.Hooks.sv.useSvCreateApi(tenantId, !window.location.href.includes("edit"));
  const user = Digit.UserService.getUser().info;
  const { data: storeData } = Digit.Hooks.useStore.getInitData();
  const { tenants } = storeData || {};

  useEffect(() => {
    try {
      data.tenantId = tenantId;
      let formdata = window.location.href.includes("edit") ?
        svUpdatePayload(data, t) :
        svPayloadData(data)
      mutation.mutate(formdata, { onSuccess });
    } catch (err) {
    }
  }, []);

  Digit.Hooks.useCustomBackNavigation({
    redirectPath: '/sv-ui/citizen'
  })

  const handleDownloadPdf = async () => {
    const { SVDetail = [] } = mutation.data;
    let SVData = (SVDetail) || {};
    const tenantInfo = tenants?.find((tenant) => tenant.code === (SVData.tenantId || tenantId));

    const data = await getSVAcknowledgementData({ ...SVData }, tenantInfo, t);
    Digit.Utils.pdf.generate(data);
  };

  const isCitizen = user?.type === "CITIZEN";
  const outcome = mutation.isPending ? <Loader /> : (
    <Card>
      <BannerPicker t={t} data={mutation.data} isSuccess={mutation.isSuccess} isPending={mutation.isPending} />
      <div className={isCitizen || applicationWizard ? "sv-acknowledgement-actions" : undefined}>
        {mutation.isSuccess && <SubmitBar label={t("SV_ACKNOWLEDGEMENT_BUTTON")} onSubmit={handleDownloadPdf} />}
        <Link to={isCitizen ? "/sv-ui/citizen" : "/sv-ui/employee"}>
          <LinkButton label={t("CORE_COMMON_GO_TO_HOME")} />
        </Link>
      </div>
    </Card>
  );

  return isCitizen ? (
    <div className="sv-acknowledgement">
      <Link className="back-btn2" to="/sv-ui/citizen">
        <span aria-hidden="true"><ArrowLeft /></span>
        <span>{t("CS_COMMON_BACK")}</span>
      </Link>
      {outcome}
    </div>
  ) : applicationWizard ? (
    <div className="sv-application-flow sv-acknowledgement sv-employee-apply-outcome">{outcome}</div>
  ) : outcome;
};

export default SVAcknowledgement;
