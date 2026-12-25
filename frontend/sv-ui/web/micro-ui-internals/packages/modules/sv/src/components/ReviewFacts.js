import React from "react";
import { Row, StatusTable } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * Checks whether a value should appear in a review row.
 * @param {*} value The field value to check.
 * @returns {boolean} False for null, undefined, and blank strings. True for all other values.
 */
export const hasReviewValue = (value) => value != null && (typeof value !== "string" || value.trim() !== "");

/**
 * Renders populated review fields with translated labels in a shared status table.
 * @param {Object} props The review table props.
 * @param {Array<[string, React.ReactNode]>} props.fields Pairs of translation keys and display values.
 * @param {function(string): string} props.t Translates a field label key.
 * @returns {React.ReactElement|null} The review grid, or null when every field is empty.
 */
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
