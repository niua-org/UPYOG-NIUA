import { Card, Header, KeyNote, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";

// This component is responsible for displaying the list of applications submitted by the user in the Citizen portal. 
// It fetches the applications using a custom hook and displays them in a paginated format. 
// Each application card shows key details and provides links to view more details or make payments if applicable.
const MyApplications = ({ view }) => {
  const { t } = useTranslation();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  const itemsPerPage = 6;
  const [currentPage, setCurrentPage] = useState(1);

  // Request one extra row per page so backend workflow enrichment runs on at most 6 records instead of 100
  const searchParams = {
    limit: itemsPerPage + 1,
    offset: (currentPage - 1) * itemsPerPage,
  };

  const { isLoading, isError, data, refetch } = Digit.Hooks.ndc.useSearchApplication(searchParams, tenantId, {
    enabled: Boolean(tenantId),
    refetchOnMount: "always",
    retry: false,
  });

  if (isLoading) {
    return <Loader />;
  }

  if (isError) {
    return (
      <React.Fragment>
        <Header>{t("TL_MY_APPLICATIONS_HEADER")}</Header>
        <Card>
          <p className="ndc-application-list">{t("ES_ERROR_LOADING_APPLICATIONS")}</p>
          <div className="ndc-margin-bottom-8">
            <SubmitBar label={t("CS_COMMON_RETRY")} onSubmit={() => refetch()} />
          </div>
        </Card>
      </React.Fragment>
    );
  }

  const applicationsList = data?.data || [];
  const hasNextPage = applicationsList.length > itemsPerPage;
  const currentApplications = applicationsList.slice(0, itemsPerPage);


  return (
    <React.Fragment>
      <Header>{t("TL_MY_APPLICATIONS_HEADER")}</Header>

      {currentApplications.map((application, index) => {
        const ownerForName = application?.Applications?.owners || [];
        const ownerNames = ownerForName
          ?.map((owner) => owner?.name)
          ?.filter(Boolean)
          ?.join(", ");
        return (
          <div key={`card-${index}`}>
           
            <Card>
              <KeyNote keyValue={t("BPA_APPLICATION_NUMBER_LABEL")} note={t(application?.Applications?.applicationNo)} />
              <KeyNote keyValue={t("TL_LOCALIZATION_OWNER_NAME")} note={t(ownerNames)} />
              <KeyNote keyValue={t("TL_HOME_SEARCH_RESULTS_APP_STATUS_LABEL")} note={t(application?.TL_HOME_SEARCH_RESULTS_APP_STATUS_LABEL)} />

                <div className="action-button-myapplication">
                <div className="ndc-margin-bottom-8">
                  <Link to={`/upyog-ui/citizen/ndc/search/application-overview/${application?.Applications?.applicationNo}`}>
                    <SubmitBar label={t("CS_VIEW_DETAILS")} />
                  </Link>
                </div>

                {application?.Applications?.applicationStatus === "PENDINGPAYMENT" && (
                  <div>
                    <Link to={`/upyog-ui/citizen/payment/collect/NDC/${application?.Applications?.applicationNo}/${tenantId}?tenantId=${tenantId}`}>
                      <SubmitBar label={t("CS_APPLICATION_DETAILS_MAKE_PAYMENT")} />
                    </Link>
                  </div>
                )}
              </div>
            </Card>
          </div>
        );
      })}

      {!currentApplications.length && <p className="ndc-application-list" >{t("PTR_NO_APPLICATION_FOUND_MSG")}</p>}

      {/* Pagination Controls */}
      {(currentPage > 1 || hasNextPage) && (
          <div className="ndc-application-overview-custom" >
          <button
            disabled={currentPage === 1}
            onClick={() => setCurrentPage((prev) => Math.max(1, prev - 1))}
            className={currentPage === 1 ? 'ndc-cursor-not-allowed' : 'ndc-cursor-pointer'}
          >
            &#8592; Prev
          </button>

          <span>
            Page {currentPage}
          </span>

          <button
            disabled={!hasNextPage}
            onClick={() => setCurrentPage((prev) => prev + 1)}
            className={!hasNextPage ? 'ndc-cursor-not-allowed' : 'ndc-cursor-pointer'}
          >
            Next &#8594;
          </button>
        </div>
      )}

      <p className="ndc-application-list">
        {t("PTR_TEXT_NOT_ABLE_TO_FIND_THE_APPLICATION")}{" "}
        <span className="link ndc-block-display">
          <Link to="/upyog-ui/citizen/ndc/new-application">{t("NDC_COMMON_CLICK_HERE_TO_REGISTER_NEW_APPLICATION")}</Link>
        </span>
      </p>
    </React.Fragment>
  );
};

export default MyApplications;
