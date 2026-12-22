import React from "react";
import { useNavigate } from "react-router-dom";
import { ArrowLeft, TickMark } from "@nudmcdgnpm/digit-ui-react-components";

const defaultSteps = ["SV_REQ_SCREEN_LABEL", "SV_VENDOR_DETAILS", "SV_SUMMARY_PAGE"];

const SVApplicationStep = ({ step, t, children, steps = defaultSteps }) => {
  const navigate = useNavigate();
  const isFormStage = step < steps.length - 1;

  return (
    <div className={isFormStage ? "sv-application-flow sv-application-wizard" : "sv-application-flow sv-application-wizard sv-application-review-flow"}>
      <button type="button" className="sv-application-back" onClick={() => navigate(-1)}>
        <ArrowLeft />
        {t("CS_COMMON_BACK")}
      </button>
      <ol style={{ gridTemplateColumns: `repeat(${steps.length}, minmax(0, 1fr))` }} className="sv-application-progress" aria-label={t("MODULE_SV")}>
        {steps.map((label, index) => (
          <li
            key={label}
            aria-current={index === step ? "step" : undefined}
            className={index < step ? "sv-application-progress-complete" : undefined}
          >
            <span className="sv-application-progress-marker" aria-hidden="true">
              {index < step ? <TickMark /> : index + 1}
            </span>
            <span>{t(label)}</span>
          </li>
        ))}
      </ol>
      <div
        key={step}
        className={`sv-application-scroll ${isFormStage ? "sv-application-content" : "sv-application-summary"}`}
        role="region"
        aria-label={t(steps[step])}
        tabIndex={0}
      >
        {children}
      </div>
    </div>
  );
};

export default SVApplicationStep;
