import React, { useId, useLayoutEffect, useRef, useState } from "react";
import { DateRange } from "react-date-range";
import { differenceInCalendarDays, addMonths, format, addDays } from "date-fns";
import { Calender } from "@nudmcdgnpm/digit-ui-react-components";
import "react-date-range/dist/styles.css";
import "react-date-range/dist/theme/default.css";

/**
 * 
 * Reusable Date Range Filter component.
 *
 * Supports single-date and date-range selection with configurable
 * maximum booking days. Useful for booking/search screens where
 * users should not be allowed to select more than a specified
 * number of consecutive days.
 *
 * Example:
 * <DateRangeFilter
 *   value={bookingDate}
 *   maxDays={3}
 *   onChange={setBookingDate}
 *   setShowToast={setShowToast}
 * />
 * 
 * 
 * TODO - Later Move to React Component Library
 */

const DateRangeFilter = ({
  value,
  onChange,
  maxDays = 3,
  setShowToast,
  t
}) => {
  const wrapperRef = useRef(null);
  const triggerRef = useRef(null);
  const calendarRef = useRef(null);
  const popupRef = useRef(null);
  const popupId = useId();

  const [open, setOpen] = useState(false);

  // Dates restored from session storage are strings. The calendar expects Date objects.
  const [selection, setSelection] = useState({
    startDate: value?.startDate ? new Date(value.startDate) : addDays(new Date(), 1),
    endDate: value?.endDate ? new Date(value.endDate) : addDays(new Date(), 1),
    key: "selection",
  });

  useLayoutEffect(() => {
    if (!open) return;

    const trigger = triggerRef.current;
    const popup = popupRef.current;
    const calendar = calendarRef.current;
    const gap = 6;
    const edge = 8;

    function positionPicker() {
      const anchor = trigger.getBoundingClientRect();
      const { clientWidth, clientHeight } = document.documentElement;
      const width = Math.min(332, clientWidth - edge * 2);
      popup.style.width = `${width}px`;

      // Measure the calendar before any popup height limit so a clipped popup can still flip sides.
      const height = calendar.offsetHeight + popup.offsetHeight - popup.clientHeight;
      const below = clientHeight - anchor.bottom - gap - edge;
      const above = anchor.top - gap - edge;
      // Prefer below when it fits. Otherwise use the side with more available space.
      const openAbove = height > below && above > below;

      // Clamp the popup to the viewport before applying any vertical scroll limit.
      popup.style.left = `${Math.max(edge, Math.min(anchor.left, clientWidth - width - edge))}px`;
      popup.style.maxHeight = `${Math.max(0, openAbove ? above : below)}px`;
      popup.style.top = openAbove ? "auto" : `${anchor.bottom + gap}px`;
      popup.style.bottom = openAbove ? `${clientHeight - anchor.top + gap}px` : "auto";
    }

    function handleOutsideClick(event) {
      if (!wrapperRef.current?.contains(event.target)) setOpen(false);
    }

    // Return keyboard focus to the date trigger when Escape closes the popup.
    function handleEscape(event) {
      if (event.key === "Escape") {
        setOpen(false);
        trigger.focus();
      }
    }

    positionPicker();
    const observer = new ResizeObserver(positionPicker);
    observer.observe(calendar);
    observer.observe(trigger);
    document.addEventListener("pointerdown", handleOutsideClick);
    document.addEventListener("keydown", handleEscape);
    // Capture scroll events from the page and nested containers to keep the popup attached.
    window.addEventListener("scroll", positionPicker, true);
    window.addEventListener("resize", positionPicker);

    return () => {
      observer.disconnect();
      document.removeEventListener("pointerdown", handleOutsideClick);
      document.removeEventListener("keydown", handleEscape);
      window.removeEventListener("scroll", positionPicker, true);
      window.removeEventListener("resize", positionPicker);
    };
  }, [open]);

  const handleSelect = (ranges) => {
    const selected = ranges.selection;

    const totalDays =
      differenceInCalendarDays(
        selected.endDate,
        selected.startDate
      ) + 1;

    if (totalDays > maxDays) {
      setShowToast({
        error: true,
        label: `Maximum ${maxDays} days can be selected`,
      });

      return;
    }

    setSelection(selected);

    onChange({
      startDate: selected.startDate,
      endDate: selected.endDate,
      totalDays,
      title:
        totalDays === 1
          ? format(selected.startDate, "dd/MM/yyyy")
          : `${format(
              selected.startDate,
              "dd/MM/yyyy"
            )} - ${format(
              selected.endDate,
              "dd/MM/yyyy"
            )}`,
    });

    if (
      selected.startDate &&
      selected.endDate &&
      totalDays >= 1
    ) {
      setOpen(false);
    }
  };

  return (
    <div className="chb-date-picker" ref={wrapperRef}>
      {/* Use a native button so the calendar opens with the keyboard as well as a pointer. */}
      <button
        type="button"
        className="select chb-date-picker-trigger"
        ref={triggerRef}
        aria-expanded={open}
        aria-controls={open ? popupId : undefined}
        onClick={() => setOpen(!open)}
      >
        <span>{value?.title || t("CHB_SELECT_DATES")}</span>
        <Calender className="date-range-calendar-icon" />
      </button>

      {open && (
        <div id={popupId} className="chb-date-picker-popup" ref={popupRef}>
          <div ref={calendarRef}>
            {/* DateRange renders the calendar without the empty preset sidebar. */}
            <DateRange
              ranges={[selection]}
              onChange={handleSelect}
              moveRangeOnFirstSelection={false}
              retainEndDateOnFirstSelection={true}
              editableDateInputs={false}
              minDate={addDays(new Date(), 1)}
              maxDate={addMonths(new Date(), 3)}
            />
          </div>
        </div>
      )}
    </div>
  );
};

export default DateRangeFilter;
