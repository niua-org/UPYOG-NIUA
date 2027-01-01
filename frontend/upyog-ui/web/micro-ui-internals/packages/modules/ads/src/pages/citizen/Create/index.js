import { ArrowDown, BackButton, CardHeader, CardLabelDesc, CardSubHeader, CardText, CloseSvg, Modal, SectionAccordion, SubmitBar, useIsMobile } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { Navigate, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { bookingSections, bookingSteps } from "../../../config/Create/citizenconfig";
import { ADSDataConvert } from "../../../utils";
import ADSTimeline from "../../../components/ADSTimeline";
import { TimerValues } from "../../../components/TimerValues";
import ADSRequiredDoc from "../../../pageComponents/ADSRequiredDoc";
import BookingSidebar from "./BookingSidebar";

const getBookingHome = (pathname) =>
  pathname.includes("/employee/") ? "/upyog-ui/employee/ads/bookad" : "/upyog-ui/citizen/ads/bookad";

const REQUIRED_SAVED_ADDRESS_FIELDS = [
  "COMMON_HOUSE_NO",
  "COMMON_STREET_NAME",
  "COMMON_ADDRESS_LINE1",
  "COMMON_LANDMARK",
  "COMMON_CITY",
  "COMMON_LOCALITY",
  "COMMON_ADDRESS_PINCODE",
];

// UserAddressDetails disables its Next button when a saved address lacks required fields; return the missing field label keys for popup guidance.
function getMissingSavedAddressFields(address) {
  if (!address?.addressId) return [];
  const missing = [];
  if (!address.houseNo) missing.push("COMMON_HOUSE_NO");
  if (!address.streetName) missing.push("COMMON_STREET_NAME");
  if (!address.addressLine1) missing.push("COMMON_ADDRESS_LINE1");
  if (!address.landmark) missing.push("COMMON_LANDMARK");
  if (!address.city?.code) missing.push("COMMON_CITY");
  if (!address.locality?.code) missing.push("COMMON_LOCALITY");
  if (!/^\d{6}$/.test(String(address.pincode || ""))) missing.push("COMMON_ADDRESS_PINCODE");
  return missing;
}

// Observes section forms and the embedded UserAddressDetails submit button to keep Next disabled and show remaining mandatory count.
function ReviewApplicationButton({ sectionsRef, onReview, label, t, isCitizenVerified }) {
  const [canReview, setCanReview] = useState(false);
  const [mandatoryRemaining, setMandatoryRemaining] = useState(0);

  useEffect(() => {
    const element = sectionsRef.current;
    if (!element) return undefined;
    let timer;
    const observer = new MutationObserver(scheduleReadinessCheck);

    function updateReadiness() {
      timer = undefined;
      const forms = [...element.querySelectorAll(".ads-section-form")];
      const addressWrap = element.querySelector(".ads-address-step-wrap");
      const addressSubmit = addressWrap?.querySelector('button[type="submit"], input[type="submit"], .submit-bar, .submit-bar-disabled');
      const isAddressReady = Boolean(
        addressWrap &&
          addressSubmit &&
          !addressSubmit.disabled &&
          !addressSubmit.hasAttribute("disabled") &&
          !addressSubmit.classList.contains("submit-bar-disabled")
      );
      // Count inline missing mandatory markers plus 1 if the embedded UserAddressDetails step is not yet valid.
      const missingCount =
        element.querySelectorAll('[data-ads-mandatory-missing="true"]').length + (isAddressReady ? 0 : 1);
      setMandatoryRemaining(missingCount);
      setCanReview(
        forms.length === bookingSections.length - 1 &&
          forms.every((form) => form.matches('[data-ads-incomplete="false"]:valid')) &&
          isAddressReady
      );
    }

    function scheduleReadinessCheck() {
      if (timer !== undefined) clearTimeout(timer);
      timer = setTimeout(updateReadiness, 150);
    }

    // Observe DOM subtree mutations so Dropdown, UploadFile, and UserAddressDetails changes update mandatoryRemaining.
    observer.observe(element, {
      subtree: true,
      childList: true,
      attributes: true,
      attributeFilter: ["data-ads-incomplete", "disabled", "class", "data-ads-mandatory-missing"],
    });
    element.addEventListener("input", scheduleReadinessCheck);
    element.addEventListener("change", scheduleReadinessCheck);
    updateReadiness();

    return () => {
      observer.disconnect();
      element.removeEventListener("input", scheduleReadinessCheck);
      element.removeEventListener("change", scheduleReadinessCheck);
      if (timer !== undefined) clearTimeout(timer);
    };
  }, [sectionsRef, isCitizenVerified]);

  return (
    <div className="ads-flow-actions ads-flow-form-actions ads-review-submit-wrap">
      <SubmitBar label={label} className="ads-flow-primary" onSubmit={onReview} disabled={!canReview} />
      {mandatoryRemaining > 0 && (
        <CardText className="ads-mandatory-fields-note" role="status">
          {t("PLEASE_FILL_MANDATORY_FIELDS")} (
          {t("ADS_MANDATORY_FIELDS_REMAINING", {
            count: mandatoryRemaining,
          })})
        </CardText>
      )}
    </div>
  );
}

/**
 * Renders the 1-page collapsible Booking Details accordion step (Applicant, Address, Documents)
 * alongside the live BookingSidebar and Incomplete Saved Address modal.
 *
 * @param {Object} props Component props.
 * @returns {React.ReactElement} Booking details accordion view.
 */
function BookingDetails({ params, update, navigate, t, desktopTimer, bookingPath }) {
  const container = useRef(null);
  const capture = useRef(null);
  const [message, setMessage] = useState(null);
  const [missingAddressFields, setMissingAddressFields] = useState([]);
  const { search } = useLocation();
  const editSection = new URLSearchParams(search).get("section");
  const adslist = params.adslist;
  const isEmployee = Digit.UserService.getUser()?.info?.type === "EMPLOYEE";
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  useEffect(() => {
    if (editSection) document.getElementById(`ads-section-${editSection}`)?.scrollIntoView({ block: "center" });
  }, [editSection]);

  async function review() {
    if (capture.current) return;
    const forms = [...container.current.querySelectorAll(".ads-section-form")];
    const addressForm = container.current.querySelector(".ads-address-step-wrap form");
    const allForms = addressForm ? [...forms, addressForm] : forms;
    container.current.querySelectorAll("details").forEach((section) => {
      section.open = true;
    });
    if (allForms.length !== bookingSections.length || !allForms.every((form) => form.reportValidity())) {
      setMessage(t("ADS_COMPLETE_HIGHLIGHTED_DETAILS"));
      return;
    }

    capture.current = {};
    allForms.forEach((form) => form.requestSubmit());
    // FormStep uses react-hook-form handleSubmit, which invokes onSelect asynchronously.
    await new Promise((resolve) => setTimeout(resolve, 0));
    const collected = capture.current;
    capture.current = null;
    const missing = bookingSections.filter(({ key }) => !collected[key]).map(({ title }) => t(title));
    if (missing.length) {
      setMessage(t("ADS_REVIEW_SECTIONS_ERROR", { sections: missing.join(", ") }));
      return;
    }

    update({ ...params, ...collected });
    navigate(bookingPath("check"));
  }

  return (
    <>
      <div className="ads-flow-actions ads-flow-heading">
        <div>
          <CardHeader>{t("MODULE_ADS")}</CardHeader>
          <CardText>{t("ADS_BOOKING_DETAILS_SUBTITLE")}</CardText>
        </div>
        {desktopTimer}
      </div>
      {message && (
        <div role="alert" className="ads-flow-notice ads-flow-error">
          {message}
        </div>
      )}
      <div ref={container}>
        <div className="ads-flow-columns">
          <div>
            {bookingSections.map(({ component, title, description, key, route }, index) => {
              if (key === "documents") return null;
              const Component = Digit.ComponentRegistryService.getComponent(component);
              return (
                <SectionAccordion
                  key={key}
                  id={`ads-section-${route}`}
                  className="ads-flow-card"
                  open={!editSection || editSection === route}
                  summary={
                    <>
                      <span className="ads-flow-number">{index + 1}</span>
                      <span>
                        <strong>
                          {t(title)} {key === "address" && <span className="check-page-link-button">*</span>}
                        </strong>
                        <small>{t(description)}</small>
                      </span>
                      <span className="ads-accordion-arrow" aria-hidden="true">
                        <ArrowDown />
                      </span>
                    </>
                  }
                >
                  {key === "address" && isEmployee && !params?.applicant?.isCitizenVerified ? (
                    <CardText className="ads-flow-notice">
                      {t("ADS_VERIFY_CITIZEN_FOR_ADDRESS")}
                    </CardText>
                  ) : key === "address" ? (
                    <div className="ads-address-step-wrap">
                      {/* Keep UserAddressDetails (FormStep) wrapped so CSS can hide its chrome and align padding across citizen/employee. */}
                      <Component
                        key={params?.applicant?.userUuid || "citizen"}
                        t={t}
                        config={{ key, texts: { submitBarLabel: "COMMON_NEXT" } }}
                        formData={params}
                        userUuid={params?.applicant?.userUuid}
                        tenantId={tenantId}
                        addressData={params?.address}
                        onAddressSelect={(addr) => {
                          update({ ...params, address: { ...params?.address, ...addr } });
                          setMissingAddressFields(getMissingSavedAddressFields(addr));
                        }}
                        onSelect={(field, data) => {
                          if (capture.current && field) {
                            capture.current[field] = { ...params[field], ...data };
                          }
                        }}
                      />
                    </div>
                  ) : (
                    <Component
                      embedded
                      t={t}
                      config={{ key }}
                      formData={params}
                      onCitizenUpdate={(applicantPatch) => {
                        const nextUuid = applicantPatch?.userUuid || null;
                        const prevUuid = params?.applicant?.userUuid || null;
                        const citizenChanged = nextUuid !== prevUuid;
                        if (citizenChanged) {
                          setMissingAddressFields([]);
                        }
                        update({
                          ...params,
                          applicant: { ...params.applicant, ...applicantPatch },
                          ...(citizenChanged ? { address: undefined, documents: undefined } : {}),
                        });
                      }}
                      onSelect={(field, data) => {
                        if (capture.current && field) {
                          capture.current[field] = { ...params[field], ...data };
                        }
                      }}
                    />
                  )}
                </SectionAccordion>
              );
            })}
          </div>
          <BookingSidebar adslist={adslist} t={t} onSearch={() => navigate(bookingPath())} />
          {bookingSections.map(({ component, title, description, key, route }, index) => {
            if (key !== "documents") return null;
            const Component = Digit.ComponentRegistryService.getComponent(component);
            return (
              <SectionAccordion
                key={key}
                id={`ads-section-${route}`}
                className="ads-flow-card ads-flow-wide"
                open={!editSection || editSection === route}
                summary={
                  <>
                    <span className="ads-flow-number">{index + 1}</span>
                    <span>
                      <strong>{t(title)}</strong>
                      <small>{t(description)}</small>
                    </span>
                    <span className="ads-accordion-arrow" aria-hidden="true">
                      <ArrowDown />
                    </span>
                  </>
                }
              >
                <Component
                  key={isEmployee ? params?.applicant?.userUuid || "unverified" : undefined}
                  embedded
                  t={t}
                  config={{ key }}
                  formData={params}
                  onSelect={(field, data) => {
                    if (capture.current && field) {
                      capture.current[field] = { ...params[field], ...data };
                    }
                  }}
                />
              </SectionAccordion>
            );
          })}
        </div>
        <ReviewApplicationButton
          sectionsRef={container}
          onReview={review}
          label={t("ADS_COMMON_NEXT")}
          t={t}
          isCitizenVerified={Boolean(params?.applicant?.isCitizenVerified)}
        />
      </div>
      {/* Show a popup listing missing mandatory fields when an incomplete saved address is selected. */}
      {missingAddressFields.length > 0 && (
        <Modal
          headerBarMain={
            <CardSubHeader className="ads-adscart-and-cancellation-policy-details-header">
              {t("ADS_INCOMPLETE_ADDRESS_TITLE")}
            </CardSubHeader>
          }
          headerBarEnd={
            <div className="icon-bg-secondary" onClick={() => setMissingAddressFields([])}>
              <CloseSvg />
            </div>
          }
          hideSubmit={true}
        >
          <div className="ads-missing-address-modal">
            <CardLabelDesc>
              {t("ADS_SAVED_ADDRESS_MISSING_FIELDS_DESC")}
            </CardLabelDesc>
            <ul>
              {missingAddressFields.map((labelKey) => (
                <li key={labelKey}>
                  <CardText>{t(labelKey)}</CardText>
                </li>
              ))}
            </ul>
            <CardLabelDesc>
              {t("ADS_REQUIRED_ADDRESS_FIELDS")}
            </CardLabelDesc>
            <div className="ads-flow-notice">
              {REQUIRED_SAVED_ADDRESS_FIELDS.map((labelKey) => t(labelKey)).join(", ")}
            </div>
            <CardText>
              {t("ADS_SELECT_COMPLETE_OR_NEW_ADDRESS")}
            </CardText>
            <div className="ads-missing-address-actions">
              <SubmitBar
                label={t("CS_COMMON_OK")}
                className="ads-flow-primary"
                onSubmit={() => setMissingAddressFields([])}
              />
            </div>
          </div>
        </Modal>
      )}
    </>
  );
}

/**
 * Coordinates the Advertisement booking wizard routes, session draft (`ADS_CREATE`),
 * reservation timer, and application submission.
 *
 * @returns {React.ReactElement} Advertisement booking wizard.
 */
const ADSCreate = () => {
  const { t } = useTranslation();
  const { pathname, state, search, key: locationKey } = useLocation();
  const bookingHome = getBookingHome(pathname);
  const bookingPath = (route = "searchads") => `${bookingHome}/${route}`;
  const navigate = useNavigate();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const mutation = Digit.Hooks.ads.useADSCreateAPI(tenantId);
  const [params, setParams, clearParams] = Digit.Hooks.useSessionStorage("ADS_CREATE", {});
  const ADSSearch = Digit.ComponentRegistryService.getComponent("ADSSearch");
  const CheckPage = Digit.ComponentRegistryService.getComponent("ADSCheckPage");
  const ADSAcknowledgement = Digit.ComponentRegistryService.getComponent("ADSAcknowledgement");

  const leaf = pathname.replace(/\/$/, "").split("/").pop();
  const step = bookingSteps.findIndex(({ route }) => route === leaf);
  const hasAdsCart = !!params.adslist?.cartDetails?.length;
  const compactTimer = useIsMobile(1024);

  const timer =
    step > 0 && hasAdsCart ? (
      <div className={compactTimer ? "ads-flow-timer" : "ads-flow-timer-desktop"}>
        <small>{t("CS_TIME_REMAINING")}</small>
        <TimerValues
          key={params.adslist?.existingDataSet?.draftId}
          timerValues={params.adslist?.existingDataSet?.timervalue?.timervalue}
          SlotSearchData={params.adslist?.cartDetails}
          draftId={params.adslist?.existingDataSet?.draftId}
        />
      </div>
    ) : null;
  const desktopTimer = !compactTimer ? timer : null;

  const wasInWizardRef = useRef(false);
  const returningFromStep =
    leaf === "searchads" &&
    (wasInWizardRef.current || sessionStorage.getItem("docReqScreenByBack") === "true");

  useEffect(() => {
    if (step > 0) {
      wasInWizardRef.current = true;
    }
  }, [step]);

  useEffect(() => {
    if (leaf !== "searchads" || returningFromStep || !Object.keys(params).length) return;
    clearParams();
  }, [leaf, locationKey, returningFromStep, params, clearParams]);

  const handleSubmit = async ({ updateProfileConsent = false, isEmailModified = false } = {}) => {
    if (mutation.isPending) return;
    let profileUpdated = false;
    // Update the user's profile when consent is given; otherwise pass applicantDetail on the booking payload if email changed.
    if (updateProfileConsent) {
      const userInfo = Digit.UserService.getUser()?.info;
      const isEmployee = Boolean(userInfo?.type && userInfo.type !== "CITIZEN");
      const targetUser = isEmployee ? params?.applicant?.userInfo : userInfo;
      if (targetUser) {
        try {
          await Digit.UserService.updateUser(
            {
              ...targetUser,
              uuid: params?.applicant?.userUuid || targetUser?.uuid,
              name: params?.applicant?.applicantName || targetUser?.name,
              mobileNumber: params?.applicant?.mobileNumber || targetUser?.mobileNumber,
              emailId: params?.applicant?.emailId
            },
            tenantId
          );
          profileUpdated = true;
        } catch (e) {}
      }
    }
    const formdata = ADSDataConvert(params, {
      includeApplicantDetail: isEmailModified && !profileUpdated,
    });
    formdata.bookingApplication.tenantId = tenantId;
    mutation.mutate(formdata, {
      onSuccess: () => {
        clearParams();
        navigate(bookingPath("acknowledgement"), { replace: true });
      },
      onError: () => navigate(bookingPath("acknowledgement"), { replace: true }),
    });
  };

  const searchScreen = (
    <ADSSearch
      key={locationKey}
      t={t}
      config={{ key: "adslist" }}
      formData={returningFromStep ? params : {}}
      onSkip={() => {}}
      onSelect={(key, value) => {
        const next = { [key]: value };
        if (value?.existingDataSet && typeof value.existingDataSet === "object") {
          bookingSections.forEach((section) => {
            if (value.existingDataSet[section.key]) next[section.key] = value.existingDataSet[section.key];
          });
        }
        setParams(next);
        navigate(bookingPath("info"));
      }}
    />
  );

  return (
    <div className={`ads-booking-flow${step >= 0 ? " ads-booking-wizard" : ""}`}>
      {leaf !== "acknowledgement" && <BackButton className="ads-flow-back" />}
      {step >= 0 && (
        <div className="ads-flow-progress">
          <ADSTimeline steps={bookingSteps} currentStep={step + 1} className="ads-flow-steps" />
          {compactTimer && timer}
        </div>
      )}
      <div
        key={leaf}
        className={step >= 0 ? "ads-flow-scroll" : undefined}
        role={step >= 0 ? "region" : undefined}
        aria-label={step >= 0 ? t(bookingSteps[step].title) : undefined}
        tabIndex={step >= 0 ? 0 : undefined}
      >
        <Routes>
          <Route index element={<Navigate to={bookingPath() + search} state={state} replace />} />
          <Route path="searchads" element={searchScreen} />
          <Route
            path="info"
            element={
              hasAdsCart ? (
                <ADSRequiredDoc
                  showTimer={!compactTimer}
                  t={t}
                  formData={params}
                  onSelect={() => navigate(bookingPath("booking-details"))}
                />
              ) : (
                <Navigate to={bookingPath() + search} state={state} replace />
              )
            }
          />
          <Route
            path="booking-details"
            element={
              hasAdsCart ? (
                <BookingDetails params={params} t={t} update={setParams} navigate={navigate} desktopTimer={desktopTimer} bookingPath={bookingPath} />
              ) : (
                <Navigate to={bookingPath()} replace />
              )
            }
          />
          {bookingSections.map(({ route }) => (
            <Route key={route} path={route} element={<Navigate to={bookingPath(`booking-details?section=${route}`)} replace />} />
          ))}
          <Route
            path="check"
            element={
              hasAdsCart && bookingSections.every(({ key }) => params[key]) ? (
                <CheckPage
                  embedded
                  value={params}
                  desktopTimer={desktopTimer}
                  onSubmit={handleSubmit}
                  onEdit={(route) => navigate(bookingPath(`booking-details?section=${route}`))}
                  onBack={() => navigate(bookingPath())}
                  pending={mutation.isPending}
                />
              ) : (
                <Navigate to={bookingPath("booking-details")} replace />
              )
            }
          />
          <Route
            path="acknowledgement"
            element={
              mutation.isIdle ? (
                <Navigate to={bookingPath()} replace />
              ) : (
                <ADSAcknowledgement mutation={mutation} />
              )
            }
          />
          <Route path="*" element={<Navigate to={bookingPath()} replace />} />
        </Routes>
      </div>
    </div>
  );
};

export default ADSCreate;
