import React from "react";
import { FormStep } from "@nudmcdgnpm/digit-ui-react-components";

// Embedded forms expose their readiness to the wizard and reuse the existing field submit handler.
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
