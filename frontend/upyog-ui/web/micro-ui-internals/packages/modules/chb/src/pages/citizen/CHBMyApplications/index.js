import React, { useState, useEffect } from "react";
import { Card, CardSubHeader, Header, SubmitBar, Loader, TextInput, Dropdown, SectionAccordion, SearchIconSvg } from "@nudmcdgnpm/digit-ui-react-components";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import ChbApplication from "./chb-application";
import { getStatusOptions } from "../../../utils";


/**
 * CHBMyApplications Component
 * 
 * This component is responsible for rendering the "My Applications" page for citizens in the CHB module.
 * It allows users to view and search through their submitted applications, with options to filter and sort the results.
 * 
 * Hooks:
 * - `useTranslation`: Provides the `t` function for internationalization.
 * - `Digit.ULBService.getCitizenCurrentTenant`: Fetches the current tenant ID for the citizen.
 * - `Digit.UserService.getUser`: Fetches the current user's information.
 * - `Digit.Hooks.chb.useChbSearch`: Custom hook to fetch application data based on the applied filters.
 * 
 * State Variables:
 * - `searchTerm`: State variable to manage the search input value.
 * - `status`: State variable to manage the selected status filter.
 * - `filters`: State variable to manage the dynamic filters applied to the search query.
 * 
 * Variables:
 * - `filter`: Extracted from the URL to determine the offset or other filter criteria.
 * - `t1`: Calculated limit for the number of results to fetch based on the `filter`.
 * - `off`: Offset value for pagination, derived from the `filter`.
 * - `initialFilters`: Object containing the default filters for the search query, including limit, sort order, sort by, offset, and tenant ID.
 * 
 * Effects:
 * - `useEffect`: Updates the `filters` state whenever the `filter` value changes in the URL.
 * 
 * Logic:
 * - Determines the initial filters based on the URL's last segment.
 * - Uses the `useChbSearch` hook to fetch application data dynamically based on the `filters` state.
 * 
 * Returns:
 * - A page displaying the user's applications, with search and filter functionality.
 * - Displays a loader while the data is being fetched.
 */
export const CHBMyApplications = () => {
  const { t } = useTranslation();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const user = Digit.UserService.getUser().info;

  const [searchTerm, setSearchTerm] = useState("");
  const [status, setStatus] = useState(null);
  const [filters, setFilters] = useState(null);

  let filter = window.location.href.split("/").pop();
  let t1;
  let off;
  if (!isNaN(parseInt(filter))) {
    off = filter;
    t1 = parseInt(filter) + 50;
  } else {
    t1 = 4;
  }

  let initialFilters = !isNaN(parseInt(filter))
    ? { limit: "50", sortOrder: "ASC", sortBy: "createdTime", offset: off, tenantId }
    : { limit: "4", sortOrder: "ASC", sortBy: "createdTime", offset: "0", tenantId };

  useEffect(() => {
    setFilters(initialFilters);
  }, [filter]);

  // Use the search hook with dynamic filters
  const { isLoading, isError, data } = Digit.Hooks.chb.useChbSearch({ filters });

  const handleSearch = () => {
    const trimmedSearchTerm = searchTerm.trim();
    const searchFilters = {
      ...initialFilters,
      bookingNo: trimmedSearchTerm || undefined,
      status: status?.code || undefined,
    };

    // Update the filters state to trigger refetch
    setFilters(searchFilters);
  };

  const statusOptions = getStatusOptions(t);

  const filteredApplications = data?.hallsBookingApplication || [];

  return (
    <div className="chb-booking-flow chb-my-bookings">
      <div className="chb-flow-actions chb-flow-heading">
        <div role="heading" aria-level={1}><Header>{t("CHB_MY_APPLICATION_HEADER")}</Header></div>
        <Link className="chb-flow-button chb-flow-primary" to="/upyog-ui/citizen/chb/bookHall/searchvenue">
          + {t("CHB_NEW_BOOKING")}
        </Link>
      </div>

      {/* The filter panel uses the wizard's card styles and stays open. */}
      <SectionAccordion collapsible={false} className="chb-flow-card" headerClassName="chb-flow-card-heading"
        summary={
          <div role="heading" aria-level={2}><CardSubHeader>{t("CHB_BOOKING_FILTERS")}</CardSubHeader></div>
        }>
        <form className="chb-flow-panel" onSubmit={(event) => { event.preventDefault(); handleSearch(); }}>
          <div className="chb-search-fields">
            <div>
              <label className="card-label" htmlFor="chb-booking-number">{t("CHB_BOOKING_NO")}</label>
              <TextInput
                id="chb-booking-number"
                placeholder={t("CHB_ENTER_BOOKING_NUMBER")}
                value={searchTerm}
                onChange={(event) => setSearchTerm(event.target.value)}
              />
            </div>
            <div>
              <div className="card-label" id="chb-booking-status-label">{t("PT_COMMON_TABLE_COL_STATUS_LABEL")}</div>
              <div role="group" aria-labelledby="chb-booking-status-label">
                <Dropdown className="form-field" selected={status} select={setStatus}
                  option={statusOptions} placeholder={t("CHB_SELECT_STATUS")} optionKey="value" t={t} />
              </div>
            </div>
          </div>
          <div className="chb-flow-actions chb-flow-form-actions">
            <SubmitBar className="chb-flow-button" onSubmit={() => { setSearchTerm(""); setStatus(null); }} label={t("ES_COMMON_CLEAR_ALL")} />
            <SubmitBar submit className="chb-flow-button chb-flow-primary" label={<><span className="chb-flow-search-icon" aria-hidden="true"><SearchIconSvg /></span>{t("ES_COMMON_SEARCH")}</>} />
          </div>
        </form>
      </SectionAccordion>

      <section aria-labelledby="chb-bookings-results">
        <div className="chb-flow-actions chb-flow-results">
          <div id="chb-bookings-results" role="heading" aria-level={2}>
            <CardSubHeader>{t("CHB_BOOKING_RESULTS")}</CardSubHeader>
          </div>
          {!isLoading && !isError && <small aria-live="polite">{filteredApplications.length} {t("CHB_BOOKINGS_SHOWN")}</small>}
        </div>
        {isLoading ? <Loader /> : isError ? (
          <p className="chb-flow-notice chb-flow-error" role="alert">{t("CS_SOMETHING_WENT_WRONG")}</p>
        ) : filteredApplications.length ? (
          <div className="chb-booking-results-grid">
            {filteredApplications.map((application) => (
              <ChbApplication
                key={application.bookingId || application.bookingNo}
                application={application}
                tenantId={user?.permanentCity}
                buttonLabel={t("CHB_SUMMARY")}
              />
            ))}
          </div>
        ) : (
          <Card className="chb-flow-card chb-flow-empty"><p>{t("CHB_NO_APPLICATION_FOUND_MSG")}</p></Card>
        )}

        {!isLoading && !isError && filteredApplications.length > 0 && data?.count > t1 && (
          <div className="chb-flow-actions chb-flow-form-actions">
            <Link className="chb-flow-button" to={`/upyog-ui/citizen/chb/myBookings/${t1}`}>
              {t("CHB_LOAD_MORE_MSG")}
            </Link>
          </div>
        )}
      </section>
    </div>
  );
};
