import React from "react";
import { Row, StatusTable } from "@nudmcdgnpm/digit-ui-react-components";

export const hasReviewValue = (value) => value != null && (typeof value !== "string" || value.trim() !== "");

export const ReviewFacts = ({ fields, t }) => {
  const filled = fields.filter(([, value]) => hasReviewValue(value));
  if (!filled.length) return null;

  return (
    <div className="sv-review-facts">
      <StatusTable>
        {filled.map(([label, value]) => (
          <Row key={label} label={t(label)} text={value} />
        ))}
      </StatusTable>
    </div>
  );
};
