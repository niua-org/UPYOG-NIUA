import React, { useState, useEffect } from "react";
import { FilterFormField, CheckBox } from "@nudmcdgnpm/digit-ui-react-components";
import { Controller } from "react-hook-form";
import { useTranslation } from "react-i18next";
import { getNDCStatusLabel } from "../../../utils";

/**
 * Renders the status checkbox filters inside the employee NDC Inbox filter drawer.
 *
 * When `isPTVerificationInbox` is `true`, restricts and locks the list to `PT-VERIFICATION`
 * with the `"PT-verification pending"` label fallback.
 *
 * @param {Object} props - Component props.
 * @param {Array<{applicationstatus: string, count: number}>} props.statuses - Available workflow status counts.
 * @param {Object} props.controlFilterForm - `react-hook-form` control instance for the filter form.
 * @param {Array<Object>} [props.applicationTypesOfBPA] - Optional BPA application type metadata.
 * @param {Function} props.handleFilter - Callback receiving the selected filter object.
 * @param {boolean} [props.isPTVerificationInbox=false] - Whether rendered in `NDC_FOR_PT` (`PT-VERIFICATION`) mode.
 * @returns {JSX.Element} Filter form fields markup.
 */
const FilterFormFieldsComponent = ({ statuses, controlFilterForm, applicationTypesOfBPA, handleFilter, isPTVerificationInbox = false }) => {
  const { t } = useTranslation();
  const [tlfilters, setTLFilters] = useState({
    applicationStatus: isPTVerificationInbox ? ["PT-VERIFICATION"] : [],
  });

  useEffect(() => {
    if (tlfilters) {
      handleFilter(tlfilters);
    }
  }, [tlfilters]);

  applicationTypesOfBPA?.forEach((type) => {
    type.name = t(`WF_BPA_${type.code}`);
    type.i18nKey = t(`WF_BPA_${type.code}`);
  });

  const hiddenFilterLabels = new Set(["pending for document verification", "pending approval"]);
  const visibleStatuses = isPTVerificationInbox
    ? (statuses || []).filter((s) => s?.applicationstatus === "PT-VERIFICATION")
    : (statuses || []).filter((s) => !hiddenFilterLabels.has((getNDCStatusLabel(s?.applicationstatus, t) || "").trim().toLowerCase()));

  return (
    <>

      <FilterFormField>
        <Controller
          name="applicationStatus"
          control={controlFilterForm}
          defaultValue={isPTVerificationInbox ? ["PT-VERIFICATION"] : []}
          render={({ field }) => {

            const selectedValues = isPTVerificationInbox ? ["PT-VERIFICATION"] : field.value || [];

            const toggleStatus = (statusCode) => {
              if (isPTVerificationInbox) return;

              if (selectedValues.includes(statusCode)) {

                field.onChange(
                  selectedValues.filter(
                    (code) => code !== statusCode
                  )
                );

              } else {

                field.onChange([
                  ...selectedValues,
                  statusCode,
                ]);

              }
            };

            return (
              <>
                <div className="filter-label sub-filter-label">{t("ACTION_TEST_APPLICATION_STATUS")}</div>
                {visibleStatuses?.map((status, index) => (
                  <CheckBox
                    key={status.applicationstatus}
                    label={getNDCStatusLabel(status.applicationstatus, t)}
                    value={status.applicationstatus}
                    checked={selectedValues.includes(
                      status.applicationstatus
                    )}
                    onChange={() =>
                      toggleStatus(status.applicationstatus)
                    }
                    disabled={isPTVerificationInbox}
                    index={index}
                  />
                ))}
              </>
            );
          }}
        />
      </FilterFormField>
    </>
  );
};

export default FilterFormFieldsComponent;
