import React, { useState } from "react";
import { Loader } from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";
import StatusCount from "./StatusCount";

/**
 * Status Component
 * 
 * Renders a list of application status checkboxes for filtering the inbox.
 * Fetches available workflow statuses using `useApplicationStatusGeneral` hook
 * for the given business services. Supports "Show More/Less" for long status lists.
 * Excludes terminate states from the display.
 * 
 * Props:
 * - `onAssignmentChange`: Callback when a status checkbox is toggled
 * - `searchParams`: Current filter parameters containing selected statuses
 * - `businessServices`: Array of business service codes to fetch statuses for
 * - `statusMap`: Map of status UUIDs to their count for display
 */
const readableStatus = (code = "") =>
  String(code)
    .toLowerCase()
    .split("_")
    .filter(Boolean)
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(" ");

const translatedOr = (t, key, fallback) => {
  const value = t(key);
  return value && value !== key ? value : fallback;
};

const Status = ({ onAssignmentChange, searchParams, businessServices, statusMap }) => {
  const { t } = useTranslation();
  const [moreStatus, showMoreStatus] = useState(false);

  const { data: statusData, isLoading } = Digit.Hooks.useApplicationStatusGeneral({ businessServices }, {});
  const { userRoleStates } = statusData || {};

  const translateState = (state) => translatedOr(t, `GC_STATUS_${state.applicationStatus}`, readableStatus(state.applicationStatus));

  const statusOptions = (userRoleStates || [])
    .filter((state) => !state.isTerminateState && state.applicationStatus)
    .reduce((groups, state) => {
      const existing = groups.find((item) => item.applicationStatus === state.applicationStatus);
      if (existing) {
        existing.groupedStates.push(state);
        return groups;
      }
      groups.push({ ...state, groupedStates: [state] });
      return groups;
    }, []);

  if (isLoading) {
    return <Loader />;
  }

  return statusOptions.length > 0 ? (
    <div className="status-container">
      <div className="filter-label gc-status-text-style">
        {translatedOr(t, "GC_COMMON_TABLE_COL_STATUS_LABEL", "Status")}
      </div>
      {statusOptions.slice(0, 4).map((option) => (
        <StatusCount
          businessServices={businessServices}
          key={option.applicationStatus}
          onAssignmentChange={onAssignmentChange}
          status={{ ...option, name: translateState(option), code: option.applicationStatus }}
          searchParams={searchParams}
          statusMap={statusMap}
        />
      ))}
      {statusOptions.slice(4).length > 0 && (
        <React.Fragment>
          {moreStatus &&
            statusOptions.slice(4).map((option) => (
              <StatusCount
                businessServices={businessServices}
                key={option.applicationStatus}
                onAssignmentChange={onAssignmentChange}
                status={{ ...option, name: translateState(option), code: option.applicationStatus }}
                searchParams={searchParams}
                statusMap={statusMap}
              />
            ))}

          <div className="filter-button" onClick={() => showMoreStatus(!moreStatus)}>
            {moreStatus ? translatedOr(t, "ES_COMMON_LESS", "Less") : translatedOr(t, "ES_COMMON_MORE", "More")}
          </div>
        </React.Fragment>
      )}
    </div>
  ) : null;
};

export default Status;