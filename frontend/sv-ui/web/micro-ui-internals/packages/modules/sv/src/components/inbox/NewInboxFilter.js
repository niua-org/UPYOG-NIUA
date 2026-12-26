import { applicationStatuses } from "../../config/applicationStatuses";
import React, { useEffect, useState } from "react";
import { Dropdown, CloseSvg, FilterSvg, RefreshIcon, CardLabel } from "@nudmcdgnpm/digit-ui-react-components";
import { useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";

import Status from "./Status";
import _ from "lodash";

/** @description - The following component renders the fields in the filter box in left side of the inbox page
 * Renders the filter fields
 * filters the data based on the selected filters
 * @status - In Development
 */
const Filter = ({ searchParams, onFilterChange, defaultSearchParams, statusMap, moduleCode, ...props }) => {
  const { t } = useTranslation();
  const client = useQueryClient();
  const allCities = Digit.Hooks.sv.useTenants();

  const [_searchParams, setSearchParams] = useState(() => ({ ...searchParams, services: [] }));
  const [vendingType, setVendingType] = useState()
  const [_vendingZone, setVendingZone] = useState()
  const [app_status, setAppStatus] = useState()
  const [vendingLocality, setVendingLocality] = useState()

  const ApplicationTypeMenu = [
    {
      label: "SV_NEW_REGISTRATION",
      value: "street-vending",
    },
  ];

  /* fetching vending zones from boundary service */
  const { data: fetchedVendingZones } = Digit.Hooks.useBoundaryLocalities(
    vendingLocality?.code,
    "vendingzones",
    {
      enabled: !!vendingLocality,
    },
    t
  );


  let vending_Zone = [];
  fetchedVendingZones && fetchedVendingZones.map((vendingData) => {
    vending_Zone.push({ i18nKey: vendingData?.i18nkey, code: vendingData?.code, value: vendingData?.name })
  })

  // hook for fetching vending type data
  const { data: vendingTypeData } = Digit.Hooks.useEnabledMDMS(Digit.ULBService.getStateId(), "StreetVending", [{ name: "VendingActivityType" }],
    {
      select: (data) => {
        const formattedData = data?.["StreetVending"]?.["VendingActivityType"]
        return formattedData;
      },
    });
  let vendingTypeOptions = [];
  vendingTypeData && vendingTypeData.map((vending) => {
    vendingTypeOptions.push({ i18nKey: `${vending.name}`, code: `${vending.code}`, value: `${vending.name}` })
  })

  const localParamChange = (filterParam) => {
    let keys_to_delete = filterParam.delete;
    let _new = { ..._searchParams, ...filterParam };
    if (keys_to_delete) keys_to_delete.forEach((key) => delete _new[key]);
    delete filterParam.delete;
    setSearchParams({ ..._new });
  };

  const filterValues = (params) => ({
    vendingZone: params?.vendingZone || "",
    vendingType: params?.vendingType || "",
    status: params?.status || "",
    applicationStatus: params?.applicationStatus || [],
  });
  const pendingFilters = filterValues(_searchParams);
  const appliedFilters = filterValues(searchParams);
  const defaultFilters = filterValues(defaultSearchParams);
  const canApplyFilters = !_.isEqual(pendingFilters, appliedFilters);
  const canResetFilters = Boolean(vendingLocality)
    || !_.isEqual(pendingFilters, defaultFilters)
    || !_.isEqual(appliedFilters, defaultFilters);

  const applyLocalFilters = () => {
    if (!canApplyFilters) return;
    if (_searchParams.services.length === 0) onFilterChange({ ..._searchParams, services: ApplicationTypeMenu.map((e) => e.value) });
    else
      onFilterChange(_searchParams);
  };

  const clearAll = () => {
    setSearchParams({ ...defaultSearchParams, services: [] });
    onFilterChange({ ...defaultSearchParams });
    setVendingType(null)
    setVendingZone(null)
    setAppStatus(null)
    setVendingLocality(null)
  };


  // setting the vendingzone, vendingtype and status values in searchparams
  useEffect(() => {
    if (_vendingZone) localParamChange({ vendingZone: _vendingZone?.code || "" });
    if (vendingType) localParamChange({ vendingType: vendingType?.code || "" });
    if (app_status) localParamChange({ status: app_status?.i18nKey || "" });
  }, [_vendingZone, vendingType, app_status])

  return (
    <React.Fragment>
      <div className="filter">
        <div className="filter-card">
          <div className="sv-inbox-filter-heading">
            <CardLabel className="sv-inbox-icon-heading"><span aria-hidden="true"><FilterSvg /></span>{t("SV_INBOX_FILTER_RESULTS")}</CardLabel>
            <button type="button" className="sv-inbox-reset-action" disabled={!canResetFilters} onClick={clearAll}>
              <span aria-hidden="true"><RefreshIcon /></span>
              {t("SV_INBOX_RESET_FILTERS")}
            </button>
            {props.type === "mobile" && (
              <button className="sv-inbox-close" type="button" aria-label={t("CS_COMMON_CLOSE")} onClick={props.onClose}>
                <CloseSvg />
              </button>
            )}
          </div>
          <div>
            <div className="sv-inbox-filter-grid">
              {[
                ["SV_VENDING_LOCALITY", vendingLocality, setVendingLocality, allCities],
                ["SV_VENDING_ZONES", _vendingZone, setVendingZone, vending_Zone],
                ["SV_VENDING_TYPE", vendingType, setVendingType, vendingTypeOptions],
                ["SV_APPLICATION_STATUS", app_status, setAppStatus, applicationStatuses],
              ].map(([label, selected, select, option]) => (
                <div key={label} role="group" aria-label={t(label)}>
                  <div className="filter-label">{t(label)}</div>
                  <Dropdown selected={selected} select={select} option={option} optionKey="i18nKey" t={t} placeholder={t("CS_COMMON_SELECT")} />
                </div>
              ))}
              <div className="sv-inbox-filter-actions">
                <button className="sv-inbox-filter-apply" type="button" disabled={!canApplyFilters} onClick={applyLocalFilters}>
                  {t("SV_INBOX_APPLY_FILTERS")}
                </button>
              </div>
            </div>
            <div>
              <Status
                searchParams={_searchParams}
                businessServices={_searchParams.services}
                statusMap={statusMap || client.getQueryData(`INBOX_STATUS_MAP_${moduleCode}`)}
                moduleCode={moduleCode}
                onAssignmentChange={(e, status) => {
                  if (e.target.checked) localParamChange({ applicationStatus: [..._searchParams?.applicationStatus, status] });
                  else {
                    let applicationStatus = _searchParams?.applicationStatus.filter((e) => e.state !== status.state);
                    localParamChange({ applicationStatus });
                  }
                }}
              />
            </div>
          </div>
        </div>
      </div>
    </React.Fragment>
  );
};

export default Filter;
