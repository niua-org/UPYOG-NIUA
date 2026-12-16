import { ArrowLeft, Dropdown, Loader, SearchIconSvg, TextInput, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useLayoutEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import StreetVendingApplication from "./StreetVendingApplication";
import translations from "./translations";
import { applicationStatuses } from "../../../config/applicationStatuses";

const STATUS_OPTIONS = [
  { code: "DRAFT", i18nKey: "SV_APPLICATIONS_DRAFT" },
  ...applicationStatuses.map(({ i18nKey }) => ({ code: i18nKey, i18nKey })),
];

export const SVMyApplications = () => {
  const { t, i18n } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const [searchTerm, setSearchTerm] = useState("");
  const [statusTerm, setStatusTerm] = useState("");
  const [search, setSearch] = useState({});
  const [discardedIds, setDiscardedIds] = useState([]);
  const [showToast, setShowToast] = useState(false);
  const [translationsReady, setTranslationsReady] = useState(false);

  useLayoutEffect(() => {
    Object.entries(translations).forEach(([locale, messages]) => {
      i18n.addResourceBundle(locale, "translations", messages, true, false);
    });
    setTranslationsReady(true);
  }, [i18n]);


  useEffect(() => {
    if (!showToast) return;
    const timer = setTimeout(() => setShowToast(false), 2000);
    return () => clearTimeout(timer);
  }, [showToast]);

  const filters = {
    sortBy: "createdTime",
    tenantId,
    applicationNumber: search.applicationNumber,
  };
  const draftOnly = search.status === "DRAFT";
  const submittedStatus = !draftOnly && search.status;
  const submitted = Digit.Hooks.sv.useSvSearchApplication({
    filters: {
      ...filters,
      ...(submittedStatus && { status: submittedStatus }),
      isDraftApplication: false,
      sortOrder: "ASC",
    },
  }, { enabled: !draftOnly });
  const draft = Digit.Hooks.sv.useSvSearchApplication({
    filters: { ...filters, isDraftApplication: true, sortOrder: "DESC" },
  }, { enabled: !submittedStatus });

  const drafts = (draft.data?.SVDetail || []).filter((application) => !discardedIds.includes(application.draftId));
  const submittedApplications = submitted.data?.SVDetail || [];
  const applications = [...drafts, ...submittedApplications].filter((application) => {
    if (!search.status) return true;
    const status = application.applicationNo ? application.applicationStatus : "DRAFT";
    return (status === "INPECTIONPENDING" ? "INSPECTIONPENDING" : status) === search.status;
  });
  const loading = submitted.isLoading || draft.isLoading;
  const error = (!draftOnly && submitted.error) || (!submittedStatus && draft.error);

  const canSearch = Boolean(searchTerm.trim() || statusTerm);

  const handleSearch = (event) => {
    event.preventDefault();
    if (!canSearch) return;
    setSearch({ applicationNumber: searchTerm.trim() || undefined, ...(statusTerm && { status: statusTerm }) });
  };

  const clearSearch = () => {
    setSearchTerm("");
    setStatusTerm("");
    setSearch({});
  };

  const handleDiscard = (draftId) => {
    setDiscardedIds((ids) => [...ids, draftId]);
    setShowToast(true);
    draft.revalidate?.();
  };

  if (!translationsReady) return <Loader />;

  return (
    <div className="sv-citizen-surface sv-citizen-applications">
      <button type="button" className="sv-application-back sv-application-list-back" onClick={() => navigate(-1)}>
        <span aria-hidden="true"><ArrowLeft /></span>
        {t("CS_COMMON_BACK")}
      </button>
      <header className="sv-citizen-application-heading">
        <h1 id="sv-my-applications-title">
          {t("SV_MY_APPLICATIONS")}<span aria-live="polite">{!loading && !error && ` (${applications.length})`}</span>
        </h1>
        <Link className="sv-application-list-button sv-application-list-primary" to="/sv-ui/citizen/sv/apply/info">
          <span aria-hidden="true">+</span> {t("SV_APPLICATIONS_NEW")}
        </Link>
      </header>

      <section className="sv-citizen-application-panel" aria-labelledby="sv-application-filters">
        <h2 id="sv-application-filters" className="sv-citizen-application-panel-heading">{t("SV_APPLICATIONS_FILTERS", { defaultValue: "Application filters" })}</h2>
        <form className="sv-citizen-application-search" onSubmit={handleSearch}>
          <div className="sv-citizen-application-search-fields">
            <div>
              <label className="card-label" htmlFor="sv-search-number">{t("SV_APPLICATION_NUMBER")}</label>
              <TextInput id="sv-search-number" placeholder={t("Enter Application No.")} value={searchTerm} onChange={(event) => setSearchTerm(event.target.value)} />
            </div>
            <div>
              <div className="card-label" id="sv-search-status-label">{t("SV_APPLICATION_STATUS")}</div>
              <div role="group" aria-labelledby="sv-search-status-label">
                <Dropdown
                  selected={STATUS_OPTIONS.find(({ code }) => code === statusTerm)}
                  select={({ code }) => setStatusTerm(code)}
                  option={STATUS_OPTIONS}
                  placeholder="Select"
                  optionKey="i18nKey"
                  style={{ width: "100%", marginBottom: 0 }}
                  t={t}
                />
              </div>
            </div>
          </div>
          <div className="sv-citizen-application-actions">
            <button className="sv-application-list-button" type="button" disabled={!canSearch && !search.applicationNumber && !search.status} onClick={clearSearch}>{t("ES_COMMON_CLEAR_ALL")}</button>
            <button className="sv-application-list-button sv-application-list-primary" type="submit" disabled={!canSearch}><span className="sv-application-list-search-icon" aria-hidden="true"><SearchIconSvg /></span>{t("ES_COMMON_SEARCH")}</button>
          </div>
        </form>
      </section>

      <section aria-labelledby="sv-my-applications-title">
        {loading ? <Loader /> : error ? (
          <p className="sv-citizen-application-notice" role="alert">{t("CS_SOMETHING_WENT_WRONG")}</p>
        ) : applications.length ? (
          <div className="sv-citizen-application-list">
            {applications.map((application) => (
              <StreetVendingApplication
                key={application.applicationNo || application.draftId || application.applicationId}
                application={application}
                onDiscard={handleDiscard}
              />
            ))}
          </div>
        ) : (
          <p className="sv-citizen-application-notice">{t("SV_NO_APPLICATION_FOUND")}</p>
        )}
      </section>
      {showToast && <Toast label={t("SV_DISCARD_MESSAGE")} onClose={() => setShowToast(false)} />}
    </div>
  );
};
