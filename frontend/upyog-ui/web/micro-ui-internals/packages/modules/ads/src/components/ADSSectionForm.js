import React from "react";
import { FormStep } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * Renders either an embedded form wrapper for the 1-page accordion or a standalone `FormStep`.
 *
 * @param {Object} props Component props.
 * @param {boolean} [props.embedded=false] Whether rendered inside the `BookingDetails` accordion.
 * @param {React.ReactNode} props.children Section form fields.
 * @returns {React.ReactElement} Section form wrapper.
 */
export default function ADSSectionForm({ embedded, children, ...props }) {
  if (!embedded) return <FormStep {...props}>{children}</FormStep>;
  return (
    <form
      className="ads-section-form"
      data-ads-incomplete={!!props.isDisabled}
      aria-label={props.config.key}
      onSubmit={(event) => {
        event.preventDefault();
        // The wizard submits each section programmatically after native browser validation.
        if (!props.isDisabled) props.onSelect();
      }}
    >
      {children}
      <button type="submit" hidden />
    </form>
  );
}
