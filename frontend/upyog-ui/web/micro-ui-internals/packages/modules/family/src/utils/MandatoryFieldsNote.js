import React from "react";

/**
 * Renders the Family ID mandatory-fields reminder.
 *
 * Use the default count-bearing mode beside a step's Save & Next action. Set
 * `showCount` to false for an upload-specific reminder when that required file
 * is missing.
 *
 * @param {object} props Component props.
 * @param {number} [props.remaining=0] Number of mandatory fields still missing.
 * @param {Function} props.t Translation function.
 * @param {boolean} [props.showCount=true] Whether to append the remaining-field count.
 * @returns {React.ReactElement|null} The reminder, or null when the count is zero.
 */
const MandatoryFieldsNote = ({ remaining, t, showCount = true }) => {
  if (showCount && !remaining) return null;

  const countText = showCount
    ? ` (${t("FAMILY_MANDATORY_FIELDS_REMAINING", {
        count: remaining,
      })})`
    : "";

  return (
    <p className="family-mandatory-fields-note" role="status">
      {t("PLEASE_FILL_MANDATORY_FIELDS")}{countText}
    </p>
  );
};

export default MandatoryFieldsNote;
