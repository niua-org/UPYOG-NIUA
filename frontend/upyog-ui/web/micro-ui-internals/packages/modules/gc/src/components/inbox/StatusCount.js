import React from "react";
import { CheckBox } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * StatusCount Component
 * 
 * Renders a single status checkbox with its count for the inbox filter.
 * Shows the status name and the number of applications in that status.
 * 
 * Props:
 * - `status`: The status object containing name, code, uuid
 * - `searchParams`: Current filter params (used to determine if this status is checked)
 * - `onAssignmentChange`: Callback when checkbox is toggled
 * - `statusMap`: Map of status UUIDs to count values
 */
const StatusCount = ({ status, searchParams, onAssignmentChange, statusMap }) => {
  const grouped = status.groupedStates?.length ? status.groupedStates : [status];
  const count = grouped.reduce(
    (total, item) => total + (statusMap?.find((entry) => entry.statusid === item.uuid)?.count || 0),
    0
  );

  return (
    <CheckBox
      className="status-count-checkbox"
      onChange={(e) => onAssignmentChange({ ...e, state: status.state }, status)}
      checked={grouped.some((item) => searchParams?.applicationStatus?.some((selected) => selected.uuid === item.uuid))}
      label={`${status.name} (${count})`}
    />
  );
};

export default StatusCount;