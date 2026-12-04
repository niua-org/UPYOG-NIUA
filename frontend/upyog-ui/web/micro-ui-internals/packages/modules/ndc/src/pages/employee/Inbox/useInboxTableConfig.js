import "../../../../css/ndc.css";
import React, { useMemo } from "react";
import { Link } from "react-router-dom";
import { format } from "date-fns";
import { useTranslation } from "react-i18next";
import { getNDCStatusLabel } from "../../../utils";

/**
 * Builds the `InboxComposer` desktop table configuration, columns, and pagination handlers
 * for the NDC employee inbox.
 *
 * @param {Object} props - Hook parameters.
 * @param {string} props.parentRoute - Base employee NDC route prefix.
 * @param {string} [props.inboxSubPath="inbox"] - Sub-route segment (`"inbox"` or `"pt-inbox"`) used for application detail links.
 * @param {Function} props.onPageSizeChange - Handler invoked when table page size changes.
 * @param {Object} props.formState - Reducer state holding `searchForm`, `filterForm`, and `tableForm`.
 * @param {number} props.totalCount - Total matching applications reported by the inbox API.
 * @param {Array<Object>} props.table - Normalized application rows for the current page.
 * @param {Function} props.dispatch - Reducer dispatcher for updating pagination/sorting state.
 * @param {Function} props.onSortingByData - Column sort change handler.
 * @returns {Object} Props compatible with `InboxComposer`'s `propsForInboxTable`.
 */
const useInboxTableConfig = ({ parentRoute, inboxSubPath = "inbox", onPageSizeChange, formState, totalCount, table, dispatch, onSortingByData }) => {
  const { t } = useTranslation();

  const GetCell = (value) => <span className="cell-text styled-cell">{value}</span>;
  const GetStatusCell = (value) =>
    value === "CS_NA" ? (
      t(value)
    ) : value === "Active" || value > 0 ? (
      <span className="sla-cell-success">{value}</span>
    ) : (
      <span className="sla-cell-error">{value}</span>
    );

  const tableColumnConfig = useMemo(() => {
    return [
      {
        Header: t("NOC_HOME_SEARCH_RESULTS_APP_NO_LABEL"),
        accessor: "uuid",
        disableSortBy: true,
        Cell: ({ row }) => {
          return (
            <div>
              <Link to={`${parentRoute}/${inboxSubPath}/application-overview/${row.original?.applicationId}`}>
                <span className="link">{row.original?.applicationId}</span>
              </Link>
            </div>
          );
        },
      },
      {
        Header: t("TL_COMMON_TABLE_COL_APP_DATE"),
        accessor: "createdtime",
        Cell: ({ row }) => (row.original?.date ? GetCell(format(new Date(row.original?.date), "dd/MM/yyyy")) : ""),
      },
      {
        Header: t("PT_COMMON_TABLE_COL_STATUS_LABEL"),
        accessor: "status",
        Cell: ({ row }) => getNDCStatusLabel(row.original?.status, t),
      },
      // {
      //   Header: t("ES_INBOX_NAME_LABEL"),
      //   accessor: (row) =>
      //     row?.Applicant?.firstname
      //       ? row?.Applicant?.firstname
      //       : "" + " " + row?.original?.Applicant?.lastname
      //       ? row?.original?.Applicant?.lastname
      //       : "",
      //   disableSortBy: true,
      // },
      // {
      //   Header: t("NDC_EMAIL_LABEL"),
      //   accessor: (row) => (row?.Applicant?.["email"] ? row?.Applicant?.["email"] : "NA"),
      //   disableSortBy: true,
      // },
    ];
  });

  return {
    getCellProps: (cellInfo) => {
      return {
        style: {
          padding: "20px 18px",
          fontSize: "16px",
        },
      };
    },
    disableSort: false,
    autoSort: false,
    manualPagination: true,
    initSortId: "applicationDate",
    onPageSizeChange: onPageSizeChange,
    currentPage: formState.tableForm?.offset / formState.tableForm?.limit,
    onNextPage: () =>
      dispatch({
        action: "mutateTableForm",
        data: { ...formState.tableForm, offset: parseInt(formState.tableForm?.offset, 10) + parseInt(formState.tableForm?.limit, 10) },
      }),
    onPrevPage: () =>
      dispatch({
        action: "mutateTableForm",
        data: { ...formState.tableForm, offset: parseInt(formState.tableForm?.offset, 10) - parseInt(formState.tableForm?.limit, 10) },
      }),
    pageSizeLimit: formState.tableForm?.limit,
    onSort: onSortingByData,
    // sortParams: [{id: getValues("sortBy"), desc: getValues("sortOrder") === "DESC" ? true : false}],
    totalRecords: totalCount,
    onSearch: formState?.searchForm?.message,
    onLastPage: () =>
      dispatch({
        action: "mutateTableForm",
        data: { ...formState.tableForm, offset: Math.ceil(totalCount / 10) * 10 - parseInt(formState.tableForm?.limit, 10) },
      }),
    onFirstPage: () => dispatch({ action: "mutateTableForm", data: { ...formState.tableForm, offset: 0 } }),
    // globalSearch: {searchForItemsInTable},
    // searchQueryForTable,
    data: table,
    columns: tableColumnConfig,
  };
};

export default useInboxTableConfig;
