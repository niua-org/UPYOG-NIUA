import React from "react";

export const hasReviewValue = (value) => value != null && (typeof value !== "string" || value.trim() !== "");

export const ReviewFacts = ({ fields, t }) => {
  const filled = fields.filter(([, value]) => hasReviewValue(value));
  if (!filled.length) return null;

  return (
    <dl className="sv-review-facts">
      {filled.map(([label, value]) => (
        <div key={label}>
          <dt>{t(label)}</dt>
          <dd>{value}</dd>
        </div>
      ))}
    </dl>
  );
};
