import React, { useState, useEffect } from "react";
import { CardHeader, CardLabel, CardSectionHeader, CardSubHeader, CardText, Dropdown, Loader, SearchIconSvg, SectionAccordion, SubmitBar, TextInput } from "@nudmcdgnpm/digit-ui-react-components";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import AdsApplication from "./ads-application";

/**
 * Displays citizen advertisement bookings with booking number and status filters.
 *
 * @returns {React.ReactElement} My Bookings page.
 */
export const ADSMyApplications = () => {
  const { t } = useTranslation();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const user = Digit.UserService.getUser().info;

  const [searchTerm, setSearchTerm] = useState("");
  const [status, setStatus] = useState(null);
  const [filters, setFilters] = useState(null);

  const filter = window.location.href.split("/").pop();
  let t1;
  let off;
  if (!isNaN(parseInt(filter))) {
    off = filter;
    t1 = parseInt(filter) + 50;
  } else {
    t1 = 4;
  }

  const initialFilters = !isNaN(parseInt(filter))
    ? {
        limit: "50",
        sortOrder: "ASC",
        sortBy: "createdTime",
        offset: off,
        tenantId,
      }
    : {
        limit: "4",
        sortOrder: "ASC",
        sortBy: "createdTime",
        offset: "0",
        tenantId,
        mobileNumber: user?.mobileNumber,
      };

  useEffect(() => {
    setFilters(initialFilters);
  }, [filter]);

  const { isLoading, isError, data } = Digit.Hooks.ads.useADSSearch({ filters });

  const handleSearch = () => {
    const trimmedSearchTerm = searchTerm.trim();
    setFilters({
      ...initialFilters,
      bookingNo: trimmedSearchTerm || undefined,
      status: status?.code || undefined,
    });
  };

  const statusOptions = [
    { i18nKey: "Booked", code: "BOOKED", value: t("ADS_BOOKED") },
    { i18nKey: "Booking in Progres", code: "BOOKING_CREATED", value: t("ADS_BOOKING_IN_PROGRES") },
    { i18nKey: "Pending For Payment", code: "PENDING_FOR_PAYMENT", value: t("PENDING_FOR_PAYMENT") },
    { i18nKey: "Booking Expired", code: "BOOKING_EXPIRED", value: t("BOOKING_EXPIRED") },
    { i18nKey: "Cancelled", code: "CANCELLED", value: t("CANCELLED") },
  ];

  const filteredApplications = data?.bookingApplication || [];

  // Render My Bookings with the shared CHB-style filter card and responsive application card grid.
  return (
    <div className="ads-booking-flow ads-my-bookings">
      <div className="ads-flow-actions ads-flow-heading">
        <CardHeader>{t("ADS_MY_BOOKINGS_HEADER")}</CardHeader>
        <Link className="ads-flow-button ads-flow-primary" to="/upyog-ui/citizen/ads/bookad/searchads">
          + {t("ADS_NEW_BOOKING")}
        </Link>
      </div>

      <SectionAccordion
        collapsible={false}
        className="ads-flow-card"
        headerClassName="ads-flow-card-heading"
        summary={<CardSubHeader>{t("ADS_BOOKING_FILTERS")}</CardSubHeader>}
      >
        <form
          className="ads-flow-panel"
          onSubmit={(event) => {
            event.preventDefault();
            handleSearch();
          }}
        >
          <div className="ads-search-fields">
            <div>
              <CardLabel>{t("ADS_BOOKING_NO")}</CardLabel>
              <TextInput
                id="ads-booking-number"
                placeholder={t("Enter Booking No.")}
                value={searchTerm}
                onChange={(event) => setSearchTerm(event.target.value)}
              />
            </div>
            <div>
              <div className="card-label" id="ads-booking-status-label">
                {t("PT_COMMON_TABLE_COL_STATUS_LABEL")}
              </div>
              <div role="group" aria-labelledby="ads-booking-status-label">
                <Dropdown
                  className="form-field"
                  selected={status}
                  select={setStatus}
                  option={statusOptions}
                  placeholder={t("Select Status")}
                  optionKey="value"
                  t={t}
                />
              </div>
            </div>
          </div>
          <div className="ads-flow-actions ads-flow-form-actions">
            <button
              type="button"
              className="ads-flow-button"
              onClick={() => {
                setSearchTerm("");
                setStatus(null);
              }}
            >
              {t("ES_COMMON_CLEAR_ALL")}
            </button>
            <SubmitBar className="ads-flow-primary" submit label={<><span className="ads-flow-search-icon" aria-hidden="true"><SearchIconSvg /></span>{t("ES_COMMON_SEARCH")}</>} />
          </div>
        </form>
      </SectionAccordion>

      <section aria-labelledby="ads-bookings-results">
        <div className="ads-flow-actions ads-flow-results">
          <CardSectionHeader id="ads-bookings-results">{t("ADS_BOOKING_RESULTS")}</CardSectionHeader>
          {!isLoading && !isError && (
            <small aria-live="polite">
              {filteredApplications.length} {t("ADS_BOOKINGS_SHOWN")}
            </small>
          )}
        </div>
        {isLoading ? (
          <Loader />
        ) : isError ? (
          <CardText className="ads-flow-notice ads-flow-error" role="alert">
            {t("CS_SOMETHING_WENT_WRONG")}
          </CardText>
        ) : filteredApplications.length ? (
          <div className="ads-booking-results-grid">
            {filteredApplications.map((application) => (
              <AdsApplication
                key={application.bookingId || application.bookingNo}
                application={application}
                tenantId={tenantId}
                buttonLabel={t("ADS_SUMMARY")}
              />
            ))}
          </div>
        ) : (
          <div className="ads-flow-card ads-flow-empty">
            <CardText>{t("ADS_NO_APPLICATION_FOUND_MSG")}</CardText>
          </div>
        )}

        {!isLoading && !isError && filteredApplications.length > 0 && data?.count > t1 && (
          <div className="ads-flow-actions ads-flow-form-actions">
            <Link className="ads-flow-button" to={`/upyog-ui/citizen/ads/myBookings/${t1}`}>
              {t("ADS_LOAD_MORE_MSG")}
            </Link>
          </div>
        )}
      </section>
    </div>
  );
};
