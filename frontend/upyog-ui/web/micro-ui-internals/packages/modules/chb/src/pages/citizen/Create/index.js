import { ArrowDown, BackButton, CardText, Header, SectionAccordion, SubmitBar, TickMark } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useQueryClient } from "@tanstack/react-query";
import { Navigate, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { bookingSections, bookingSteps } from "../../../config/Create/citizenconfig";
import { CHBDataConvert } from "../../../utils";
import { TimerValues } from "../../../components/TimerValues";
import CHBRequiredDoc from "../../../pageComponents/CHBRequiredDoc";
import BookingSidebar from "./BookingSidebar";

const bookingHome = "/upyog-ui/citizen/chb/bookHall";
/** @param {string} [route="searchvenue"] Route relative to the booking wizard. @returns {string} Booking URL. */
const bookingPath = (route = "searchvenue") => `${bookingHome}/${route}`;

/**
 * Enables the review action once every embedded section reports readiness.
 * @param {Object} props Action props.
 * @param {React.RefObject} props.sectionsRef Container of the section forms.
 * @param {Function} props.onReview Validates and saves the sections.
 * @param {string} props.label Translated button label.
 * @returns {React.ReactElement} The review action.
 */
function ReviewApplicationButton({ sectionsRef, onReview, label }) {
  const [canReview, setCanReview] = useState(false);

  useEffect(() => {
    const element = sectionsRef.current;
    let frame;

    function updateReadiness() {
      frame = undefined;
      const forms = [...element.querySelectorAll(".chb-section-form")];
      setCanReview(forms.length === bookingSections.length &&
        forms.every((form) => form.matches('[data-chb-incomplete="false"]:valid')));
    }

    // Read validity after React has applied the edit. Only the Review button needs to rerender.
    function scheduleReadinessCheck() {
      if (frame === undefined) frame = requestAnimationFrame(updateReadiness);
    }

    // Section readiness can change without input events, such as after a document upload.
    const observer = new MutationObserver(scheduleReadinessCheck);
    observer.observe(element, {
      subtree: true,
      childList: true,
      attributeFilter: ["data-chb-incomplete", "value", "required", "disabled", "pattern"],
    });
    element.addEventListener("input", scheduleReadinessCheck);
    element.addEventListener("change", scheduleReadinessCheck);
    updateReadiness();

    return () => {
      observer.disconnect();
      element.removeEventListener("input", scheduleReadinessCheck);
      element.removeEventListener("change", scheduleReadinessCheck);
      if (frame !== undefined) cancelAnimationFrame(frame);
    };
  }, [sectionsRef]);

  return (
    <div className="chb-flow-actions chb-flow-form-actions">
      <button type="button" className="chb-flow-primary" onClick={onReview} disabled={!canReview}>{label}</button>
    </div>
  );
}

/**
 * Collects and validates the booking accordion forms before Summary.
 * @param {Object} props Booking Details props.
 * @param {Object} props.params Saved draft used to prefill the fields.
 * @param {Function} props.update Saves the collected values to the draft.
 * @param {Function} props.navigate Routes the user back to venue search.
 * @param {Function} props.onNext Advances after validation succeeds.
 * @param {function(string): string} props.t Translates labels and instructions.
 * @param {React.ReactNode} props.desktopTimer Reservation timer for desktop layouts.
 * @returns {React.ReactElement} The Booking Details screen.
 */
function BookingDetails({ params, update, navigate, onNext, t, desktopTimer }) {
  const container = useRef(null);
  const capture = useRef(null);
  const [message, setMessage] = useState(null);
  const { search } = useLocation();
  const editSection = new URLSearchParams(search).get("section");
  const venue = params.slotlist;

  useEffect(() => {
    if (editSection) document.getElementById(`chb-section-${editSection}`)?.scrollIntoView({ block: "center" });
  }, [editSection]);

  function review() {
    const forms = [...container.current.querySelectorAll(".chb-section-form")];
    container.current.querySelectorAll("details").forEach((section) => { section.open = true; });
    if (forms.length !== bookingSections.length || !forms.every((form) => form.reportValidity())) {
      setMessage("Complete the highlighted booking details.");
      return;
    }

    // Collect values through the existing section submit handlers after browser validation.
    capture.current = {};
    forms.forEach((form) => form.requestSubmit());
    const collected = capture.current;
    capture.current = null;
    const missing = bookingSections.filter(({ key }) => !collected[key]).map(({ title }) => t(title));
    if (missing.length) {
      setMessage(`Review these sections: ${missing.join(", ")}.`);
      return;
    }

    // Save validated sections before opening Summary and retain the selected slot and reservation.
    update({ ...params, ...collected });
    onNext();
  }

  return <>
    <div className="chb-flow-actions chb-flow-heading">
      <div>
        <div role="heading" aria-level={1}><Header>{t("COMMUNITY_HALL_BOOKING")}</Header></div>
        <CardText>{t("CHB_BOOKING_DETAILS_INTRO")}</CardText>
      </div>
      {desktopTimer}
    </div>
    {message && <div role="alert" className="chb-flow-notice chb-flow-error">{message}</div>}
    <div className="chb-flow-columns">
      <div ref={container}>
        {bookingSections.map(({ component, title, description, descriptionDefault, key, route }, index) => {
          const Component = Digit.ComponentRegistryService.getComponent(component);
          return (
            <SectionAccordion
              key={key}
              id={`chb-section-${route}`}
              className="chb-flow-card"
              open={!editSection || editSection === route}
              summary={<>
                <span className="chb-flow-number">{index + 1}</span>
                <span><strong>{t(title)}</strong><small>{t(description, { defaultValue: descriptionDefault })}</small></span>
                <span className="chb-accordion-arrow" aria-hidden="true"><ArrowDown /></span>
              </>}
            >
              {/* Remounted forms prefill from the saved draft. During review, merge each form's submitted values into its existing section. */}
              <Component embedded t={t} config={{ key }} formData={params}
                onSelect={(field, data) => { if (capture.current) capture.current[field] = { ...params[field], ...data }; }} />
            </SectionAccordion>
          );
        })}
        <ReviewApplicationButton sectionsRef={container} onReview={review} label={t("CHB_COMMON_NEXT")} />
      </div>
      <BookingSidebar venue={venue} t={t} onSearch={() => navigate(bookingPath())} />
    </div>
  </>;
}

/**
 * Coordinates the citizen booking routes, session draft, and submission.
 * @returns {React.ReactElement} The booking wizard.
 */
export default function CHBCreate() {
  const queryClient = useQueryClient();
  const { t } = useTranslation();
  const { pathname, state, search, key: locationKey } = useLocation();
  const navigate = useNavigate();
  // Keep the draft in session storage so it survives route changes and reloads in this tab.
  const [params, setParams, clearParams] = Digit.Hooks.useSessionStorage("CHB_CREATE", {});
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const mutation = Digit.Hooks.chb.useChbCreateAPI(tenantId);
  const [submittedVenue, setSubmittedVenue] = useState();
  const VenueSearch = Digit.ComponentRegistryService.getComponent("VenueSearch");
  const CheckPage = Digit.ComponentRegistryService.getComponent("CHBCheckPage");
  const Acknowledgement = Digit.ComponentRegistryService.getComponent("CHBAcknowledgement");
  const leaf = pathname.replace(/\/$/, "").split("/").pop();
  // Derive the active step from the URL so browser navigation updates the indicator.
  const step = bookingSteps.findIndex(({ route }) => route === leaf);
  // Forward transitions use the screen's configured destination. Accordion child routes still identify edit targets.
  const nextStep = bookingSteps[step]?.nextStep;
  /**
   * Advances to the configured step or the action's original destination.
   * @param {string} fallbackRoute Destination used when nextStep is absent or null.
   * @param {Object} [options] Router navigation options.
   * @returns {void}
   */
  const goToNextStep = (fallbackRoute, options) => {
    navigate(bookingPath(nextStep ?? fallbackRoute), options);
  };
  const hasVenue = !!params.slotlist?.bookingSlotDetails?.length;
  const [compactTimer, setCompactTimer] = useState(() => window.matchMedia("(max-width: 1024px)").matches);
  useEffect(() => {
    const media = window.matchMedia("(max-width: 1024px)");
    const updateTimerLayout = () => setCompactTimer(media.matches);
    media.addEventListener("change", updateTimerLayout);
    updateTimerLayout();
    return () => media.removeEventListener("change", updateTimerLayout);
  }, []);

  const timer = step > 0 && hasVenue ? (
    <div className={compactTimer ? "chb-flow-timer" : "chb-flow-timer-desktop"}>
      <small>{t("CS_TIME_REMAINING")}</small>
      <TimerValues
        key={params.slotlist.existingDataSet?.draftId}
        timerValues={params.slotlist.existingDataSet?.timervalue?.timervalue}
        SlotSearchData={params.slotlist.searchData}
        draftId={params.slotlist.existingDataSet?.draftId}
      />
    </div>
  ) : null;
  const desktopTimer = !compactTimer ? timer : null;
  // Preserve the original document-screen Back exception to the fresh-search reset.
  const returningFromDocuments = leaf === "searchvenue" && sessionStorage.getItem("docReqScreenByBack") === "true";

  useEffect(() => {
    if (leaf !== "searchvenue" || returningFromDocuments || !Object.keys(params).length) return;
    clearParams();
    queryClient.invalidateQueries({ queryKey: ["CHB_CREATE"] });
  }, [leaf, locationKey, returningFromDocuments, params, clearParams, queryClient]);

  function submit() {
    if (mutation.isPending) return;
    const payload = CHBDataConvert(params);
    payload.venueBookingApplication.tenantId = tenantId;
    // Keep the selected venue available for the outcome screen after successful submission clears the form.
    setSubmittedVenue(params.slotlist);
    mutation.mutate(payload, {
      onSuccess: () => {
        clearParams();
        queryClient.invalidateQueries({ queryKey: ["CHB_CREATE"] });
        goToNextStep("acknowledgement", { replace: true });
      },
      onError: () => goToNextStep("acknowledgement", { replace: true }),
    });
  }

  const searchScreen = (
    <VenueSearch key={locationKey} t={t} config={{ key: "slotlist" }} formData={returningFromDocuments ? params : undefined} onSelect={(key, value) => {
      // Start a draft with the selected reservation and copy eligible sections when reusing a booking.
      const next = { [key]: value };
      if (value.existingDataSet && typeof value.existingDataSet === "object") {
        bookingSections.forEach((section) => {
          if (value.existingDataSet[section.key]) next[section.key] = value.existingDataSet[section.key];
        });
      }
      // Both booking-popup choices enter Required Documents with the selected slot reservation.
      setParams(next);
      goToNextStep("info");
    }} />
  );

  return <div className={`chb-booking-flow${step >= 0 ? " chb-booking-wizard" : ""}`}>
    {/* Use the shared Back button throughout the wizard and leave the outcome screen to its own actions. */}
    {leaf !== "acknowledgement" && <BackButton className="chb-flow-back" />}
    {step >= 0 && <div className="chb-flow-progress">
      <ol className="timeline-container chb-flow-steps" aria-label="Booking progress">
        {bookingSteps.map(({ route, title }, index) => <li key={route} className="timeline-checkpoint" aria-current={step === index ? "step" : undefined}>
          <div className="timeline-content">
            <span className={index <= step ? "circle active" : "circle"}>{index < step ? <TickMark /> : index + 1}</span>
            <span className="secondary-color">{t(title)}</span>
          </div>
          {index < bookingSteps.length - 1 && <span className={index < step ? "line active" : "line"} aria-hidden="true" />}
        </li>)}
      </ol>
      {compactTimer && timer}
    </div>}
    {/* Keep navigation above the scroll area and start each step at the top. */}
    <div key={leaf} className={step >= 0 ? "chb-flow-scroll" : undefined}
      role={step >= 0 ? "region" : undefined} aria-label={step >= 0 ? t(bookingSteps[step].title) : undefined} tabIndex={step >= 0 ? 0 : undefined}>
      <Routes>
        {/* Older links to the booking root resolve to the canonical Search Venue URL. */}
        <Route index element={<Navigate to={bookingPath() + search} state={state} replace />} />
        <Route path="searchvenue" element={searchScreen} />
        {/* Booking Details requires a venue selected through Search Venue. */}
        <Route path="booking-details" element={hasVenue ? <BookingDetails params={params} t={t} update={setParams} navigate={navigate} onNext={() => goToNextStep("check")} desktopTimer={desktopTimer} />
          : <Navigate to={bookingPath()} replace />} />
        {/* Older section links open the matching panel within Booking Details. */}
        {bookingSections.map(({ route }) => <Route key={route} path={route}
          element={<Navigate to={bookingPath(`booking-details?section=${route}`)} replace />} />)}
        {/* The reservation countdown starts on Required Documents, after the booking popup. */}
        <Route path="info" element={hasVenue ?
          <CHBRequiredDoc showTimer={!compactTimer} t={t} formData={params} onSelect={() => goToNextStep("booking-details")} /> : <Navigate to={bookingPath() + search} state={state} replace />
        } />
        {/* Summary reads the saved draft. Change reopens the selected accordion with those same saved values. */}
        <Route path="check" element={hasVenue && bookingSections.every(({ key }) => params[key]) ?
          <CheckPage value={params} desktopTimer={desktopTimer} onSubmit={submit} onEdit={(route) => navigate(bookingPath(`booking-details?section=${route}`))}
            onBack={() => navigate(bookingPath())} pending={mutation.isPending} />
          : <Navigate to={bookingPath("booking-details")} replace />} />
        {/* Show an outcome only when a submission has been attempted in this flow. */}
        <Route path="acknowledgement" element={mutation.isIdle ? <Navigate to={bookingPath()} replace /> :
          <Acknowledgement venue={submittedVenue} mutation={mutation} onRetry={() => navigate(bookingPath("check"), { replace: true })} />} />
        <Route path="*" element={<Navigate to={bookingPath()} replace />} />
      </Routes>
    </div>
  </div>;
}
