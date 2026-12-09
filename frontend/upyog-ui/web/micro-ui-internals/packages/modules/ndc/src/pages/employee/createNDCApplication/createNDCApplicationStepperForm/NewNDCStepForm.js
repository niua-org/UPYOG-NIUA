import "../../../../../css/ndc.css";
import React, { useEffect, useState } from "react";
import { useDispatch, useSelector } from "react-redux";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
//
import {Stepper} from "@nudmcdgnpm/digit-ui-react-components";
import { config } from "../../../../config/citizen/CitizenNDCApplicationConfig";
import { setNDCStep, updateNDCForm, resetNDCForm } from "../../../../redux/actions/NDCFormActions";
import { Toast } from "@nudmcdgnpm/digit-ui-react-components";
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

  const stepsMeta = [
    {
      number: 1,
      title: t("NDC_APPLICATION_DETAILS"),
      subtitle: t("NDC_STEP1_SUBTITLE"),
    },
    {
      number: 2,
      title: t("NDC_DOCUMENTS_REQUIRED"),
      subtitle: t("NDC_STEP2_SUBTITLE"),
    },
    {
      number: 3,
      title: t("NDC_SUMMARY"),
      subtitle: t("NDC_STEP3_SUBTITLE"),
    },
  ];

  return (
    <div
      className="citizen-ndc-page employeeCard ndc-hide-vertical-stepper"
      style={{ maxWidth: "100%", padding: "12px 0 56px" }}
    >
      <div className="citizen-ndc-hero-card">
        <div className="citizen-ndc-hero-left">
          <div className="citizen-ndc-hero-icon">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <circle cx="12" cy="9" r="6" />
              <polyline points="9.5 9 11.2 10.8 14.8 7.2" />
              <path d="M8.5 14L7 22l5-2.5L17 22l-1.5-8" />
            </svg>
          </div>
          <div className="citizen-ndc-hero-text">
            <h1 className="citizen-ndc-title">{t("NDC_HEADER_APPLICATION")}</h1>
            <p className="citizen-ndc-subtitle">{t("NDC_APPLICATION_SUBTITLE")}</p>
          </div>
        </div>
        <div className="citizen-ndc-step-badge">
          {t("STEP")} {stepNumber} {t("OF")} 3
        </div>
      </div>

      <div className="citizen-ndc-stepper-card">
        {stepsMeta.map((s, idx) => {
          const isCompleted = stepNumber > s.number;
          const isActive = stepNumber === s.number;
          return (
            <React.Fragment key={s.number}>
              <div
                className={`citizen-ndc-step-item ${isActive ? "is-active" : ""} ${isCompleted ? "is-completed" : ""}`}
                onClick={() => {
                  if (isCompleted) handleStepChange(s.number);
                }}
              >
                <div className="citizen-ndc-step-circle">
                  {isCompleted ? (
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
                      <polyline points="20 6 9 17 4 12" />
                    </svg>
                  ) : (
                    s.number
                  )}
                </div>
                <div className="citizen-ndc-step-info">
                  <span className="citizen-ndc-step-title">{s.title}</span>
                  <span className="citizen-ndc-step-desc">{s.subtitle}</span>
                </div>
              </div>
              {idx < stepsMeta.length - 1 && (
                <div className={`citizen-ndc-step-connector ${isCompleted ? "is-completed" : ""}`} />
              )}
            </React.Fragment>
          );
        })}
      </div>

      <div className="citizen-ndc-form-shell">
        <Stepper
          stepsList={updatedCreateEmployeeconfig}
          onSubmit={handleSubmit}
          step={stepNumber}
          setStep={handleStepChange}
        />
      </div>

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
