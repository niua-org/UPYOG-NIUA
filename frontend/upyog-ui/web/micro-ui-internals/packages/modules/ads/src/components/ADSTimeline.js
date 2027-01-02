import React from "react";
import { useTranslation } from "react-i18next";
import { TickMark } from "@nudmcdgnpm/digit-ui-react-components";

const defaultSteps = [
  { route: "applicant", title: "ADS_APPLICANT_DETAILS" },
  { route: "address", title: "ADS_ADDRESS_DETAILS" },
  { route: "documents", title: "ADS_UPLOAD_DOCUMENTS" },
  { route: "summary", title: "ADS_SUMMARY" },
];

/**
 * Timeline component to display progress in the multi-step ADS booking process.
 *
 * @param {Object} props Component props.
 * @param {number} [props.currentStep=1] 1-based active step index.
 * @param {Array<{ route: string, title: string }>} [props.steps=defaultSteps] Ordered step definitions.
 * @param {string} [props.className=""] Optional container CSS class.
 * @returns {React.ReactElement} Step progress indicator.
 */
const Timeline = ({ currentStep = 1, steps = defaultSteps, className = "" }) => {
  const { t } = useTranslation();

  return (
    <ol className={`timeline-container ${className}`.trim()} aria-label="Booking progress">
      {steps.map(({ route, title }, index) => (
        <li key={route} className="timeline-checkpoint" aria-current={currentStep === index + 1 ? "step" : undefined}>
          <div className="timeline-content">
            <span className={index <= currentStep - 1 ? "circle active" : "circle"}>
              {index < currentStep - 1 ? <TickMark /> : index + 1}
            </span>
            <span className="secondary-color">{t(title)}</span>
          </div>
          {index < steps.length - 1 && (
            <span className={index < currentStep - 1 ? "line active" : "line"} aria-hidden="true" />
          )}
        </li>
      ))}
    </ol>
  );
};

export default Timeline;
