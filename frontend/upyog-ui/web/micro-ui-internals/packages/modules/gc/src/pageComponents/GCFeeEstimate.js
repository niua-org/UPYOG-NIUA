import { Loader } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";

/** Loads and shows fee estimate rows after View estimate is clicked. */
const GCFeeEstimate = ({ applicationNo, tenantId, billNo, enabled, t }) => {
  const { data, isLoading, isFetching, isError } = Digit.Hooks.gc.useGCFeeEstimate(
    { tenantId, applicationNo, billNo },
    { enabled }
  );

  if (!enabled) return null;

  if (isLoading || isFetching) {
    return <Loader />;
  }

  if (isError || data == null) {
    return <div className="gc-fee-estimate">{t("CS_SOMETHING_WENT_WRONG")}</div>;
  }

  return (
    <div className="gc-fee-estimate">
      {data.estimate.map((row) => (
        <div
          key={row.label}
          className={`gc-fee-estimate-row ${row.label === "GC_AMOUNT_DUE" ? "total" : ""}`}
        >
          <span>{t(row.label)}</span>
          <span>{row.value}</span>
        </div>
      ))}
    </div>
  );
};

export default GCFeeEstimate;
