import React, { useEffect, useRef, useState } from "react";

function ReviewButton({ formRef, sectionCount, label, reviewing, onReview }) {
  const [ready, setReady] = useState(false);

  useEffect(() => {
    const element = formRef.current;
    if (!element) return;
    let frame;

    const checkReadiness = () => {
      frame = undefined;
      const forms = [...element.querySelectorAll("form[data-sv-incomplete]")];
      setReady(forms.length === sectionCount && forms.every((form) => form.matches('[data-sv-incomplete="false"]:valid')));
    };
    const scheduleCheck = () => {
      if (frame === undefined) frame = requestAnimationFrame(checkReadiness);
    };

    const observer = new MutationObserver(scheduleCheck);
    observer.observe(element, {
      subtree: true,
      childList: true,
      attributeFilter: ["data-sv-incomplete", "value", "required", "disabled", "pattern", "min", "max"],
    });
    element.addEventListener("input", scheduleCheck);
    element.addEventListener("change", scheduleCheck);
    checkReadiness();

    return () => {
      observer.disconnect();
      element.removeEventListener("input", scheduleCheck);
      element.removeEventListener("change", scheduleCheck);
      if (frame !== undefined) cancelAnimationFrame(frame);
    };
  }, [formRef, sectionCount]);

  return (
    <div className="sv-booking-details-actions">
      <button type="button" className="sv-booking-details-next" disabled={!ready || reviewing} onClick={onReview}>
        {label}
      </button>
    </div>
  );
}

const SVApplyForm = ({ sections, initialSection, renderSection, onReview, t }) => {
  const validators = useRef(new Map());
  const formRef = useRef(null);
  const captured = useRef(null);
  const [permanentAddress, setPermanentAddress] = useState(null);
  const [reviewing, setReviewing] = useState(false);
  const [invalidSection, setInvalidSection] = useState(null);
  const [reviewError, setReviewError] = useState(false);

  const panelId = (key) => `sv-apply-panel-${key}`;

  useEffect(() => {
    if (initialSection) document.getElementById(panelId(initialSection))?.scrollIntoView({ block: "start" });
  }, [initialSection]);

  const register = (key, validate) => {
    validators.current.set(key, validate);
    return () => validators.current.delete(key);
  };

  const collect = (key, data, saveDraft) => {
    if (!captured.current) return;
    captured.current.values[key] = data;
    if (saveDraft) captured.current.saveDraft = saveDraft;
  };

  const review = async () => {
    if (captured.current) return;

    const attempt = { values: {} };
    captured.current = attempt;
    setReviewing(true);
    setInvalidSection(null);
    setReviewError(false);

    try {
      for (const section of sections) {
        const valid = await validators.current.get(section.key)?.();
        if (!valid || !attempt.values[section.key]) {
          setInvalidSection(section);
          const panel = document.getElementById(panelId(section.key));
          if (panel) {
            panel.open = true;
            const form = panel.querySelector("form");
            if (!form || form.reportValidity()) panel.querySelector("summary")?.focus();
          }
          return;
        }
      }

      await attempt.saveDraft?.(attempt.values);
      onReview(attempt.values);
    } catch (error) {
      console.error("Street Vending review failed", error);
      setReviewError(true);
    } finally {
      captured.current = null;
      setReviewing(false);
    }
  };

  return (
    <div className="sv-apply-form" ref={formRef}>
      <header className="sv-booking-heading">
        <h1>{t("MODULE_SV")}</h1>
        <p>{t("SV_BOOKING_DETAILS_INTRO")}</p>
      </header>
      {sections.map((section, index) => (
        <details
          key={section.key}
          id={panelId(section.key)}
          className="sv-apply-section"
          open
        >
          <summary>
            <span className="sv-apply-section-number" aria-hidden="true">{index + 1}</span>
            <span className="sv-booking-section-title">
              <strong>{t(section.texts.reviewHeader || section.texts.header)}</strong>
              <small>{t(`SV_BOOKING_GUIDANCE_${section.key.toUpperCase()}`)}</small>
            </span>
            <span className="sv-apply-section-arrow" aria-hidden="true" />
          </summary>
          <div className="sv-apply-section-body">
            {invalidSection?.key === section.key && (
              <p className="sv-apply-section-error" role="alert">{t("CORE_COMMON_REQUIRED_ERRMSG")}</p>
            )}
            {renderSection(section, { register, collect, permanentAddress, setPermanentAddress })}
          </div>
        </details>
      ))}
      {reviewError && <p className="sv-apply-section-error" role="alert">{t("SV_APPLICATION_FAILED")}</p>}
      <ReviewButton formRef={formRef} sectionCount={sections.length} label={t("COMMON_NEXT")} reviewing={reviewing} onReview={review} />
    </div>
  );
};

export default SVApplyForm;
