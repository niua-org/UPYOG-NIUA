import "../../../../css/ndc.css";
import React, { useCallback, useMemo, useReducer, useState, useEffect } from "react";

import { InboxComposer, Header } from "@nudmcdgnpm/digit-ui-react-components";

import { useTranslation } from "react-i18next";

import SearchFormFieldsComponents from "./SearchFormFieldsComponent";
import FilterFormFieldsComponent from "./FilterFormFieldsComponent";
import useInboxTableConfig from "./useInboxTableConfig";
import useInboxMobileCardsData from "./useInboxMobileCardsData";

import { businessServiceList } from "../../../utils";

/**
 * Employee NDC Inbox container supporting both the general NDC inbox and the
 * `PT_VERIFICATION` inbox (`NDC_FOR_PT`) with isolated session storage, search/filter state,
 * pagination, and responsive desktop/mobile views.
 *
 * @param {Object} props - Component props.
 * @param {string} props.parentRoute - Base route prefix used to build overview navigation links.
 * @param {"PT_VERIFICATION"} [props.inboxMode] - Optional inbox mode; when `"PT_VERIFICATION"`, locks status filtering to `PT-VERIFICATION`.
 * @returns {JSX.Element} Rendered employee inbox page.
 */
const Inbox = ({ parentRoute, inboxMode }) => {
  const { t } = useTranslation();

  const tenantId = window.localStorage.getItem("Employee.tenant-id");
  const isMobile = window.Digit?.Utils?.browser?.isMobile();
  const isPTVerificationInbox = inboxMode === "PT_VERIFICATION";
  const inboxStorageKey = isPTVerificationInbox ? "NDC.PT_INBOX" : "NDC.INBOX";
  const inboxSubPath = isPTVerificationInbox ? "pt-inbox" : "inbox";

  const [getFilter, setFilter] = useState();

  /*
   * ------------------------------------------------------------
   * SEARCH FORM DEFAULT VALUES
   * ------------------------------------------------------------
   */

  const searchFormDefaultValues = {
    applicationNo: "",
    mobileNumber: "",
  };

  /*
   * ------------------------------------------------------------
   * FILTER FORM DEFAULT VALUES
   * ------------------------------------------------------------
   */

  const filterFormDefaultValues = {
    moduleName: "ndc-services",
    applicationStatus: isPTVerificationInbox ? ["PT-VERIFICATION"] : [],
    businessService: null,
    locality: [],
    assignee: "ASSIGNED_TO_ALL",
    businessServiceArray: businessServiceList(true) || [],
  };

  /*
   * ------------------------------------------------------------
   * TABLE DEFAULT VALUES
   * ------------------------------------------------------------
   */

  const tableOrderFormDefaultValues = {
    sortBy: "",
    limit: window.Digit.Utils.browser.isMobile() ? 50 : 10,
    offset: 0,
    sortOrder: "DESC",
  };

  /*
   * ------------------------------------------------------------
   * FORM REDUCER
   * ------------------------------------------------------------
   */

  function formReducer(state, payload) {
    switch (payload.action) {
      case "mutateSearchForm":
        Digit.SessionStorage.set(inboxStorageKey, {
          ...state,
          searchForm: payload.data,
        });

        return {
          ...state,
          searchForm: payload.data,
        };

      case "mutateFilterForm":
        Digit.SessionStorage.set(inboxStorageKey, {
          ...state,
          filterForm: payload.data,
        });

        return {
          ...state,
          filterForm: payload.data,
        };

      case "mutateTableForm":
        Digit.SessionStorage.set(inboxStorageKey, {
          ...state,
          tableForm: payload.data,
        });

        return {
          ...state,
          tableForm: payload.data,
        };

      default:
        return state;
    }
  }

  /*
   * ------------------------------------------------------------
   * SESSION STORAGE
   * ------------------------------------------------------------
   */

  const InboxObjectInSessionStorage = Digit.SessionStorage.get(inboxStorageKey);

  /*
   * ------------------------------------------------------------
   * RESET SEARCH
   * ------------------------------------------------------------
   */

  const onSearchFormReset = (setSearchFormValue) => {
    setSearchFormValue("applicationNo", "");
    setSearchFormValue("mobileNumber", "");

    dispatch({
      action: "mutateSearchForm",
      data: {
        ...searchFormDefaultValues,
      },
    });
  };

  /*
   * ------------------------------------------------------------
   * RESET FILTER
   * ------------------------------------------------------------
   */

  const onFilterFormReset = (setFilterFormValue) => {
    setFilterFormValue("moduleName", "ndc-services");
    setFilterFormValue("applicationStatus", isPTVerificationInbox ? ["PT-VERIFICATION"] : []);
    setFilterFormValue("locality", []);
    setFilterFormValue("assignee", "ASSIGNED_TO_ALL");
    setFilterFormValue("businessService", null);

    dispatch({
      action: "mutateFilterForm",
      data: filterFormDefaultValues,
    });
  };

  /*
   * ------------------------------------------------------------
   * RESET SORT
   * ------------------------------------------------------------
   */

  const onSortFormReset = (setSortFormValue) => {
    setSortFormValue("sortOrder", "DESC");

    dispatch({
      action: "mutateTableForm",
      data: tableOrderFormDefaultValues,
    });
  };

  /*
   * ------------------------------------------------------------
   * INITIAL FORM VALUE
   * ------------------------------------------------------------
   */

  const formInitValue = useMemo(() => {
    return (
      InboxObjectInSessionStorage || {
        filterForm: filterFormDefaultValues,
        searchForm: searchFormDefaultValues,
        tableForm: tableOrderFormDefaultValues,
      }
    );
  }, [InboxObjectInSessionStorage?.filterForm, InboxObjectInSessionStorage?.searchForm, InboxObjectInSessionStorage?.tableForm]);

  const [formState, dispatch] = useReducer(formReducer, formInitValue);

  /*
   * ------------------------------------------------------------
   * PAGE SIZE
   * ------------------------------------------------------------
   */

  const onPageSizeChange = (e) => {
    dispatch({
      action: "mutateTableForm",
      data: {
        ...formState.tableForm,
        limit: Number(e.target.value),
        offset: 0,
      },
    });
  };

  /*
   * ------------------------------------------------------------
   * TABLE SORTING
   * ------------------------------------------------------------
   */

  const onSortingByData = (e) => {
    if (e && e.length > 0) {
      const [{ id, desc }] = e;

      const sortOrder = desc ? "DESC" : "ASC";
      const sortBy = id;

      if (formState.tableForm.sortBy !== sortBy || formState.tableForm.sortOrder !== sortOrder) {
        dispatch({
          action: "mutateTableForm",
          data: {
            ...formState.tableForm,
            sortBy,
            sortOrder,
          },
        });
      }
    }
  };

  /*
   * ------------------------------------------------------------
   * MOBILE SORTING
   * ------------------------------------------------------------
   */

  const onMobileSortOrderData = (data) => {
    const { sortOrder } = data;

    dispatch({
      action: "mutateTableForm",
      data: {
        ...formState.tableForm,
        sortOrder,
      },
    });
  };

  /*
   * ------------------------------------------------------------
   * LOCALITIES
   * ------------------------------------------------------------
   */

  const { data: localitiesForEmployeesCurrentTenant, isLoading: loadingLocalitiesForEmployeesCurrentTenant } = Digit.Hooks.useBoundaryLocalities(
    tenantId,
    "revenue",
    {},
    t,
  );

  /*
   * ------------------------------------------------------------
   * FILTER HANDLER
   * ------------------------------------------------------------
   */

  const handleFilter = (filterStatus) => {
    setFilter(filterStatus);
  };

  /*
   * ------------------------------------------------------------
   * INBOX API
   * ------------------------------------------------------------
   */

  const effectiveFilterForm = isPTVerificationInbox
    ? {
        ...formState?.filterForm,
        applicationStatus: ["PT-VERIFICATION"],
      }
    : formState?.filterForm;

  const { isLoading: isInboxLoading, data } = Digit.Hooks.ndc.useInbox({
    tenantId,
    filters: {
      ...formState,
      filterForm: effectiveFilterForm,
      getFilter,
    },
  });

  /*
   * ------------------------------------------------------------
   * TABLE DATA
   * ------------------------------------------------------------
   */

  const [table, setTable] = useState([]);
  const [statuses, setStatuses] = useState([]);
  const [totalCount, setTotalCount] = useState(0);

  useEffect(() => {
    if (data) {
      setStatuses(data?.statuses || []);
      setTable(data?.table || []);
      setTotalCount(data?.totalCount || 0);
    }
  }, [data]);

  /*
   * ------------------------------------------------------------
   * INBOX CARD
   * ------------------------------------------------------------
   */

  const NDCIcon = () => (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
      <path
        d="M14 2H6C4.9 2 4 2.9 4 4V20C4 21.1 4.89 22 5.99 22H18C19.1 22 20 21.1 20 20V8L14 2ZM16 18H8V16H16V18ZM16 14H8V12H16V14ZM13 9V3.5L18.5 9H13Z"
        fill="#A82227"
      />
    </svg>
  );

  const PropsForInboxLinks = {
    logoIcon: <NDCIcon />,

    headerText: t("MODULE_NKS_NO_DUE_CERTIFICATE_FEES"),

    links: isPTVerificationInbox
      ? [
          {
            text: t("ES_COMMON_INBOX"),
            link: "/upyog-ui/employee/ndc/inbox",
            accessTo: [],
          },
        ]
      : [
          {
            text: t("ES_COMMON_INBOX"),
            link: "/upyog-ui/employee/ndc/inbox",
            accessTo: [],
          },
          {
            text: t("Create Application"),
            link: "/upyog-ui/employee/ndc/create",
            accessTo: [],
          },
        ],
  };

  /*
   * ------------------------------------------------------------
   * SEARCH FORM
   * ------------------------------------------------------------
   */

  const SearchFormFields = useCallback(
    ({ registerRef, control, searchFormState, searchFieldComponents }) => (
      <SearchFormFieldsComponents
        {...{
          registerRef,
          control,
          searchFormState,
          searchFieldComponents,
        }}
      />
    ),
    [],
  );

  /*
   * ------------------------------------------------------------
   * FILTER FORM
   * ------------------------------------------------------------
   */

  const FilterFormFields = useCallback(
    ({ registerRef, controlFilterForm, setFilterFormValue, getFilterFormValue }) => (
      <FilterFormFieldsComponent
        {...{
          statuses,
          isInboxLoading,
          registerRef,
          controlFilterForm,
          setFilterFormValue,
          filterFormState: formState?.filterForm,
          getFilterFormValue,
          localitiesForEmployeesCurrentTenant,
          loadingLocalitiesForEmployeesCurrentTenant,
          isPTVerificationInbox,
        }}
        handleFilter={handleFilter}
      />
    ),
    [statuses, isInboxLoading, localitiesForEmployeesCurrentTenant, loadingLocalitiesForEmployeesCurrentTenant, formState?.filterForm, isPTVerificationInbox],
  );

  /*
   * ------------------------------------------------------------
   * SEARCH SUBMIT
   * ------------------------------------------------------------
   */

  const onSearchFormSubmit = (data) => {
    if (data && Object.prototype.hasOwnProperty.call(data, "")) {
      delete data[""];
    }

    dispatch({
      action: "mutateTableForm",
      data: {
        ...tableOrderFormDefaultValues,
      },
    });

    dispatch({
      action: "mutateSearchForm",
      data,
    });
  };

  /*
   * ------------------------------------------------------------
   * FILTER SUBMIT
   * ------------------------------------------------------------
   */

  const onFilterFormSubmit = (data) => {
    if (data && Object.prototype.hasOwnProperty.call(data, "")) {
      delete data[""];
    }

    dispatch({
      action: "mutateTableForm",
      data: {
        ...tableOrderFormDefaultValues,
      },
    });

    dispatch({
      action: "mutateFilterForm",
      data,
    });
  };

  /*
   * ------------------------------------------------------------
   * SEARCH PROPS
   * ------------------------------------------------------------
   */

  const propsForSearchForm = {
    SearchFormFields,
    onSearchFormSubmit,
    searchFormDefaultValues: formState?.searchForm,
    resetSearchFormDefaultValues: searchFormDefaultValues,
    onSearchFormReset,
  };

  /*
   * ------------------------------------------------------------
   * FILTER PROPS
   * ------------------------------------------------------------
   */

  const propsForFilterForm = {
    FilterFormFields,
    onFilterFormSubmit,
    filterFormDefaultValues: formState?.filterForm,
    resetFilterFormDefaultValues: filterFormDefaultValues,
    onFilterFormReset,
  };

  /*
   * ------------------------------------------------------------
   * TABLE CONFIG
   * ------------------------------------------------------------
   */

  const propsForInboxTable = useInboxTableConfig({
    parentRoute,
    inboxSubPath,
    onPageSizeChange,
    formState,
    totalCount,
    table,
    dispatch,
    onSortingByData,
  });

  /*
   * ------------------------------------------------------------
   * MOBILE CARDS
   * ------------------------------------------------------------
   */

  const propsForInboxMobileCards = useInboxMobileCardsData({
    parentRoute,
    inboxSubPath,
    table,
  });

  /*
   * ------------------------------------------------------------
   * MOBILE SORT
   * ------------------------------------------------------------
   */

  const propsForMobileSortForm = {
    onMobileSortOrderData,
    sortFormDefaultValues: formState?.tableForm,
    onSortFormReset,
  };

  /*
   * ------------------------------------------------------------
   * UI
   * ------------------------------------------------------------
   */

  return (
    <div className={`ndc-employee-inbox-wrapper employee-inbox-module-wrapper ${isMobile ? "pt-employee-inbox-mobile" : "pt-employee-inbox-desktop"}`}>
      <Header>
        {isPTVerificationInbox
          ? `${t("NDC_FOR_PT") !== "NDC_FOR_PT" ? t("NDC_FOR_PT") : "NDC_FOR_PT"} - ${t("ES_COMMON_INBOX")}`
          : t("ES_COMMON_INBOX")}

        {totalCount ? <p className="inbox-count">{totalCount}</p> : null}
      </Header>

      <InboxComposer
        {...{
          isInboxLoading,
          PropsForInboxLinks,

          ...propsForSearchForm,
          ...propsForFilterForm,
          ...propsForMobileSortForm,

          propsForInboxTable,
          propsForInboxMobileCards,

          formState,
        }}
      />
    </div>
  );
};

export default Inbox;
