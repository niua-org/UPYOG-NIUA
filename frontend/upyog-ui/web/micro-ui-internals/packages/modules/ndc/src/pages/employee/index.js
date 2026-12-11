import { BreadCrumb, PrivateRoute, BackButton } from "@nudmcdgnpm/digit-ui-react-components";
import React, { Fragment } from "react";
import { useTranslation } from "react-i18next";
import { Routes, Route, useLocation } from "react-router-dom";
import Response from "./Response";

/**
 * Renders the navigation breadcrumb trail for NDC employee routes (`/inbox`, `/pt-inbox`, `/create`, etc.).
 *
 * @param {Object} props - Component props.
 * @param {Object} props.location - Current router location object.
 * @returns {JSX.Element} Configured `BreadCrumb` element.
 */
const NDCBreadCrumbs = ({ location }) => {
  const { t } = useTranslation();
  const crumbs = [
    {
      path: "/upyog-ui/employee",
      content: t("ES_COMMON_HOME"),
      show: true,
    },
    {
      path: "/upyog-ui/employee/ndc/inbox",
      content: t("ES_COMMON_INBOX"),
      show: location.pathname.includes("ndc/inbox") ? true : false,
    },
    {
      path: "/upyog-ui/employee/ndc/pt-inbox",
      content: t("NDC_FOR_PT") !== "NDC_FOR_PT" ? t("NDC_FOR_PT") : "NDC_FOR_PT",
      show: location.pathname.includes("ndc/pt-inbox") ? true : false,
    },
    {
      path: "/upyog-ui/employee/ndc/create",
      content: "NDC Application Create Page",
      show: location.pathname.includes("ndc/create") ? true : false,
    },
    {
      path: "/upyog-ui/employee/noc/inbox/application-overview/:id",
      content: t("NOC_APP_OVER_VIEW_HEADER"),
      show: location.pathname.includes("noc/inbox/application-overview") ? true : false,
    },
    {
      path: "/upyog-ui/employee/noc/search",
      content: t("ES_COMMON_APPLICATION_SEARCH"),
      show: location.pathname.includes("/upyog-ui/employee/noc/search") ? true : false,
    },
    {
      path: "/upyog-ui/employee/noc/search/application-overview/:id",
      content: t("NOC_APP_OVER_VIEW_HEADER"),
      show: location.pathname.includes("/upyog-ui/employee/noc/search/application-overview") ? true : false,
    },
  ];
  return <BreadCrumb crumbs={crumbs} />;
};

/**
 * Root router component for the NDC Employee portal.
 *
 * Registers routes for the standard NDC inbox (`inbox/*`), the PT-verification inbox (`pt-inbox/*`),
 * application overview pages, application creation stepper, response screen, and NDC reports.
 *
 * @param {Object} props - Component props.
 * @param {string} props.path - Base module route path for nested employee routes.
 * @returns {JSX.Element} NDC employee route container.
 */
const EmployeeApp = ({ path }) => {
  const location = useLocation();
  const { t } = useTranslation();
  const ApplicationOverview = Digit?.ComponentRegistryService?.getComponent("NDCApplicationOverview");
  const Inbox = Digit?.ComponentRegistryService?.getComponent("NDCInbox");
  const NewNDCStepForm = Digit.ComponentRegistryService.getComponent("NewNDCStepFormEmployee");
  const EnhancedReport = Digit?.ComponentRegistryService?.getComponent("EnhancedReport");

  const isResponse = window.location.href.includes("/response");
  const isInbox = location.pathname.includes("/ndc/inbox") || location.pathname.includes("/ndc/pt-inbox");

  return (
    <Fragment>
      <div className="ground-container">
        {!isResponse ? (
          <div style={{ display: "flex", alignItems: "center" }}>
            {!isInbox && <BackButton location={location} />}
            <NDCBreadCrumbs location={location} />
          </div>
        ) : null}
        <Routes>
          <Route path="inbox/application-overview/:id" element={<PrivateRoute><ApplicationOverview /></PrivateRoute>} />
          <Route path="pt-inbox/application-overview/:id" element={<PrivateRoute><ApplicationOverview /></PrivateRoute>} />
          {/* <Route path="search/application-overview/:id" element={<PrivateRoute><ApplicationOverview /></PrivateRoute>} /> */}
          <Route path="inbox/*" element={<Inbox parentRoute={path} />} />
          <Route path="pt-inbox/*" element={<PrivateRoute><Inbox parentRoute={path} inboxMode="PT_VERIFICATION" /></PrivateRoute>} />
          <Route path="create/*" element={<PrivateRoute><NewNDCStepForm parentRoute={path} /></PrivateRoute>} />
          <Route path="response/:id" element={<PrivateRoute><Response /></PrivateRoute>} />
          <Route path="ApplicationDetailReport/*" element={<PrivateRoute><EnhancedReport parentRoute={path} moduleName="rainmaker-ndc" reportName="ApplicationDetailReport" /></PrivateRoute>} />
          <Route path="CollectionsReport/*" element={<PrivateRoute><EnhancedReport parentRoute={path} moduleName="rainmaker-ndc" reportName="CollectionsReport" /></PrivateRoute>} />
          <Route path="StateApplicationDetailReport/*" element={<PrivateRoute><EnhancedReport parentRoute={path} moduleName="rainmaker-ndc" reportName="StateApplicationDetailReport" /></PrivateRoute>} />
          <Route path="StateCollectionsReport/*" element={<PrivateRoute><EnhancedReport parentRoute={path} moduleName="rainmaker-ndc" reportName="StateCollectionsReport" /></PrivateRoute>} />
          <Route path="StateSLAReport/*" element={<PrivateRoute><EnhancedReport parentRoute={path} moduleName="rainmaker-ndc" reportName="StateSLAReport" /></PrivateRoute>} />
        </Routes>
      </div>
    </Fragment>
  );
};

export default EmployeeApp;