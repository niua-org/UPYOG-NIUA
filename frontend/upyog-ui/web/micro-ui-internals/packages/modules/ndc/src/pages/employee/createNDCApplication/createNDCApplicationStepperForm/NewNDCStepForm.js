import "../../../../../css/ndc.css";
import React, { useEffect, useState } from "react";
import { useDispatch, useSelector } from "react-redux";
import { useTranslation } from "react-i18next";
import { useParams } from "react-router-dom";
import { useLocation } from "react-router-dom";
//
import {Stepper} from "@nudmcdgnpm/digit-ui-react-components";
import { config } from "../../../../config/citizen/CitizenNDCApplicationConfig";
import { setNDCStep, updateNDCForm, resetNDCForm } from "../../../../redux/actions/NDCFormActions";
import { CardHeader, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { ROUTE_TO_STEP, getRouteInfo, getApplicationNumber, navigateToStep } from "../../../../utils/stepNavigation";

const createEmployeeConfig = [
  {
    head: "Application Details",
    stepLabel: "Application Details",
    stepNumber: 1,
    isStepEnabled: true,
    type: "component",
    component: "NewNDCStepFormOneEmployee",
    key: "NDCDetails",
    withoutLabel: true,
    texts: {
      submitBarLabel: "Next",
    },
  },
  {
    head: "NDC_DOCUMENTS_REQUIRED",
    stepLabel: "Document Info",
    stepNumber: 2,
    isStepEnabled: true,
    type: "component",
    component: "NewNDCStepFormTwoEmployee",
    key: "DocummentDetails",
    withoutLabel: true,
    texts: {
      submitBarLabel: "Next",
    },
  },
  {
    head: "Summary",
    stepLabel: "Summary",
    stepNumber: 3,
    isStepEnabled: true,
    type: "component",
    component: "NDCNewFormSummaryStepThreeEmployee",
    key: "PTSummary",
    withoutLabel: true,
    // texts: {
    //   submitBarLabel: "Submit",
    // },
  },
];

const updatedCreateEmployeeconfig = createEmployeeConfig.map((item) => {
  return { ...item, currStepConfig: config.filter((newConfigItem) => newConfigItem.stepNumber === item.stepNumber) };
});

/**
 * Multi-step wizard container for creating or resuming an employee NDC application.
 *
 * Synchronizes URL sub-routes (`application-details`, `documents`, `summary`) with Redux
 * step state, loads existing applications when an application number is present, and guards
 * against jumping ahead to later steps without step-1 data.
 *
 * @returns {JSX.Element} Employee NDC stepper form container.
 */
export const NewNDCStepForm = () => {
  const navigate = Digit.Hooks.useCustomNavigate();
  const location = useLocation();
  const { t } = useTranslation();
  const dispatch = useDispatch();
  const [showToast, setShowToast] = useState(null);
  const formState = useSelector((state) => state.ndc.NDCForm);
  const formData = formState.formData;

  const { basePath, stepRoute, stepNumber } = getRouteInfo(location.pathname);
  const applicationId = getApplicationNumber(location.pathname);

  const tenantId = Digit.ULBService.getCurrentTenantId();

  const { isLoading, data: applicationDetails } = Digit.Hooks.ndc.useSearchEmployeeApplication(
    { applicationNo: applicationId },
    tenantId,
    { enabled: !!applicationId }
  );

  useEffect(() => {
    if (applicationDetails?.Applications?.length) {
      dispatch(updateNDCForm("responseData", applicationDetails?.Applications));
    }
  }, [applicationDetails, dispatch]);

  // If user accesses base path without step sub-route, redirect to application-details
  useEffect(() => {
    if (!stepRoute) {
      navigate(`${basePath}/application-details`, { replace: true });
    }
  }, [stepRoute, basePath, navigate]);

  // Keep Redux step in sync with URL route
  useEffect(() => {
    if (stepRoute && ROUTE_TO_STEP[stepRoute] && formState.step !== ROUTE_TO_STEP[stepRoute]) {
      dispatch(setNDCStep(ROUTE_TO_STEP[stepRoute]));
    }
  }, [stepRoute, formState.step, dispatch]);

  // Guard: if user jumps to step 2 or 3 directly without form data or existing application, redirect to step 1
  useEffect(() => {
    if (stepNumber > 1 && !applicationId) {
      const hasData =
        formData?.NDCDetails?.PropertyDetails ||
        formData?.NDCDetails?.cpt ||
        formData?.responseData?.[0] ||
        formData?.apiData?.Applications?.[0];
      if (!hasData) {
        navigate(`${basePath}/application-details`, { replace: true });
      }
    }
  }, [stepNumber, applicationId, formData, basePath, navigate]);

  useEffect(() => {
    return () => {
      dispatch(resetNDCForm());
    };
  }, [dispatch]);

  /**
   * Navigates to the sub-route for `targetStep` and syncs the active step in Redux.
   *
   * @param {number} targetStep - Target stepper step (`1`, `2`, or `3`).
   * @returns {void}
   */
  const handleStepChange = (targetStep) => {
    navigateToStep(targetStep, { basePath, dispatch, navigate, setNDCStep });
  };

  const handleSubmit = () => {};

  return (
    <div className="card">
      <CardHeader className="ndc-emp-step-form" divider={true}>
        {t("ndc_header_application")}
      </CardHeader>
      <Stepper
        stepsList={updatedCreateEmployeeconfig}
        onSubmit={handleSubmit}
        step={stepNumber}
        setStep={handleStepChange}
      />
      {showToast && (
        <Toast
          error={showToast.key}
          label={t(showToast.label)}
          onClose={() => {
            setShowToast(null);
          }}
          isDleteBtn={"true"}
        />
      )}
    </div>
  );
};
