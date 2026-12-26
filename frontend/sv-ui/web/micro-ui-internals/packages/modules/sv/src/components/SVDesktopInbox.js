import { Card, Loader, CardLabel, CardText } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useState } from "react";
import { useTranslation } from "react-i18next";
import ApplicationTable from "./inbox/ApplicationTable";
import SearchApplication from "./inbox/search";

/**
 * The SVDesktopInbox component provides a structured layout for viewing application data in a table format, 
 * with support for search, filtering, sorting, and pagination.
 * 
 * Key features:
 * Dynamically loads filter components from a component registry service
 * Manages empty state handling through a configurable empty result component
 * Provides search functionality via SearchApplication component
 * Renders application data in a table with configurable columns
 * Supports pagination and sorting
 */
const SVDesktopInbox = ({ tableConfig, filterComponent, ...props }) => {

  const { data, useNewInboxAPI } = props;
  const { t } = useTranslation();
  const [FilterComponent, setComp] = useState(() => Digit.ComponentRegistryService?.getComponent(filterComponent));
  const [EmptyInboxComp, setEmptyInboxComp] = useState(() => {
    const com = Digit.ComponentRegistryService?.getComponent(props.EmptyResultInboxComp);
    return com;
  });

  const [clearSearchCalled, setClearSearchCalled] = useState(false);

  const columns = React.useMemo(() => (props.isSearch ? tableConfig.searchColumns(props) : tableConfig.inboxColumns(props) || []), []);

  let result;
  if (props.isLoading) {
    result = <Loader />;
  } else if (clearSearchCalled) {
    result = null;
  } else if (!data || data?.length === 0 || (useNewInboxAPI && data?.[0]?.dataEmpty)) {
    result =
      (EmptyInboxComp && <EmptyInboxComp data={data} />) ||
      (data?.length === 0 || (useNewInboxAPI && data?.[0]?.dataEmpty) ? (
        <Card style={{ marginTop: 20 }}>
          {t("CS_MYAPPLICATIONS_NO_APPLICATION")
            .split("\\n")
            .map((text, index) => (
              <p key={index} style={{ textAlign: "center" }}>
                {text}
              </p>
            ))}
        </Card>
      ) : (
        <Loader />
      ));
  } else if (data?.length > 0) {
    result = (
      <ApplicationTable
        t={t}
        data={data}
        columns={columns}
        getCellProps={(cellInfo) => {
          return {
            style: {
              minWidth: cellInfo.column.Header === t("ES_INBOX_APPLICATION_NO") ? "240px" : "",
              padding: props.isSearch ? "20px 18px" : "8px 14px",
              fontSize: props.isSearch ? "16px" : "14px",
            },
          };
        }}
        onPageSizeChange={props.onPageSizeChange}
        currentPage={props.currentPage}
        onNextPage={props.onNextPage}
        onPrevPage={props.onPrevPage}
        pageSizeLimit={props.pageSizeLimit}
        onSort={props.onSort}
        disableSort={props.disableSort}
        sortParams={props.sortParams}
        totalRecords={props.totalRecords}
      />
    );
  }

  const searchForm = (<SearchApplication
          defaultSearchParams={props.defaultSearchParams}
          onSearch={(d) => {
            props.onSearch(d);
            setClearSearchCalled(false);
          }}
          type="desktop"
          searchFields={props.searchFields}
          isInboxPage={!props?.isSearch}
          searchParams={props.searchParams}
          clearSearch={() => setClearSearchCalled(true)}
        />);
  if (props.isSearch) return <div>{searchForm}{result}</div>;

  const total = props.totalRecords;
  const first = props.currentPage * props.pageSizeLimit + 1;
  const last = first + (data?.length || 0) - 1;

  return (
    <div className="sv-inbox-workspace">
      <div className="sv-inbox-controls">
        <section className="sv-inbox-search-panel" aria-label={t("SV_INBOX_FIND_APPLICATION")}>
          {searchForm}
        </section>
        <section className="sv-inbox-filter-panel" aria-label={t("SV_INBOX_FILTER_RESULTS")}>
          {FilterComponent && (
            <FilterComponent
              defaultSearchParams={props.defaultSearchParams}
              onFilterChange={props.onFilterChange}
              searchParams={props.searchParams}
              type="desktop"
              useNewInboxAPI={useNewInboxAPI}
              statusMap={useNewInboxAPI ? data?.[0]?.statusMap : null}
              moduleCode={props.moduleCode}
            />
          )}
        </section>
      </div>
      <section className="sv-inbox-results" aria-labelledby="sv-inbox-results-title" aria-busy={props.isLoading}>
        <header>
          <CardLabel id="sv-inbox-results-title">{t("SV_INBOX_APPLICATIONS")}</CardLabel>
          {!props.isLoading && total > 0 && last >= first && (
            <CardText className="p">{t("SV_INBOX_RESULT_RANGE", { first, last, total })}</CardText>
          )}
        </header>
        <div className="sv-inbox-table-scroll">{result}</div>
      </section>
    </div>
  );
};

export default SVDesktopInbox;
