import { ArrowLeft, Loader, SearchIconSvg, TextInput, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useLayoutEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import StreetVendingApplication from "./StreetVendingApplication";
import translations from "./translations";

export const SVMyApplications = () => {
  const { t, i18n } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const user = Digit.UserService.getUser()?.info;
  const [searchTerm, setSearchTerm] = useState("");
  const [mobileTerm, setMobileTerm] = useState("");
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
    mobileNumber: search.mobileNumber || user?.mobileNumber,
  };
  const submitted = Digit.Hooks.sv.useSvSearchApplication({
    filters: { ...filters, isDraftApplication: false, sortOrder: "ASC" },
  });
  const draft = Digit.Hooks.sv.useSvSearchApplication({
    filters: { ...filters, isDraftApplication: true, sortOrder: "DESC" },
  });

  const drafts = (draft.data?.SVDetail || []).filter((application) => !discardedIds.includes(application.draftId));
  const submittedApplications = submitted.data?.SVDetail || [];
  const applications = [...drafts, ...submittedApplications];
  const loading = submitted.isLoading || draft.isLoading;
  const error = submitted.error || draft.error;

  const handleSearch = (event) => {
    event.preventDefault();
    setSearch({ applicationNumber: searchTerm.trim() || undefined, mobileNumber: mobileTerm.trim() });
  };

  const clearSearch = () => {
    setSearchTerm("");
    setMobileTerm("");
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
              <label className="card-label" htmlFor="sv-search-mobile">{t("SV_REGISTERED_MOB_NUMBER")}</label>
              <TextInput id="sv-search-mobile" type="tel" placeholder={t("Enter Mobile No.")} value={mobileTerm} onChange={(event) => setMobileTerm(event.target.value)} />
            </div>
          </div>
          <div className="sv-citizen-application-actions">
            <button className="sv-application-list-button" type="button" onClick={clearSearch}>{t("ES_COMMON_CLEAR_ALL")}</button>
            <button className="sv-application-list-button sv-application-list-primary" type="submit"><span className="sv-application-list-search-icon" aria-hidden="true"><SearchIconSvg /></span>{t("ES_COMMON_SEARCH")}</button>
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
          <p className="sv-citizen-application-notice">{t("SV_NO_APPLICATION_FOUND_MSG")}</p>
        )}
      </section>
      {showToast && <Toast label={t("SV_DISCARD_MESSAGE")} onClose={() => setShowToast(false)} />}
    </div>
  );
};
